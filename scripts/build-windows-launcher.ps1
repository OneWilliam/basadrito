param(
    [Parameter(Mandatory)]
    [string] $OutputDirectory,

    [Parameter(Mandatory)]
    [string] $BuildDirectory
)

$ErrorActionPreference = 'Stop'
$repoRoot = Split-Path -Parent $PSScriptRoot
$launcher = Join-Path $repoRoot 'app/desktopApp/launcher'
$dependency = Get-Content -LiteralPath (Join-Path $launcher 'velopack.json') -Raw | ConvertFrom-Json
$work = [IO.Directory]::CreateDirectory($BuildDirectory).FullName
$output = [IO.Directory]::CreateDirectory($OutputDirectory).FullName
$asset = "velopack_libc_$($dependency.version).zip"
$archive = Join-Path $work $asset
if (!(Test-Path -LiteralPath $archive -PathType Leaf)) {
    Invoke-WebRequest -Uri "https://github.com/velopack/velopack/releases/download/$($dependency.version)/$asset" -OutFile $archive
}
if ((Get-FileHash -LiteralPath $archive -Algorithm SHA256).Hash -ne $dependency.sha256) {
    throw "El SDK de Velopack no coincide con el SHA-256 configurado: $archive"
}
$sdk = Join-Path $work 'velopack-sdk'
if (!(Test-Path -LiteralPath (Join-Path $sdk 'include/Velopack.hpp'))) {
    Expand-Archive -LiteralPath $archive -DestinationPath $sdk -Force
}
$cmake = (Get-Command cmake -ErrorAction SilentlyContinue).Source
if (!$cmake) {
    $vswhere = Join-Path ${env:ProgramFiles(x86)} 'Microsoft Visual Studio/Installer/vswhere.exe'
    $install = & $vswhere -latest -products '*' -requires Microsoft.VisualStudio.Component.VC.CMake.Project -property installationPath
    if (!$install) { throw 'CMake no está instalado. Usa el componente de CMake de Visual Studio.' }
    $cmake = Join-Path $install 'Common7/IDE/CommonExtensions/Microsoft/CMake/CMake/bin/cmake.exe'
}

$build = Join-Path $work 'launcher-build'
& $cmake -S $launcher -B $build -A x64 "-DVELOPACK_SDK=$sdk"
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
& $cmake --build $build --config Release --parallel 1
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
Copy-Item -LiteralPath (Join-Path $build 'Release/BasadritoLauncher.exe') -Destination $output
