param(
    [string]$ProcessStudioDir
)

$ErrorActionPreference = "Stop"

$pluginName = "ImportaRestAE"
$jarFileName = "importarestae.jar"
$pluginClasses = @(
    "com.automationedge.ps.plugins.importarestae.ImportaRestAESpoonPlugin",
    "com.automationedge.ps.plugins.importarestae.ImportaRestAEStepMenuExtension"
)

$jarSource = Join-Path $PSScriptRoot "$pluginName\$jarFileName"
if (-not (Test-Path $jarSource)) {
    $jarSource = Join-Path $PSScriptRoot "build\$jarFileName"
}
if (-not (Test-Path $jarSource)) {
    throw "$jarFileName nao encontrado ao lado de install.ps1 (esperado $pluginName\$jarFileName ou build\$jarFileName)."
}

if (-not $ProcessStudioDir) {
    $candidates = @(
        @(
            $env:PROCESS_STUDIO_HOME,
            "C:\Program Files\AutomationEdge\process-studio",
            "C:\AutomationEdge\process-studio",
            "D:\AutomationEdge\process-studio",
            [System.IO.Path]::Combine($PSScriptRoot, "process-studio")
        ) | Where-Object {
            $_ -and
            [System.IO.Directory]::Exists([System.IO.Path]::Combine($_, "lib")) -and
            [System.IO.File]::Exists([System.IO.Path]::Combine($_, "bin\process-studio.bat"))
        }
    )

    if ($candidates.Count -gt 0) {
        $ProcessStudioDir = $candidates[0]
    } else {
        $ProcessStudioDir = Read-Host "Informe o caminho raiz do process-studio (ex: C:\AutomationEdge\process-studio)"
    }
}

$ProcessStudioDir = $ProcessStudioDir.Trim().Trim('"').TrimEnd('\')
if (-not $ProcessStudioDir -or -not (Test-Path -LiteralPath $ProcessStudioDir)) {
    throw "Diretorio nao encontrado: '$ProcessStudioDir'."
}
if (Test-Path -LiteralPath $ProcessStudioDir -PathType Leaf) {
    $ProcessStudioDir = Split-Path -Parent $ProcessStudioDir
}
if (((Split-Path -Leaf $ProcessStudioDir) -ieq "bin") -and (Test-Path -LiteralPath (Join-Path (Split-Path -Parent $ProcessStudioDir) "lib"))) {
    $ProcessStudioDir = Split-Path -Parent $ProcessStudioDir
}
if ((Test-Path -LiteralPath (Join-Path $ProcessStudioDir "process-studio\lib")) -and -not (Test-Path -LiteralPath (Join-Path $ProcessStudioDir "lib"))) {
    $ProcessStudioDir = Join-Path $ProcessStudioDir "process-studio"
}
if (-not (Test-Path -LiteralPath (Join-Path $ProcessStudioDir "lib")) -or -not (Test-Path -LiteralPath (Join-Path $ProcessStudioDir "bin\process-studio.bat"))) {
    throw "Diretorio invalido do Process Studio: '$ProcessStudioDir' (esperado conter 'lib' e 'bin\process-studio.bat')."
}

$lockFile = Join-Path $ProcessStudioDir "conf\.tmp"
if (Test-Path $lockFile) {
    try {
        $fs = [System.IO.File]::Open($lockFile, 'Open', 'ReadWrite', 'None')
        $fs.Close()
    } catch {
        throw "O AutomationEdge Process Studio parece estar aberto. Feche o programa completamente antes de instalar."
    }
}

# Remove instalacoes antigas em psplugins\ (evita remocao pelo Sync Plugins) e subpastas antigas em lib_ext\
foreach ($oldDir in @(
    (Join-Path $ProcessStudioDir "psplugins\AE-RestImporter"),
    (Join-Path $ProcessStudioDir "psplugins\$pluginName"),
    (Join-Path $ProcessStudioDir "lib_ext\$pluginName")
)) {
    if (Test-Path $oldDir) {
        Remove-Item -Recurse -Force $oldDir
        Write-Host "Removida pasta antiga/legada: $oldDir" -ForegroundColor Yellow
    }
}

$libExtDir = Join-Path $ProcessStudioDir "lib_ext"
New-Item -ItemType Directory -Force -Path $libExtDir | Out-Null
$targetJar = Join-Path $libExtDir $jarFileName
Copy-Item -Force $jarSource $targetJar
Write-Host "JAR instalado em: $targetJar" -ForegroundColor Green

# Registra as classes em bin\process-studio.bat via KETTLE_PLUGIN_CLASSES preservando outros plugins instalados
$batPath = Join-Path $ProcessStudioDir "bin\process-studio.bat"
$batBackup = "$batPath.bak"
if (-not (Test-Path $batBackup)) {
    Copy-Item $batPath $batBackup
}

$batContent = [System.IO.File]::ReadAllText($batPath)
$existingClasses = New-Object System.Collections.Generic.List[string]
$blockPattern = '(?ms)^:: BEGIN CUSTOM_PLUGIN_CLASSES[^\r\n]*\r?\nset "?(?:CUSTOM_PLUGIN_CLASSES)=([^"\r\n]+)"?\r?\n:: END CUSTOM_PLUGIN_CLASSES\r?\n?'
$m = [regex]::Match($batContent, $blockPattern)
if ($m.Success) {
    foreach ($c in ($m.Groups[1].Value -split ',')) {
        $trimmed = $c.Trim()
        if ($trimmed -and -not $existingClasses.Contains($trimmed)) {
            $existingClasses.Add($trimmed)
        }
    }
    $batContent = [regex]::Replace($batContent, $blockPattern, '')
}
foreach ($c in $pluginClasses) {
    if (-not $existingClasses.Contains($c)) {
        $existingClasses.Add($c)
    }
}

$joinedClasses = $existingClasses -join ','
$managedBlock = @(
    ":: BEGIN CUSTOM_PLUGIN_CLASSES (managed by plugin installer)",
    "set `"CUSTOM_PLUGIN_CLASSES=$joinedClasses`"",
    ":: END CUSTOM_PLUGIN_CLASSES"
) -join "`r`n"

if ($batContent -notmatch '-DKETTLE_PLUGIN_CLASSES=%CUSTOM_PLUGIN_CLASSES%') {
    if ($batContent -match '(?m)^set OPT=%PROCESS_STUDIO_DI_JAVA_OPTIONS%\s+') {
        $batContent = [regex]::Replace(
            $batContent,
            '(?m)^(set OPT=%PROCESS_STUDIO_DI_JAVA_OPTIONS%\s+)',
            ($managedBlock + "`r`n`$1-DKETTLE_PLUGIN_CLASSES=%CUSTOM_PLUGIN_CLASSES% "),
            1
        )
    } else {
        throw "Nao foi possivel localizar 'set OPT=%PROCESS_STUDIO_DI_JAVA_OPTIONS%' em '$batPath'. Adicione manualmente '-DKETTLE_PLUGIN_CLASSES=$joinedClasses'."
    }
} else {
    $batContent = [regex]::Replace(
        $batContent,
        '(?m)^(set OPT=.*-DKETTLE_PLUGIN_CLASSES=%CUSTOM_PLUGIN_CLASSES%)',
        ($managedBlock + "`r`n`$1"),
        1
    )
}

[System.IO.File]::WriteAllText($batPath, $batContent, [System.Text.UTF8Encoding]::new($false))
Write-Host "KETTLE_PLUGIN_CLASSES atualizado em: $batPath" -ForegroundColor Green
Write-Host "Feche e abra novamente o AutomationEdge Process Studio para ativar o plugin." -ForegroundColor Yellow
