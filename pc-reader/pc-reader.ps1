# Yorke's Kitchen PC reader
#
# Runs on the household's laptop and reads recipe photos queued on the phones
# ("Read with Claude"), using Claude Code signed in to your Claude plan.
#
# Every two minutes while the laptop is on it:
#   1. lists the household's recipes and picks the ones marked "waiting";
#   2. downloads each one's photo(s) from the household sync;
#   3. asks Claude Code to read them;
#   4. puts Claude's answer on the recipe, marked "read".
# A phone then fills the recipe in from the answer (core/.../ClaudeCard.java) and the
# sync carries it to the other phones, which show a notification.
#
# Install (once), from the folder it was downloaded to:
#   powershell -ExecutionPolicy Bypass -File .\pc-reader.ps1 -Install
# That asks for the household code, copies this script to %LOCALAPPDATA%\YorkesKitchen,
# checks it works and makes it start (hidden) with Windows.
#
# Settings: pc-reader.properties next to the installed script. Log: pc-reader.log there.
# Check it works:  powershell -ExecutionPolicy Bypass -File pc-reader.ps1 -Once

param([switch]$Once, [switch]$Install)
$ErrorActionPreference = 'Stop'
$Here = Split-Path -Parent $MyInvocation.MyCommand.Path

# The Firebase project the app uses (from app/google-services.json). A Firebase web key
# isn't a secret: what anyone can do is limited by firestore.rules.
$Project = 'yorkes-kitchen'
$ApiKey = 'AIzaSyC44FEC_qhIO3T0ZdhpunCDaUqMx_Kwj24'

# Talk to Claude Code in UTF-8 both ways
$OutputEncoding = New-Object System.Text.UTF8Encoding $false
[Console]::OutputEncoding = New-Object System.Text.UTF8Encoding $false

function Say($text) {
    $line = "{0:yyyy-MM-dd HH:mm:ss}  {1}" -f (Get-Date), $text
    Write-Host $line
    Add-Content -Path (Join-Path $Here 'pc-reader.log') -Value $line -Encoding UTF8
}

# ---------- installing ----------
if ($Install) {
    if (-not (Get-Command claude -ErrorAction SilentlyContinue)) {
        Write-Host "Claude Code is needed first, signed in with your Claude plan: https://claude.com/claude-code"
        exit 1
    }
    # stop a copy that's already running (an older version), so only the new one runs
    Get-CimInstance Win32_Process -Filter "Name='powershell.exe'" |
        Where-Object { $_.CommandLine -like '*pc-reader.ps1*' -and $_.CommandLine -notlike '*-Install*' -and $_.ProcessId -ne $PID } |
        ForEach-Object { Stop-Process -Id $_.ProcessId -Force -ErrorAction SilentlyContinue }
    $dir = Join-Path $env:LOCALAPPDATA 'YorkesKitchen'
    New-Item -ItemType Directory -Force -Path $dir | Out-Null
    $target = Join-Path $dir 'pc-reader.ps1'
    Copy-Item -Force $MyInvocation.MyCommand.Path $target
    Unblock-File $target
    Write-Host ""
    Write-Host "In the app on your phone: Settings > Household code. It looks like YK-ABCD-EFGH."
    $code = (Read-Host "Household code").Trim().ToUpper()
    Set-Content -Path (Join-Path $dir 'pc-reader.properties') -Value "household=$code"
    Write-Host "Checking it works..."
    & powershell -NoProfile -ExecutionPolicy Bypass -File $target -Once
    if ($LASTEXITCODE -ne 0) { Write-Host "Something went wrong: see the message above."; exit 1 }
    # start with Windows, hidden in the background
    $startup = [Environment]::GetFolderPath('Startup')
    $launch = "@start `"`" /min powershell -NoProfile -WindowStyle Hidden -ExecutionPolicy Bypass -File `"$target`""
    Set-Content -Path (Join-Path $startup 'Yorkes Kitchen PC reader.cmd') -Value $launch
    Start-Process powershell -WindowStyle Hidden -ArgumentList @('-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', "`"$target`"")
    Write-Host ""
    Write-Host "Done. It's running now, and starts by itself whenever this laptop is on."
    Write-Host "Log: $(Join-Path $dir 'pc-reader.log')"
    Write-Host "To stop it for good, delete 'Yorkes Kitchen PC reader' from the Startup folder (Win+R, shell:startup)."
    exit 0
}

# ---------- settings ----------
$props = @{}
$propsFile = Join-Path $Here 'pc-reader.properties'
if (Test-Path $propsFile) {
    foreach ($l in Get-Content $propsFile) {
        if ($l -match '^\s*([^#=]+?)\s*=\s*(.*?)\s*$') { $props[$Matches[1]] = $Matches[2] }
    }
}
$Household = "$($props['household'])".Trim().ToUpper()
if ($Household -notmatch '^YK-[2-9A-Z]{4}-[2-9A-Z]{4}$') {
    Write-Host "Put your household code (in the app: Settings > Household code) in $propsFile, like: household=YK-ABCD-EFGH"
    exit 1
}
$Base = "https://firestore.googleapis.com/v1/projects/$Project/databases/(default)/documents/households/$Household"

# ---------- signing in, like a phone does ----------
$script:IdToken = ''
$script:Expires = [DateTime]::MinValue
$signinFile = Join-Path $Here 'pc-reader.signin'

function SignIn {
    if ($script:IdToken -and (Get-Date) -lt $script:Expires.AddMinutes(-1)) { return }
    $refresh = if (Test-Path $signinFile) { (Get-Content $signinFile -Raw).Trim() } else { '' }
    if ($refresh) {
        $r = Invoke-RestMethod -Method Post -Uri "https://securetoken.googleapis.com/v1/token?key=$ApiKey" `
            -ContentType 'application/x-www-form-urlencoded' `
            -Body "grant_type=refresh_token&refresh_token=$([Uri]::EscapeDataString($refresh))"
        $script:IdToken = $r.id_token
        $refresh = $r.refresh_token
        $seconds = [int]$r.expires_in
    } else {
        $r = Invoke-RestMethod -Method Post -Uri "https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=$ApiKey" `
            -ContentType 'application/json' -Body '{"returnSecureToken":true}'
        $script:IdToken = $r.idToken
        $refresh = $r.refreshToken
        $seconds = [int]$r.expiresIn
    }
    $script:Expires = (Get-Date).AddSeconds($seconds)
    Set-Content -Path $signinFile -Value $refresh -NoNewline
}

