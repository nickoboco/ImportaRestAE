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
$envBatPath = Join-Path $ProcessStudioDir "bin\set-process-studio-env.bat"
if (-not (Test-Path -LiteralPath $envBatPath)) {
    throw "Arquivo 'bin\set-process-studio-env.bat' nao encontrado em '$ProcessStudioDir'."
}
$envBatBackup = "$envBatPath.bak"
if (-not (Test-Path -LiteralPath $envBatBackup)) {
    Copy-Item $envBatPath $envBatBackup
}

$existingClasses = New-Object System.Collections.Generic.List[string]
$blockPattern = '(?ms)^(?:rem|::) BEGIN CUSTOM_PLUGIN_CLASSES[^\r\n]*\r?\nset "?(?:CUSTOM_PLUGIN_CLASSES)=([^"\r\n]+)"?\r?\n.*?^(?:rem|::) END CUSTOM_PLUGIN_CLASSES\r?\n?'

# Migra e limpa bloco antigo em process-studio.bat (que e sobrescrito pelo auto-updater do AE)
$batPath = Join-Path $ProcessStudioDir "bin\process-studio.bat"
if (Test-Path -LiteralPath $batPath) {
    $batContent = [System.IO.File]::ReadAllText($batPath)
    $mOld = [regex]::Match($batContent, $blockPattern)
    if ($mOld.Success) {
        foreach ($c in ($mOld.Groups[1].Value -split ',')) {
            $trimmed = $c.Trim()
            if ($trimmed -and -not $existingClasses.Contains($trimmed)) {
                $existingClasses.Add($trimmed)
            }
        }
        $batContent = [regex]::Replace($batContent, $blockPattern, '')
        $batContent = $batContent -replace ' -DKETTLE_PLUGIN_CLASSES=%CUSTOM_PLUGIN_CLASSES%', ''
        [System.IO.File]::WriteAllText($batPath, $batContent, [System.Text.UTF8Encoding]::new($false))
    }
}

$envContent = [System.IO.File]::ReadAllText($envBatPath)
$mEnv = [regex]::Match($envContent, $blockPattern)
if ($mEnv.Success) {
    foreach ($c in ($mEnv.Groups[1].Value -split ',')) {
        $trimmed = $c.Trim()
        if ($trimmed -and -not $existingClasses.Contains($trimmed)) {
            $existingClasses.Add($trimmed)
        }
    }
    $envContent = [regex]::Replace($envContent, $blockPattern, '')
}
foreach ($c in $pluginClasses) {
    if (-not $existingClasses.Contains($c)) {
        $existingClasses.Add($c)
    }
}

$joinedClasses = $existingClasses -join ','
$managedBlock = @(
    'rem BEGIN CUSTOM_PLUGIN_CLASSES (managed by plugin installer - preserved across AE updates)'
    ('set "CUSTOM_PLUGIN_CLASSES=' + $joinedClasses + '"')
    'if "%PROCESS_STUDIO_DI_JAVA_OPTIONS%"=="" set "PROCESS_STUDIO_DI_JAVA_OPTIONS=-Xms1024m -Xmx2048m %PROXY_DETAILS%"'
    'if "%PROCESS_STUDIO_DI_JAVA_OPTIONS:KETTLE_PLUGIN_CLASSES=%"=="%PROCESS_STUDIO_DI_JAVA_OPTIONS%" set "PROCESS_STUDIO_DI_JAVA_OPTIONS=%PROCESS_STUDIO_DI_JAVA_OPTIONS% -DKETTLE_PLUGIN_CLASSES=%CUSTOM_PLUGIN_CLASSES%"'
    'rem END CUSTOM_PLUGIN_CLASSES'
) -join "`r`n"

$envContent = $envContent.TrimEnd("`r", "`n") + "`r`n`r`n" + $managedBlock + "`r`n"
[System.IO.File]::WriteAllText($envBatPath, $envContent, [System.Text.UTF8Encoding]::new($false))
Write-Host "KETTLE_PLUGIN_CLASSES atualizado em: $envBatPath" -ForegroundColor Green
Write-Host "Feche e abra novamente o AutomationEdge Process Studio para ativar o plugin." -ForegroundColor Yellow
