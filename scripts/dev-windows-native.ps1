param(
    [switch] $Run
)

$ErrorActionPreference = 'Stop'
$env:WINAPP_CLI_TELEMETRY_OPTOUT = '1'
$repoRoot = Split-Path -Parent $PSScriptRoot
$ui = Join-Path $repoRoot 'app/windowsNative/ui'
$work = [IO.Directory]::CreateDirectory((Join-Path $repoRoot 'build/windows-native')).FullName
$sdk = Join-Path $work '.winapp'
$cmake = (Get-Command cmake -ErrorAction SilentlyContinue).Source
if (!$cmake) {
    $vswhere = Join-Path ${env:ProgramFiles(x86)} 'Microsoft Visual Studio/Installer/vswhere.exe'
    $install = & $vswhere -latest -products '*' -requires Microsoft.VisualStudio.Component.VC.CMake.Project -property installationPath
    if (!$install) { throw 'Instala el componente de CMake de Visual Studio para compilar la interfaz nativa.' }
    $cmake = Join-Path $install 'Common7/IDE/CommonExtensions/Microsoft/CMake/CMake/bin/cmake.exe'
}

$manifest = Join-Path $ui 'winapp.yaml'
$restoreManifest = Join-Path $work 'winapp.yaml'
$sdkCurrent = (Test-Path -LiteralPath $restoreManifest) -and
    ((Get-FileHash -LiteralPath $restoreManifest).Hash -eq (Get-FileHash -LiteralPath $manifest).Hash)
if (!$sdkCurrent -or !(Test-Path -LiteralPath (Join-Path $sdk 'include/winrt/Microsoft.UI.Xaml.h'))) {
    $winapp = (Get-Command winapp -ErrorAction SilentlyContinue).Source
    if (!$winapp) {
        $archive = Join-Path $work 'winappcli-x64.zip'
        if (!(Test-Path -LiteralPath $archive)) {
            Invoke-WebRequest -Uri 'https://github.com/microsoft/WinAppCli/releases/download/v0.8.0/winappcli-x64.zip' -OutFile $archive
        }
        if ((Get-FileHash -LiteralPath $archive).Hash -ne '67a8e1d39421a5ef5309c7017327c6a70ea6215a0e56e47ec22a7e9ec3b914e6') {
            throw 'El archivo de Windows App CLI no coincide con su SHA-256.'
        }
        $tool = Join-Path $work 'tools'
        if (!(Test-Path -LiteralPath $tool)) { Expand-Archive -LiteralPath $archive -DestinationPath $tool }
        $winapp = (Get-ChildItem -LiteralPath $tool -Recurse -File -Filter winapp.exe | Select-Object -First 1).FullName
        if (!$winapp) { throw 'No se encontró winapp.exe dentro del archivo oficial.' }
    }
    Copy-Item -LiteralPath $manifest -Destination $restoreManifest
    Push-Location -LiteralPath $work
    try {
        & $winapp restore
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    } finally {
        Pop-Location
    }
}

Push-Location -LiteralPath $repoRoot
try {
    & .\gradlew.bat :app:windowsNative:linkReleaseSharedMingwX64 --no-daemon --max-workers=1 --console=plain
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
} finally {
    Pop-Location
}

$core = Join-Path $repoRoot 'app/windowsNative/build/bin/mingwX64/releaseShared/basadrito_core.dll'
$build = Join-Path $work 'ui'
& $cmake -S $ui -B $build -A x64 "-DWINDOWS_APP_SDK=$sdk" "-DBASADRITO_CORE=$core"
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
& $cmake --build $build --config Release --parallel 1
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
$exe = Get-Item -LiteralPath (Join-Path $build 'Release/Basadrito.exe')
if ($Run) {
    $profile = [IO.Directory]::CreateDirectory((Join-Path $work 'profile')).FullName
    $start = [Diagnostics.ProcessStartInfo]::new($exe.FullName)
    $start.WorkingDirectory = $exe.DirectoryName
    $start.UseShellExecute = $false
    $start.Environment['APPDATA'] = $profile
    $start.Environment['LOCALAPPDATA'] = $profile
    $start.Environment['BASADRITO_DESKTOP_BETA'] = '1'
    $null = [Diagnostics.Process]::Start($start)
} else {
    $exe.FullName
}