function Headers { @{ Authorization = "Bearer $script:IdToken" } }

# A document's "json" text, or $null if it isn't there
function Get-Json($path) {
    try {
        $doc = Invoke-RestMethod -Uri "$Base/$path" -Headers (Headers)
        return $doc.fields.json.stringValue
    } catch {
        if ($_.Exception.Response -and [int]$_.Exception.Response.StatusCode -eq 404) { return $null }
        throw
    }
}

function Put-Json($path, $json) {
    $body = @{ fields = @{ json = @{ stringValue = $json } } } | ConvertTo-Json -Depth 5 -Compress
    Invoke-RestMethod -Method Patch -Uri "$Base/${path}?updateMask.fieldPaths=json" -Headers (Headers) `
        -ContentType 'application/json; charset=utf-8' -Body ([Text.Encoding]::UTF8.GetBytes($body)) | Out-Null
}

# A recipe to read: waiting, or one that failed only because Claude's usage limit was
# reached (those go back in the queue by themselves)
$QueuedStatus = '"aiStatus":"(?:waiting|failed: [^"]*(?:limit|rate|overloaded)[^"]*)"'

# Ids of recipes waiting for Claude
function Get-Waiting {
    $ids = @()
    $page = ''
    do {
        $url = "$Base/recipes?pageSize=300" + $(if ($page) { "&pageToken=$page" } else { '' })
        $r = Invoke-RestMethod -Uri $url -Headers (Headers)
        foreach ($d in @($r.documents)) {
            if ($d -and $d.fields.json.stringValue -match $QueuedStatus) {
                $ids += ($d.name -split '/')[-1]
            }
        }
        $page = $r.nextPageToken
    } while ($page)
    return $ids
}

# ---------- reading with Claude ----------
# The instructions. The answer's shape must match ClaudeCard.fromAnswer in the app.
function Get-Prompt($files) {
    $list = ($files | ForEach-Object { "- $_" }) -join "`n"
    return @"
Open these photos with the Read tool. They are one recipe (a recipe card or a page; several photos are its pages in order):
$list
Read the recipe and reply with only a JSON object, no other text, in this shape:
{"name": "", "serves": 0, "prepMinutes": 0, "cookMinutes": 0,
 "ingredients": [{"amount": "", "name": "", "prep": ""}],
 "method": [""], "notes": ""}
Rules:
- name: the recipe's title in Title Case, not a recipe number.
- If amounts are given for different numbers of portions (columns like "2 portions" and "4 portions"), use the first column (the smallest number of portions) and set serves to that number. Otherwise serves is what the recipe says.
- ingredients: one per item. amount is the quantity and unit as written ("140g", "2 tsp", "1", "a handful"), or "" if none. name is what you'd buy, lower case and singular where natural ("onion", "basmati rice", "chopped tomatoes" for a tin). prep is how to prepare it if it says ("chopped", "deseeded and sliced"), else "". Leave out allergen notes like "(soya)". Include items from a "you'll also need" list.
- method: one entry per step, in order, without step numbers, bullets or sub-headings.
- prepMinutes / cookMinutes: if given (a single total time goes in cookMinutes), else 0.
- notes: tips or serving suggestions, else "". Leave out nutrition badges and syns.
- Fix obvious misreadings, but don't invent anything that isn't in the photo.
- If there's no recipe in the photos, reply {"error": "why"}.
"@
}

