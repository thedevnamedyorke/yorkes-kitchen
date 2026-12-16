# Yorke's Kitchen PC reader
#
# Runs on the household's laptop and reads recipe photos added on the phones (they show
# "Awaiting processing"), using Claude Code signed in to your Claude plan.
#
# It reports what it's doing to the household for the desktop manager (Processing tab):
# its status, a log with every error in full (Claude Code's own output included) and a
# record of each read. The manager can also change its settings (how often it checks,
# pause, which model, extra instructions) and ask it to check now. All of these live in
# the household's "photodata" collection as reader-status, reader-log, reader-runs and
# reader-config, which the phones never list.
#
# Every couple of minutes while the laptop is on it:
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
$ReaderVersion = '2.2'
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
    # keep the household code from an earlier install; only ask when there isn't a good one
    $propsPath = Join-Path $dir 'pc-reader.properties'
    $code = ''
    if (Test-Path $propsPath) {
        foreach ($l in Get-Content $propsPath) {
            if ($l -match '^\s*household\s*=\s*(\S+)') { $code = $Matches[1].Trim().ToUpper() }
        }
    }
    while ($code -notmatch '^YK-[2-9A-Z]{4}-[2-9A-Z]{4}$') {
        Write-Host ""
        Write-Host "In the app on your phone: Settings > Household code. It looks like YK-ABCD-EFGH."
        $code = (Read-Host "Household code").Trim().ToUpper()
    }
    Write-Host "Household $code"
    Set-Content -Path $propsPath -Value "household=$code"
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
    # updatedAt too, so the phones and the manager can ask for "what changed since…"
    $stamp = [DateTime]::UtcNow.ToString('yyyy-MM-ddTHH:mm:ss.fffZ')
    $body = @{ fields = @{ json = @{ stringValue = $json }; updatedAt = @{ timestampValue = $stamp } } } | ConvertTo-Json -Depth 5 -Compress
    Invoke-RestMethod -Method Patch -Uri "$Base/${path}?updateMask.fieldPaths=json&updateMask.fieldPaths=updatedAt" -Headers (Headers) `
        -ContentType 'application/json; charset=utf-8' -Body ([Text.Encoding]::UTF8.GetBytes($body)) | Out-Null
}

# A recipe to read: waiting, or one that failed only because Claude's usage limit was
# reached (those go back in the queue by themselves)
$QueuedStatus = '"aiStatus":"(?:waiting|failed: [^"]*(?:limit|rate|overloaded)[^"]*)"'

# Recipes waiting to be read, kept here between checks. Firestore's free plan allows
# 50,000 reads a day and every recipe fetched is a read, so reading all of them every two
# minutes used up the day on its own. Instead: everything once at the start (and every
# six hours, to be safe), then only the recipes changed since the last check, which costs
# one read when nothing has changed.
$script:Waiting = [ordered]@{}        # id -> $true
$script:LastFullScan = [DateTime]::MinValue
$script:ChangedSince = $null          # UTC time of the last check, for "changed since"

function Note-Recipe($doc) {
    if (-not $doc) { return }
    $id = ($doc.name -split '/')[-1]
    if ("$($doc.fields.json.stringValue)" -match $QueuedStatus) { $script:Waiting[$id] = $true }
    elseif ($script:Waiting.Contains($id)) { $script:Waiting.Remove($id) }
}

function Get-Waiting {
    $now = [DateTime]::UtcNow
    if (((Get-Date) - $script:LastFullScan).TotalHours -ge 6 -or $null -eq $script:ChangedSince) {
        $script:Waiting = [ordered]@{}
        $page = ''
        do {
            $url = "$Base/recipes?pageSize=300" + $(if ($page) { "&pageToken=$page" } else { '' })
            $r = Invoke-RestMethod -Uri $url -Headers (Headers)
            foreach ($d in @($r.documents)) { Note-Recipe $d }
            $page = $r.nextPageToken
        } while ($page)
        $script:LastFullScan = Get-Date
    } else {
        # only what changed (a minute's overlap, in case a phone's clock is a little behind)
        $since = $script:ChangedSince.AddMinutes(-1).ToString('yyyy-MM-ddTHH:mm:ss.fffZ')
        $query = @{ structuredQuery = @{
            from = @(@{ collectionId = 'recipes' })
            where = @{ fieldFilter = @{ field = @{ fieldPath = 'updatedAt' }; op = 'GREATER_THAN_OR_EQUAL'
                value = @{ timestampValue = $since } } } } } | ConvertTo-Json -Depth 10 -Compress
        $rows = Invoke-RestMethod -Method Post -Uri "${Base}:runQuery" -Headers (Headers) `
            -ContentType 'application/json' -Body $query
        foreach ($row in @($rows)) { if ($row.document) { Note-Recipe $row.document } }
    }
    $script:ChangedSince = $now
    return @($script:Waiting.Keys)
}

