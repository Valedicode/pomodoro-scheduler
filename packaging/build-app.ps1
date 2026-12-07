# Builds the app as a Windows folder with its own PomodoroScheduler.exe (Java and JavaFX included).
#
#   powershell -ExecutionPolicy Bypass -File packaging\build-app.ps1             # build into target\app
#   powershell -ExecutionPolicy Bypass -File packaging\build-app.ps1 -Install    # build, install, add shortcuts
#
# Needs a JDK (for jpackage) and Maven. -SkipTests builds without running the tests.
param([switch]$Install, [switch]$SkipTests)

$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$name = 'PomodoroScheduler'
$title = 'Pomodoro Scheduler'
$installDir = Join-Path $env:LOCALAPPDATA $name

# fail before the long build if the installed app is still open
if ($Install -and (Get-Process -Name $name -ErrorAction SilentlyContinue)) {
    throw "$title is running. Close it and try again."
}

$settings = cmd /c "java -XshowSettings:properties -version 2>&1"
$javaHome = ($settings | Select-String 'java\.home = (.+)').Matches[0].Groups[1].Value.Trim()
$jpackage = Join-Path $javaHome 'bin\jpackage.exe'
if (-not (Test-Path $jpackage)) { throw "No jpackage in $javaHome. A full JDK is needed." }

$staging = Join-Path $root 'target\package-input'
$mavenArgs = @('-q', '-f', (Join-Path $root 'pom.xml'), 'clean', 'package', 'dependency:copy-dependencies',
    '-DincludeScope=runtime', "-DoutputDirectory=$staging")
if ($SkipTests) { $mavenArgs += '-DskipTests' }
& mvn @mavenArgs
if ($LASTEXITCODE -ne 0) { throw 'The Maven build failed.' }

$version = ([xml](Get-Content (Join-Path $root 'pom.xml'))).project.version
$jar = "pomodoro-scheduler-$version.jar"
Copy-Item (Join-Path $root "target\$jar") $staging

$out = Join-Path $root 'target\app'
& $jpackage --type app-image --name $name --app-version ($version -replace '-SNAPSHOT', '') `
    --input $staging --main-jar $jar --main-class pomodoro.ui.Launcher `
    --icon (Join-Path $PSScriptRoot 'pomo.ico') --add-modules 'java.base,java.desktop,jdk.unsupported' --java-options '--enable-native-access=ALL-UNNAMED' --dest $out
if ($LASTEXITCODE -ne 0) { throw 'jpackage failed.' }
$built = Join-Path $out $name
Write-Output "Built $built (version $version)"

if (-not $Install) { return }

if (Test-Path $installDir) {
    # only ever replace a folder that is an earlier install of this app
    if (-not (Test-Path (Join-Path $installDir "$name.exe"))) {
        throw "$installDir exists but is not an install of $title; not touching it."
    }
    Remove-Item -Recurse -Force $installDir
}
Copy-Item -Recurse $built $installDir

$shell = New-Object -ComObject WScript.Shell
foreach ($folder in 'Desktop', 'Programs') {
    $link = $shell.CreateShortcut((Join-Path ([Environment]::GetFolderPath($folder)) "$title.lnk"))
    $link.TargetPath = Join-Path $installDir "$name.exe"
    $link.WorkingDirectory = $installDir
    $link.Description = 'pomo/day: plan the day and run the timer'
    $link.Save()
}
Write-Output "Installed to $installDir with a desktop and a Start menu shortcut."
