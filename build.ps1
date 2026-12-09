param(
    [string]$ProcessStudioDir = $env:PROCESS_STUDIO_HOME,
    [switch]$SkipDeploy,
    [switch]$CreateReleaseZip,
    [string]$Version = "1.0.0"
)

$ErrorActionPreference = "Stop"

$workspaceRoot = Split-Path -Parent $PSScriptRoot

# Locate JDK 21+ (local workspace .tools/jdk-21, JAVA_HOME, or PATH)
$localJdkBin = Join-Path $workspaceRoot ".tools\jdk-21\bin"
if (Test-Path (Join-Path $localJdkBin "javac.exe")) {
    $javac = Join-Path $localJdkBin "javac.exe"
    $jarExe = Join-Path $localJdkBin "jar.exe"
} elseif ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME "bin\javac.exe"))) {
    $javac = Join-Path $env:JAVA_HOME "bin\javac.exe"
    $jarExe = Join-Path $env:JAVA_HOME "bin\jar.exe"
} else {
    $javacCmd = Get-Command javac -ErrorAction SilentlyContinue
    $jarCmd = Get-Command jar -ErrorAction SilentlyContinue
    if (-not $javacCmd -or -not $jarCmd) {
        throw "JDK 21 not found. Install JDK 21 and set JAVA_HOME or add javac/jar to PATH."
    }
    $javac = $javacCmd.Source
    $jarExe = $jarCmd.Source
}

# Locate Process Studio directory
if (-not $ProcessStudioDir) {
    $candidateLocal = Join-Path $workspaceRoot "process-studio"
    if (Test-Path (Join-Path $candidateLocal "lib")) {
        $ProcessStudioDir = $candidateLocal
    } else {
        throw "Process Studio directory not found. Pass -ProcessStudioDir <path> or set PROCESS_STUDIO_HOME."
    }
}
if (-not (Test-Path (Join-Path $ProcessStudioDir "lib"))) {
    throw "Invalid Process Studio directory: '$ProcessStudioDir' (missing 'lib' folder)."
}

$classpath = @(
    (Join-Path $ProcessStudioDir "lib\*"),
    (Join-Path $ProcessStudioDir "libswt\win64\*")
) -join ";"

$buildDir = Join-Path $PSScriptRoot "build"
$classesDir = Join-Path $buildDir "classes"
$manifestFile = Join-Path $buildDir "MANIFEST.MF"
$distJar = Join-Path $buildDir "importarestae.jar"
$deployDir = Join-Path $ProcessStudioDir "psplugins\ImportaRestAE"
$legacyDeployDir = Join-Path $ProcessStudioDir "psplugins\AE-RestImporter"

if (Test-Path $buildDir) {
    Remove-Item -Recurse -Force $buildDir
}
New-Item -ItemType Directory -Force -Path $classesDir | Out-Null

$sources = Get-ChildItem -Path (Join-Path $PSScriptRoot "src") -Filter "*.java" -Recurse | Select-Object -ExpandProperty FullName
Write-Host "Compiling $($sources.Count) Java files..."
& $javac --release 21 -proc:none -encoding UTF-8 -cp $classpath -d $classesDir $sources
if ($LASTEXITCODE -ne 0) {
    exit $LASTEXITCODE
}

$manifestContent = @(
    "Manifest-Version: 1.0",
    "Implementation-Title: ImportaRestAE",
    "Implementation-Version: 4.7",
    "PS-Framework-Version: 4",
    "Plugin-Build-Number: 1",
    "Plugin-Id: ImportaRestAE",
    "Plugin-Major-Version: 1",
    "Plugin-Minor-Version: 0",
    ""
) -join "`r`n"
[IO.File]::WriteAllText($manifestFile, $manifestContent)

& $jarExe --create --file $distJar --manifest $manifestFile -C $classesDir .
if ($LASTEXITCODE -ne 0) {
    exit $LASTEXITCODE
}

if (-not $SkipDeploy) {
    if (Test-Path $legacyDeployDir) {
        Remove-Item -Recurse -Force $legacyDeployDir
    }
    New-Item -ItemType Directory -Force -Path $deployDir | Out-Null
    Copy-Item -Force $distJar (Join-Path $deployDir "importarestae.jar")
    Write-Host "Deployed to $(Join-Path $deployDir 'importarestae.jar')"
}

if ($CreateReleaseZip) {
    $releaseDir = Join-Path $buildDir "release"
    $stageDir = Join-Path $releaseDir "stage"
    $pluginStage = Join-Path $stageDir "ImportaRestAE"
    New-Item -ItemType Directory -Force -Path $pluginStage | Out-Null
    Copy-Item -Force $distJar (Join-Path $pluginStage "importarestae.jar")
    foreach ($helper in @("install.ps1", "install.bat", "README.md", "LICENSE")) {
        $helperPath = Join-Path $PSScriptRoot $helper
        if (Test-Path $helperPath) {
            Copy-Item -Force $helperPath (Join-Path $stageDir $helper)
        }
    }
    $zipPath = Join-Path $releaseDir "importarestae-v$Version.zip"
    if (Test-Path $zipPath) {
        Remove-Item -Force $zipPath
    }
    Compress-Archive -Path (Join-Path $stageDir "*") -DestinationPath $zipPath -Force
    Remove-Item -Recurse -Force $stageDir
    Write-Host "Release archive created: $zipPath"
}
