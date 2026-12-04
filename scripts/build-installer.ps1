# Construye el instalador de escritorio de Basadrito (.exe o .msi).
#
# Uso:
#   pwsh scripts/build-installer.ps1            # instalador .exe
#   pwsh scripts/build-installer.ps1 -Msi       # instalador .msi
#
# jpackage (incluido en el JBR 25 que usa el proyecto) necesita WiX 3.x en el PATH.
# Si no está instalado, este script descarga los binarios portátiles en .tools\wix311
# (sin permisos de administrador).

param(
    [switch]$Msi
)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $PSScriptRoot
$task = if ($Msi) { ":app:desktopApp:packageMsi" } else { ":app:desktopApp:packageExe" }

# Gradle necesita un JDK para el daemon; el empaquetado usa la toolchain JBR 25.
if (-not $env:JAVA_HOME) {
    $fallback = "C:\Program Files\Android\Android Studio\jbr"
    if (Test-Path (Join-Path $fallback "bin\java.exe")) {
        $env:JAVA_HOME = $fallback
    } else {
        throw "Define JAVA_HOME (JDK 17+) para ejecutar Gradle."
    }
}
$env:Path = "$env:JAVA_HOME\bin;$env:Path"

# WiX 3 portátil: jpackage lo busca en PATH (candle.exe/light.exe).
$wix = Join-Path $root ".tools\wix311"
if (-not (Test-Path (Join-Path $wix "candle.exe"))) {
    Write-Host "WiX 3 no encontrado; descargando binarios portátiles…"
    New-Item -ItemType Directory -Force -Path $wix | Out-Null
    $zip = Join-Path $env:TEMP "wix311-binaries.zip"
    Invoke-WebRequest "https://github.com/wixtoolset/wix3/releases/download/wix3112rtm/wix311-binaries.zip" `
        -OutFile $zip -TimeoutSec 300
    Expand-Archive $zip $wix -Force
    Remove-Item $zip
}
$env:Path = "$wix;$env:Path"

Write-Host "Compilando instalador ($task)…"
Push-Location $root
try {
    & .\gradlew.bat $task --console=plain
    if ($LASTEXITCODE -ne 0) { throw "Gradle terminó con código $LASTEXITCODE" }
} finally {
    Pop-Location
}

$salida = Join-Path $root "app\desktopApp\build\compose\binaries\main"
# El instalador queda en exe\ o msi\; se excluye el app-image (app\ y runtime\).
$instalador = Get-ChildItem $salida -Recurse -Include *.exe, *.msi -ErrorAction SilentlyContinue |
    Where-Object { $_.Directory.Name -notin @("app", "runtime", "Basadrito") -and $_.Name -notmatch "^(java|jpackage)" } |
    Sort-Object LastWriteTime -Descending |
    Select-Object -First 1

if ($instalador) {
    Write-Host ""
    Write-Host "Instalador listo: $($instalador.FullName)"
    Write-Host "Tamaño: $([math]::Round($instalador.Length / 1MB, 1)) MB"
} else {
    Write-Host "No se encontró el instalador en $salida"
}
