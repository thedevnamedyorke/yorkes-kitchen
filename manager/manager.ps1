# Yorke's Kitchen Manager
#
# Everything in your household on the computer: what the laptop reader is doing (with every
# error in full), the phones and their settings, metrics, recipes, this week's plan, the
# kitchen, history, the household's settings, and your households. Themes and options too.
# It opens as its own window (Edge's or Chrome's app mode) and talks to the household sync
# directly, so changes show up on the phones in a second or two.
#
# Install once (makes a "Yorke's Kitchen" icon on the desktop):
#   powershell -ExecutionPolicy Bypass -File .\Yorkes-Kitchen-Manager.ps1 -Install
# After that, double-click the desktop icon.

param([switch]$Install)
$ErrorActionPreference = 'Stop'
$Dir = Join-Path $env:LOCALAPPDATA 'YorkesKitchen\manager'

# The page and the icon, packed in so this one file is all you need
$HtmlB64 = '@@HTML@@'
$IcoB64 = '@@ICO@@'

function Write-Files {
    New-Item -ItemType Directory -Force -Path $Dir | Out-Null
    [IO.File]::WriteAllBytes((Join-Path $Dir 'manager.html'), [Convert]::FromBase64String($HtmlB64))
    [IO.File]::WriteAllBytes((Join-Path $Dir 'yorkes-kitchen.ico'), [Convert]::FromBase64String($IcoB64))
}

# The household the laptop's PC reader uses, if it's set up, to start with
function Get-Household {
    $props = Join-Path $env:LOCALAPPDATA 'YorkesKitchen\pc-reader.properties'
    if (Test-Path $props) {
        foreach ($l in Get-Content $props) { if ($l -match '^\s*household\s*=\s*(\S+)') { return $Matches[1] } }
    }
    return ''
}

function Find-Browser {
    foreach ($exe in 'msedge.exe', 'chrome.exe') {
        foreach ($root in 'HKLM:', 'HKCU:') {
            $p = (Get-ItemProperty "$root\SOFTWARE\Microsoft\Windows\CurrentVersion\App Paths\$exe" -ErrorAction SilentlyContinue).'(default)'
            if ($p -and (Test-Path $p)) { return $p }
        }
    }
    return $null
}

function Open-Manager {
    $url = ([Uri](Join-Path $Dir 'manager.html')).AbsoluteUri
    $hh = Get-Household
    if ($hh) { $url += "?household=$hh" }
    $browser = Find-Browser
    if ($browser) {
        # app mode: its own window with no tabs or address bar, like a desktop app
        Start-Process $browser -ArgumentList "--app=`"$url`"", '--window-size=1400,900'
    } else {
        Start-Process $url
    }
}

Write-Files

if ($Install) {
    $self = Join-Path $Dir 'Yorkes-Kitchen-Manager.ps1'
    if ($MyInvocation.MyCommand.Path -ne $self) { Copy-Item -Force $MyInvocation.MyCommand.Path $self }
    Unblock-File $self
    $desktop = [Environment]::GetFolderPath('Desktop')
    $shell = New-Object -ComObject WScript.Shell
    $lnk = $shell.CreateShortcut((Join-Path $desktop "Yorke's Kitchen.lnk"))
    $lnk.TargetPath = (Get-Command powershell.exe).Source
    $lnk.Arguments = "-NoProfile -WindowStyle Hidden -ExecutionPolicy Bypass -File `"$self`""
    $lnk.IconLocation = (Join-Path $Dir 'yorkes-kitchen.ico')
    $lnk.Description = "Yorke's Kitchen Manager"
    $lnk.WorkingDirectory = $Dir
    $lnk.Save()
    Write-Host "Done: there's a Yorke's Kitchen icon on your desktop. Opening it now..."
}

Open-Manager
