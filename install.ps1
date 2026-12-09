param(
    [string]$ProcessStudioDir
)

$ErrorActionPreference = "Stop"

$jarSource = Join-Path $PSScriptRoot "ImportaRestAE\importarestae.jar"
if (-not (Test-Path $jarSource)) {
    $jarSource = Join-Path $PSScriptRoot "build\importarestae.jar"
}
if (-not (Test-Path $jarSource)) {
    throw "importarestae.jar not found next to install.ps1 (expected ImportaRestAE\importarestae.jar)."
}

if (-not $ProcessStudioDir) {
    $candidates = @(
        $env:PROCESS_STUDIO_HOME,
        "C:\Program Files\AutomationEdge\process-studio",
        "C:\AutomationEdge\process-studio",
        "D:\AutomationEdge\process-studio",
        (Join-Path $PSScriptRoot "process-studio")
    ) | Where-Object { $_ -and (Test-Path (Join-Path $_ "psplugins")) }

    if ($candidates.Count -gt 0) {
        $ProcessStudioDir = $candidates[0]
    } else {
        $ProcessStudioDir = Read-Host "Informe o caminho da pasta process-studio (ex: C:\AutomationEdge\process-studio)"
    }
}

$psPluginsDir = Join-Path $ProcessStudioDir "psplugins"
if (-not (Test-Path $psPluginsDir)) {
    throw "Pasta 'psplugins' nao encontrada em '$ProcessStudioDir'. Verifique o caminho do Process Studio."
}

$legacyDir = Join-Path $psPluginsDir "AE-RestImporter"
if (Test-Path $legacyDir) {
    Remove-Item -Recurse -Force $legacyDir
    Write-Host "Pasta legada AE-RestImporter removida para evitar conflito." -ForegroundColor Yellow
}

$targetDir = Join-Path $psPluginsDir "ImportaRestAE"
New-Item -ItemType Directory -Force -Path $targetDir | Out-Null
$targetJar = Join-Path $targetDir "importarestae.jar"
Copy-Item -Force $jarSource $targetJar

Write-Host "ImportaRestAE instalado com sucesso em: $targetJar" -ForegroundColor Green
Write-Host "Feche e abra novamente o AutomationEdge Process Studio para ativar o plugin." -ForegroundColor Yellow
