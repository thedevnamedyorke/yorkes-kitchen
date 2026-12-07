@echo off
rem Yorke's Kitchen PC reader: reads recipe photos queued on the phones with Claude.
rem Put this file next to pc-reader.jar and double-click it. Run it again to change the code.
setlocal
set "DIR=%LOCALAPPDATA%\YorkesKitchen"
set "STARTUP=%APPDATA%\Microsoft\Windows\Start Menu\Programs\Startup"

where javaw >nul 2>nul || (echo Java is needed: install it from https://adoptium.net ^(Java 17 or newer^) and run this again. & pause & exit /b 1)
where claude >nul 2>nul || (echo Claude Code is needed, signed in with your Claude plan: see https://claude.com/claude-code & pause & exit /b 1)

echo.
echo In the app on your phone: Settings, Household code. It looks like YK-ABCD-EFGH.
set /p CODE=Household code: 
set /p PEOPLE=How many people do you usually cook for? [2]: 
if "%PEOPLE%"=="" set PEOPLE=2

if not exist "%DIR%" mkdir "%DIR%"
taskkill /f /fi "WINDOWTITLE eq YorkesKitchenPcReader" >nul 2>nul
copy /y "%~dp0pc-reader.jar" "%DIR%\pc-reader.jar" >nul
(
  echo household=%CODE%
  echo people=%PEOPLE%
  echo claude=claude
) > "%DIR%\pc-reader.properties"

rem start with Windows, quietly in the background
(
  echo @echo off
  echo start "YorkesKitchenPcReader" /min javaw -jar "%DIR%\pc-reader.jar"
) > "%STARTUP%\Yorkes Kitchen PC reader.cmd"

echo.
echo Checking it works...
java -jar "%DIR%\pc-reader.jar" --once || (echo Something went wrong: see the message above. & pause & exit /b 1)
start "YorkesKitchenPcReader" /min javaw -jar "%DIR%\pc-reader.jar"
echo.
echo Done. It runs whenever this laptop is on, and reads photos sent with "Read with Claude".
echo Its log is in %DIR%\pc-reader.log
echo To stop it for good, delete "%STARTUP%\Yorkes Kitchen PC reader.cmd"
pause