# ---------- what the manager sees ----------
# Kept in memory and written to the household after each change.
$script:Log = New-Object System.Collections.ArrayList   # newest last, up to $LogMax
$script:Runs = New-Object System.Collections.ArrayList  # one per read, up to $RunsMax
$LogMax = 200
$RunsMax = 500
$DetailMax = 8000
# Separates an error's short message from its full detail inside one thrown message
$Sep = [string][char]31
$script:Status = [ordered]@{}
$script:Config = [ordered]@{ checkEveryMinutes = 2; paused = $false; model = ''; maxPerRound = 0;
    limitPauseMinutes = 30; extraInstructions = ''; checkNow = 0 }
$script:LastCheckNow = 0
$script:ClaudeVersion = ''

function Now-Ms { [long]([DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()) }

function Cut($text, $max) {
    $t = "$text"
    if ($t.Length -le $max) { return $t }
    return $t.Substring(0, $max) + "`n... ($($t.Length - $max) more characters)"
}

# Everything about an error: the message, the HTTP status and the server's reply
function Describe-Error($err) {
    $parts = @("$($err.Exception.Message)")
    try {
        if ($err.Exception.Response) { $parts += "HTTP status: $([int]$err.Exception.Response.StatusCode) $($err.Exception.Response.StatusDescription)" }
    } catch { }
    if ($err.ErrorDetails -and $err.ErrorDetails.Message) { $parts += "Server said: $($err.ErrorDetails.Message)" }
    if ($err.InvocationInfo) { $parts += "At: $($err.InvocationInfo.PositionMessage)" }
    if ($err.ScriptStackTrace) { $parts += "Script stack:`n$($err.ScriptStackTrace)" }
    return ($parts -join "`n")
}

# Writes a document the phones never list, quietly: a failure here mustn't stop reading
function Put-Report($name, $object) {
    try {
        $json = ConvertTo-Json -InputObject $object -Depth 8 -Compress
        Put-Json "photodata/$name" $json
    } catch {
        Add-Content -Path (Join-Path $Here 'pc-reader.log') -Value "  (couldn't update $name for the manager: $($_.Exception.Message))" -Encoding UTF8
    }
}

# One line in the log: level is info, ok, warn or error. Detail can be long (Claude's output).
function Log-Event($level, $message, $detail = '', $recipeId = '', $recipe = '') {
    Say $message
    if ($detail) { Add-Content -Path (Join-Path $Here 'pc-reader.log') -Value ("    " + ($detail -replace "`n", "`n    ")) -Encoding UTF8 }
    [void]$script:Log.Add([ordered]@{ at = (Now-Ms); level = $level; message = "$message";
        detail = (Cut $detail $DetailMax); recipeId = "$recipeId"; recipe = "$recipe" })
    while ($script:Log.Count -gt $LogMax) { $script:Log.RemoveAt(0) }
    # keep the document well under Firestore's 1 MB
    while ($script:Log.Count -gt 20 -and (ConvertTo-Json -InputObject @{ entries = $script:Log } -Depth 6 -Compress).Length -gt 800000) {
        $script:Log.RemoveAt(0)
    }
    Put-Report 'reader-log' ([ordered]@{ entries = @($script:Log) })
}

function Set-Status($state, $text, $current = $null) {
    $script:Status = [ordered]@{
        version = $ReaderVersion
        machine = $env:COMPUTERNAME
        user = $env:USERNAME
        household = $Household
        startedAt = $script:StartedAt
        lastSeen = (Now-Ms)
        state = $state            # idle, reading, paused, limit, error, stopped
        text = "$text"
        current = $current
        pausedUntil = $(if ($script:PauseUntil -gt (Get-Date)) { [long]([DateTimeOffset]$script:PauseUntil).ToUnixTimeMilliseconds() } else { 0 })
        nextCheck = $script:NextCheck
        waiting = $script:WaitingCount
        claudeVersion = $script:ClaudeVersion
        claudePath = "$((Get-Command claude -ErrorAction SilentlyContinue).Source)"
        powershell = "$($PSVersionTable.PSVersion)"
        windows = "$([Environment]::OSVersion.VersionString)"
        config = $script:Config
    }
    Put-Report 'reader-status' $script:Status
}

# Loads what's already there, so the log and the record carry on after a restart
function Load-Reports {
    try {
        $j = Get-Json 'photodata/reader-log'
        if ($j) { foreach ($e in @(($j | ConvertFrom-Json).entries)) { if ($e) { [void]$script:Log.Add($e) } } }
    } catch { }
    try {
        $j = Get-Json 'photodata/reader-runs'
        if ($j) { foreach ($e in @(($j | ConvertFrom-Json).runs)) { if ($e) { [void]$script:Runs.Add($e) } } }
    } catch { }
}

function Add-Run($run) {
    [void]$script:Runs.Add($run)
    while ($script:Runs.Count -gt $RunsMax) { $script:Runs.RemoveAt(0) }
    Put-Report 'reader-runs' ([ordered]@{ runs = @($script:Runs) })
}

# Settings from the manager (photodata/reader-config); anything missing keeps its default
function Load-Config {
    try {
        $j = Get-Json 'photodata/reader-config'
        if (-not $j) { return }
        $c = $j | ConvertFrom-Json
        foreach ($k in @($script:Config.Keys)) {
            if ($null -ne $c.$k) { $script:Config[$k] = $c.$k }
        }
    } catch { }
}

# ---------- reading with Claude ----------
# The instructions. The answer's shape must match ClaudeCard.fromAnswer in the app.
function Get-Prompt($files) {
    $list = ($files | ForEach-Object { "- $_" }) -join "`n"
    $extra = "$($script:Config.extraInstructions)".Trim()
    if ($extra) { $extra = "`nAlso, from the household:`n$extra" }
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
- If there's no recipe in the photos, reply {"error": "why"}.$extra
"@
}

function Read-Recipe($id) {
    $json = Get-Json "recipes/$id"
    if (-not $json) {
        # deleted on a phone: nothing to read
        if ($script:Waiting.Contains($id)) { $script:Waiting.Remove($id) }
        return
    }
    $name = if ($json -match '"name":"((?:[^"\\]|\\.)*)"') { $Matches[1] } else { $id }
    $script:CurrentName = $name
    $pages = @()
    for ($n = 0; $n -lt 10; $n++) {
        $b64 = Get-Json "photodata/$id-page$n"
        if (-not $b64) { break }
        $pages += ,[Convert]::FromBase64String($b64)
    }
    if ($pages.Count -eq 0) {
        Log-Event 'warn' "$name : its photo hasn't arrived yet, will try again" `
            "The phone that took it uploads the photo when it's online with the app open. Nothing to do here unless this stays for hours: then open the app on that phone." $id $name
        return
    }

    $started = Get-Date
    Set-Status 'reading' "Reading $name" ([ordered]@{ id = $id; name = $name; pages = $pages.Count; startedAt = (Now-Ms) })
    $dir = Join-Path ([IO.Path]::GetTempPath()) ("yk-card-" + [Guid]::NewGuid().ToString('N'))
    New-Item -ItemType Directory -Path $dir | Out-Null
    $files = @()
    $bytes = 0
    for ($i = 0; $i -lt $pages.Count; $i++) {
        $f = Join-Path $dir ("page{0}.jpg" -f ($i + 1))
        [IO.File]::WriteAllBytes($f, $pages[$i])
        $bytes += $pages[$i].Length
        $files += $f
    }
    $status = 'read'
    $answer = ''
    $run = [ordered]@{ at = (Now-Ms); recipeId = $id; recipe = $name; pages = $pages.Count; photoBytes = $bytes;
        ok = $false; seconds = 0; turns = 0; inputTokens = 0; outputTokens = 0; cacheTokens = 0; cost = 0;
        model = "$($script:Config.model)"; error = '' }
    $errFile = Join-Path $dir 'stderr.txt'
    $text = ''; $errText = ''; $exit = 0
    try {
        Push-Location $dir
        $claudeArgs = @('-p', '--output-format', 'json', '--allowedTools', 'Read')
        if ("$($script:Config.model)".Trim()) { $claudeArgs += @('--model', "$($script:Config.model)".Trim()) }
        # Windows PowerShell turns a program's error output into errors, which 'Stop' would
        # treat as fatal: let it run, and keep that output in a file to show the manager
        $ErrorActionPreference = 'Continue'
        $out = (Get-Prompt $files) | & claude @claudeArgs 2> $errFile
        $exit = $LASTEXITCODE
        $ErrorActionPreference = 'Stop'
        Pop-Location
        $text = ($out | Out-String)
        if (Test-Path $errFile) { $errText = (Get-Content $errFile -Raw -ErrorAction SilentlyContinue) }
        $run.seconds = [math]::Round(((Get-Date) - $started).TotalSeconds, 1)
        $full = "Command: claude $($claudeArgs -join ' ')`nExit code: $exit`nTook: $($run.seconds)s`n`n--- Claude Code output ---`n$text`n--- Claude Code errors (stderr) ---`n$errText"
        if (-not $text.Trim()) {
            throw "FAIL Claude Code didn't answer (is it installed and signed in? Try 'claude' in a terminal)$Sep$full"
        }
        $limit = '(?i)usage limit|limit reached|rate limit|overloaded|5-hour limit|weekly limit'
        if ($text.IndexOf('{') -lt 0) {
            if ("$text $errText" -match $limit) { throw "LIMIT $($text.Trim())$Sep$full" }
            throw "FAIL Claude Code said: $(Cut $text.Trim() 300)$Sep$full"
        }
        $reply = $text.Substring($text.IndexOf('{')) | ConvertFrom-Json
        $run.turns = [int]$reply.num_turns
        $run.cost = [double]$reply.total_cost_usd
        if ($reply.usage) {
            $run.inputTokens = [int]$reply.usage.input_tokens
            $run.outputTokens = [int]$reply.usage.output_tokens
            $run.cacheTokens = [int]$reply.usage.cache_read_input_tokens + [int]$reply.usage.cache_creation_input_tokens
        }
        if ($reply.is_error) {
            if ("$($reply.result)" -match $limit) { throw "LIMIT $($reply.result)$Sep$full" }
            $status = "failed: $(Cut "$($reply.result)".Trim() 200)"
            $run.error = "$($reply.result)"
            Log-Event 'error' "$name : couldn't be read: $($reply.result)" $full $id $name
        } else {
            $answer = "$($reply.result)"
            if ($answer -match '"error"\s*:\s*"([^"]*)"') {
                $run.error = $Matches[1]
                Log-Event 'warn' "$name : no recipe found in the photo ($($Matches[1]))" $full $id $name
            } else {
                $run.ok = $true
                Log-Event 'ok' "$name : read in $($run.seconds)s ($($run.turns) turns, $($run.inputTokens + $run.outputTokens + $run.cacheTokens) tokens)" `
                    "Claude's answer:`n$answer`n`n$full" $id $name
            }
        }
    } catch {
        $msg = $_.Exception.Message
        if (-not $run.seconds) { $run.seconds = [math]::Round(((Get-Date) - $started).TotalSeconds, 1) }
        $run.error = $msg.Split([char[]]@([char]31), 2)[0]
        if (-not ($msg.StartsWith('LIMIT'))) { Add-Run $run }
        throw
    } finally {
        $ErrorActionPreference = 'Stop'
        if ((Get-Location).Path -eq $dir) { Pop-Location }
        Remove-Item -Recurse -Force $dir -ErrorAction SilentlyContinue
    }
    Add-Run $run

    $script:Attempts.Remove($id)
    if ($status -eq 'read') {
        $with = '"aiStatus":"read","aiResult":' + (ConvertTo-Json -InputObject $answer -Compress)
    } else {
        $with = '"aiStatus":' + (ConvertTo-Json -InputObject $status -Compress)
    }
    if ($script:Waiting.Contains($id)) { $script:Waiting.Remove($id) }
    if (-not (Set-RecipeStatus $id $with)) {
        Log-Event 'info' "$name : changed on a phone while it was being read, so the answer wasn't used" '' $id $name
    }
}

# Puts the answer (or a failure) on the recipe in place of "waiting". Reads it again just
# before, in case a phone changed it meanwhile; false if it's no longer waiting.
function Set-RecipeStatus($id, $with) {
    $json = Get-Json "recipes/$id"
    if (-not $json -or $json -notmatch $QueuedStatus) { return $false }
    # swap the status, once ('$' doubled: it's special in a replacement)
    $new = ([regex]$QueuedStatus).Replace($json, $with.Replace('$', '$$'), 1)
    Put-Json "recipes/$id" $new
    return $true
}

$script:PauseUntil = [DateTime]::MinValue
# Tries per recipe that went wrong in a way that isn't the usage limit; after
# $MaxAttempts it's marked "couldn't be read", so it doesn't go round for ever
$script:Attempts = @{}
$MaxAttempts = 3
$script:CurrentName = ''
$script:NextCheck = 0
$script:WaitingCount = 0
$script:StartedAt = Now-Ms

# ---------- New ideas: brand-new recipes asked for on the phones ----------
# A phone puts a request in photodata/ask-<id> (with the instructions for Claude already
# written, see core/RecipeAsk) and lists it in photodata/asks. This answers waiting ones.
$script:AsksDone = @{}   # ids already answered (or not ours to answer), so they're not read again

function Answer-Asks {
    $j = Get-Json 'photodata/asks'
    if (-not $j) { return }
    $ids = @(($j | ConvertFrom-Json).ids)
    foreach ($id in $ids) {
        if (-not $id -or $script:AsksDone.Contains("$id")) { continue }
        $askJson = Get-Json "photodata/ask-$id"
        if (-not $askJson) { $script:AsksDone["$id"] = $true; continue }
        $ask = $askJson | ConvertFrom-Json
        if ($ask.status -ne 'waiting') { $script:AsksDone["$id"] = $true; continue }
        Answer-Ask $id $ask
    }
}

function Answer-Ask($id, $ask) {
    $what = "New ideas ($($ask.meal), $(if ($ask.main) { $ask.main } else { $ask.kind }))"
    $started = Get-Date
    Set-Status 'reading' "Coming up with $what" ([ordered]@{ id = "ask-$id"; name = $what; pages = 0; startedAt = (Now-Ms) })
    $dir = Join-Path ([IO.Path]::GetTempPath()) ("yk-ask-" + [Guid]::NewGuid().ToString('N'))
    New-Item -ItemType Directory -Path $dir | Out-Null
    $errFile = Join-Path $dir 'stderr.txt'
    $run = [ordered]@{ at = (Now-Ms); recipeId = "ask-$id"; recipe = $what; pages = 0; photoBytes = 0;
        ok = $false; seconds = 0; turns = 0; inputTokens = 0; outputTokens = 0; cacheTokens = 0; cost = 0;
        model = "$($script:Config.model)"; error = '' }
    try {
        Push-Location $dir
        $claudeArgs = @('-p', '--output-format', 'json')
        if ("$($script:Config.model)".Trim()) { $claudeArgs += @('--model', "$($script:Config.model)".Trim()) }
        $ErrorActionPreference = 'Continue'
        $out = "$($ask.prompt)" | & claude @claudeArgs 2> $errFile
        $exit = $LASTEXITCODE
        $ErrorActionPreference = 'Stop'
        Pop-Location
        $text = ($out | Out-String)
        $errText = if (Test-Path $errFile) { Get-Content $errFile -Raw -ErrorAction SilentlyContinue } else { '' }
        $run.seconds = [math]::Round(((Get-Date) - $started).TotalSeconds, 1)
        $full = "Exit code: $exit`nTook: $($run.seconds)s`n`n--- Claude Code output ---`n$text`n--- Claude Code errors (stderr) ---`n$errText"
        $limit = '(?i)usage limit|limit reached|rate limit|overloaded|5-hour limit|weekly limit'
        if (-not $text.Trim() -or $text.IndexOf('{') -lt 0) {
            if ("$text $errText" -match $limit) { throw "LIMIT $($text.Trim())$Sep$full" }
            throw "FAIL Claude Code didn't answer$Sep$full"
        }
        $reply = $text.Substring($text.IndexOf('{')) | ConvertFrom-Json
        $run.turns = [int]$reply.num_turns
        if ($reply.usage) {
            $run.inputTokens = [int]$reply.usage.input_tokens
            $run.outputTokens = [int]$reply.usage.output_tokens
            $run.cacheTokens = [int]$reply.usage.cache_read_input_tokens + [int]$reply.usage.cache_creation_input_tokens
        }
        if ($reply.is_error) {
            if ("$($reply.result)" -match $limit) { throw "LIMIT $($reply.result)$Sep$full" }
            throw "FAIL $(Cut "$($reply.result)".Trim() 200)$Sep$full"
        }
        # read it again just before saving, in case a phone removed it meanwhile
        $fresh = Get-Json "photodata/ask-$id"
        if (-not $fresh) { $script:AsksDone[$id] = $true; return }
        $doc = $fresh | ConvertFrom-Json
        $doc.status = 'done'
        $doc.answer = "$($reply.result)"
        $doc.answeredAt = Now-Ms
        Put-Json "photodata/ask-$id" (ConvertTo-Json -InputObject $doc -Depth 10 -Compress)
        $script:AsksDone[$id] = $true
        $run.ok = $true
        Log-Event 'ok' "$what : came up with new recipes in $($run.seconds)s" "Claude's answer:`n$($reply.result)`n`n$full" "ask-$id" $what
    } catch {
        $msg = $_.Exception.Message
        if (-not $run.seconds) { $run.seconds = [math]::Round(((Get-Date) - $started).TotalSeconds, 1) }
        $run.error = $msg.Split([char[]]@([char]31), 2)[0]
        if (-not $msg.StartsWith('LIMIT')) {
            # anything but the usage limit: tell the phones, rather than trying for ever
            try {
                $fresh = Get-Json "photodata/ask-$id"
                if ($fresh) {
                    $doc = $fresh | ConvertFrom-Json
                    $doc.status = "failed: $(Cut ($run.error -replace '^FAIL ', '') 200)"
                    Put-Json "photodata/ask-$id" (ConvertTo-Json -InputObject $doc -Depth 10 -Compress)
                }
                $script:AsksDone[$id] = $true
            } catch { }
        }
        Add-Run $run
        throw
    } finally {
        $ErrorActionPreference = 'Stop'
        if ((Get-Location).Path -eq $dir) { Pop-Location }
        Remove-Item -Recurse -Force $dir -ErrorAction SilentlyContinue
    }
    Add-Run $run
}

function Round {
    SignIn
    if ($script:Config.paused) {
        Set-Status 'paused' 'Paused from the desktop manager'
        return
    }
    $forced = [long]$script:Config.checkNow -gt $script:LastCheckNow
    if ($forced) { $script:LastCheckNow = [long]$script:Config.checkNow; $script:PauseUntil = [DateTime]::MinValue }
    if ((Get-Date) -lt $script:PauseUntil) {
        Set-Status 'limit' "Claude's usage limit: carrying on at $('{0:HH:mm}' -f $script:PauseUntil)"
        return
    }
    try { Answer-Asks }
    catch {
        $msg = $_.Exception.Message
        $parts = $msg.Split([char[]]@([char]31), 2)
        $detail = if ($parts.Count -gt 1) { $parts[1] } else { Describe-Error $_ }
        if ($msg.StartsWith('LIMIT')) {
            $script:PauseUntil = (Get-Date).AddMinutes([int]$script:Config.limitPauseMinutes)
            Log-Event 'warn' "Claude's usage limit reached. New ideas stay waiting; trying again at $('{0:HH:mm}' -f $script:PauseUntil)." $detail
            Set-Status 'limit' "Claude's usage limit: carrying on at $('{0:HH:mm}' -f $script:PauseUntil)"
            return
        }
        Log-Event 'error' "New ideas: $($parts[0] -replace '^FAIL ', '')" $detail
    }
    $waiting = @(Get-Waiting)
    $script:WaitingCount = $waiting.Count
    if ($waiting.Count -eq 0) {
        Set-Status 'idle' 'Nothing waiting'
        return
    }
    $max = [int]$script:Config.maxPerRound
    if ($max -gt 0 -and $waiting.Count -gt $max) { $waiting = $waiting[0..($max - 1)] }
    Log-Event 'info' "$($script:WaitingCount) waiting to be processed$(if ($forced) { ' (checked now from the manager)' })"
    foreach ($id in $waiting) {
        $script:CurrentName = $id
        try { Read-Recipe $id }
        catch {
            $msg = $_.Exception.Message
            $parts = $msg.Split([char[]]@([char]31), 2)
            $detail = if ($parts.Count -gt 1) { $parts[1] } else { Describe-Error $_ }
            if ($msg.StartsWith('LIMIT')) {
                # Claude's usage limit: the rest stay queued; try again later
                $script:PauseUntil = (Get-Date).AddMinutes([int]$script:Config.limitPauseMinutes)
                Log-Event 'warn' "Claude's usage limit reached. The rest stay in the queue; trying again at $('{0:HH:mm}' -f $script:PauseUntil)." $detail $id
                Set-Status 'limit' "Claude's usage limit: carrying on at $('{0:HH:mm}' -f $script:PauseUntil)"
                return
            }
            $why = $parts[0] -replace '^FAIL ', ''
            $tries = 1 + [int]$script:Attempts[$id]
            $script:Attempts[$id] = $tries
            Log-Event 'error' "$($script:CurrentName) : $why (try $tries of $MaxAttempts)" $detail $id $script:CurrentName
            if ($tries -ge $MaxAttempts) {
                $script:Attempts.Remove($id)
                if ($script:Waiting.Contains($id)) { $script:Waiting.Remove($id) }
                try {
                    [void](Set-RecipeStatus $id ('"aiStatus":' + (ConvertTo-Json -InputObject "failed: $(Cut $why 200)" -Compress)))
                    Log-Event 'error' "$($script:CurrentName) : gave up after $MaxAttempts tries; it shows 'Couldn't be read' on the phones" '' $id $script:CurrentName
                } catch { }
            }
        }
    }
    $script:WaitingCount = $script:Waiting.Count
    Set-Status 'idle' $(if ($script:WaitingCount) { "$($script:WaitingCount) still waiting" } else { 'Nothing waiting' })
}

function Claude-Version {
    try { return ((& claude --version 2>&1) | Out-String).Trim() } catch { return "couldn't run claude --version: $($_.Exception.Message)" }
}

if ($Once) {
    if (-not (Get-Command claude -ErrorAction SilentlyContinue)) {
        Write-Host "Claude Code isn't installed (or isn't on the PATH). See https://claude.com/claude-code"
        exit 1
    }
    try {
        SignIn
        $script:ClaudeVersion = Claude-Version
        Load-Reports
        Round
        Say "Connected to household $Household. All working."
    }
    catch { Write-Host "Couldn't reach the household: $(Describe-Error $_)"; exit 1 }
    exit 0
}

try { SignIn; Load-Reports } catch { Say "Couldn't sign in yet: $($_.Exception.Message)" }
$script:ClaudeVersion = Claude-Version
Log-Event 'info' "Started on $env:COMPUTERNAME (reader $ReaderVersion, $($script:ClaudeVersion))"
$lastRound = [DateTime]::MinValue
$lastBeat = Get-Date
$lastConfig = [DateTime]::MinValue
while ($true) {
    try {
        # its settings once a minute (every read counts towards Firestore's daily allowance)
        if (((Get-Date) - $lastConfig).TotalSeconds -ge 60) { Load-Config; $lastConfig = Get-Date }
        $every = [math]::Max(1, [int]$script:Config.checkEveryMinutes)
        $due = ((Get-Date) - $lastRound).TotalMinutes -ge $every -or [long]$script:Config.checkNow -gt $script:LastCheckNow
        if ($due) {
            $lastRound = Get-Date
            $script:NextCheck = [long]([DateTimeOffset]$lastRound.AddMinutes($every)).ToUnixTimeMilliseconds()
            Round
        } elseif (((Get-Date) - $lastBeat).TotalSeconds -ge 60 -and $script:Status.Count) {
            $lastBeat = Get-Date
            # still here: keep "last seen" fresh for the manager
            $script:Status.lastSeen = Now-Ms
            Put-Report 'reader-status' $script:Status
        }
    } catch {
        Log-Event 'error' "Couldn't check the queue (will try again): $($_.Exception.Message)" (Describe-Error $_)
        Set-Status 'error' "Couldn't check the queue: $($_.Exception.Message)"
    }
    Start-Sleep -Seconds 15
}
