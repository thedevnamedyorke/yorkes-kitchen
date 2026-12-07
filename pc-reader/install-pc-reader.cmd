@echo off
rem Yorke's Kitchen PC reader: reads recipe photos queued on the phones ("Read with Claude").
rem Put this next to pc-reader.ps1 and double-click it. Run it again to change the code.
setlocal
set "DIR=%LOCALAPPDATA%\YorkesKitchen"
set "STARTUP=%APPDATA%\Microsoft\Windows\Start Menu\Programs\Startup"

where claude >nul 2>nul || (echo Claude Code is needed, signed in with your Claude plan: https://claude.com/claude-code & pause & exit /b 1)

echo.
echo In the app on your phone: Settings, Household code. It looks like YK-ABCD-EFGH.
set /p CODE=Household code: 

if not exist "%DIR%" mkdir "%DIR%"
copy /y "%~dp0pc-reader.ps1" "%DIR%\pc-reader.ps1" >nul
> "%DIR%\pc-reader.properties" echo household=%CODE%

echo.
echo Checking it works...
powershell -NoProfile -ExecutionPolicy Bypass -File "%DIR%\pc-reader.ps1" -Once || (echo. & echo Something went wrong: see the message above. & pause & exit /b 1)

rem start with Windows, hidden in the background
> "%STARTUP%\Yorkes Kitchen PC reader.cmd" echo @start "" /min powershell -NoProfile -WindowStyle Hidden -ExecutionPolicy Bypass -File "%DIR%\pc-reader.ps1"
start "" /min powershell -NoProfile -WindowStyle Hidden -ExecutionPolicy Bypass -File "%DIR%\pc-reader.ps1"

echo.
echo Done. It runs whenever this laptop is on and reads photos sent with "Read with Claude".
echo Its log is in %DIR%\pc-reader.log
echo To stop it for good, delete "Yorkes Kitchen PC reader" from the Startup folder (Win+R, shell:startup).
pause