function Read-Recipe($id) {
    $pages = @()
    for ($n = 0; $n -lt 10; $n++) {
        $b64 = Get-Json "photodata/$id-page$n"
        if (-not $b64) { break }
        $pages += ,[Convert]::FromBase64String($b64)
    }
    if ($pages.Count -eq 0) { Say "  $id : photo not uploaded yet, will try again"; return }

    $dir = Join-Path ([IO.Path]::GetTempPath()) ("yk-card-" + [Guid]::NewGuid().ToString('N'))
    New-Item -ItemType Directory -Path $dir | Out-Null
    $files = @()
    for ($i = 0; $i -lt $pages.Count; $i++) {
        $f = Join-Path $dir ("page{0}.jpg" -f ($i + 1))
        [IO.File]::WriteAllBytes($f, $pages[$i])
        $files += $f
    }
    $status = 'read'
    $answer = ''
    try {
        Push-Location $dir
        $out = (Get-Prompt $files) | & claude -p --output-format json --allowedTools Read 2>$null
        Pop-Location
        $text = ($out | Out-String)
        if (-not $text.Trim()) { throw "Claude Code didn't run (is it installed and signed in? try 'claude' in a terminal)" }
        $limit = '(?i)usage limit|limit reached|rate limit|overloaded'
        if ($text.IndexOf('{') -lt 0) {
            # out of usage for now: leave it in the queue and stop until later
            if ($text -match $limit) { throw "LIMIT $($text.Trim())" }
            throw "Claude Code said: $($text.Trim())"
        }
        $reply = $text.Substring($text.IndexOf('{')) | ConvertFrom-Json
        if ($reply.is_error) {
            if ("$($reply.result)" -match $limit) { throw "LIMIT $($reply.result)" }
            $status = "failed: Claude Code said $($reply.result)"
        }
        else { $answer = "$($reply.result)" }
    } finally {
        Remove-Item -Recurse -Force $dir -ErrorAction SilentlyContinue
    }

    # read the recipe again just before saving, in case a phone changed it meanwhile
    $json = Get-Json "recipes/$id"
    if (-not $json -or $json -notmatch $QueuedStatus) { return }
    if ($status -eq 'read') {
        $answerJson = ConvertTo-Json -InputObject $answer -Compress
        $with = '"aiStatus":"read","aiResult":' + $answerJson
    } else {
        $with = '"aiStatus":' + (ConvertTo-Json -InputObject $status -Compress)
    }
    # swap the status for the result, once ('$' doubled: it's special in a replacement)
    $new = ([regex]$QueuedStatus).Replace($json, $with.Replace('$', '$$'), 1)
    Put-Json "recipes/$id" $new
    $name = if ($json -match '"name":"((?:[^"\\]|\\.)*)"') { $Matches[1] } else { $id }
    Say "  $name : $status"
}

$script:PauseUntil = [DateTime]::MinValue

function Round {
    if ((Get-Date) -lt $script:PauseUntil) { return }
    SignIn
    $waiting = @(Get-Waiting)
    if ($waiting.Count -eq 0) { return }
    Say "$($waiting.Count) waiting to be read"
    foreach ($id in $waiting) {
        try { Read-Recipe $id }
        catch {
            $msg = $_.Exception.Message
            if ($msg.StartsWith('LIMIT')) {
                # Claude's usage limit: the rest stay queued; try again in half an hour
                $script:PauseUntil = (Get-Date).AddMinutes(30)
                Say "Claude's usage limit reached. The rest stay in the queue; trying again at $('{0:HH:mm}' -f $script:PauseUntil)."
                return
            }
            Say "  $id : $msg"
        }
    }
}

if ($Once) {
    if (-not (Get-Command claude -ErrorAction SilentlyContinue)) {
        Write-Host "Claude Code isn't installed (or isn't on the PATH). See https://claude.com/claude-code"
        exit 1
    }
    try { Round; Say "Connected to household $Household. All working." }
    catch { Write-Host "Couldn't reach the household: $($_.Exception.Message)"; exit 1 }
    exit 0
}

Say "Started. Household $Household, checking every 2 minutes."
while ($true) {
    try { Round } catch { Say "Couldn't check the queue: $($_.Exception.Message) (will try again)" }
    Start-Sleep -Seconds 120
}
