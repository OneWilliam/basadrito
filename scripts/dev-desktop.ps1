param(
    [ValidateSet('run', 'test')]
    [string] $Task = 'run',

    [Parameter(ValueFromRemainingArguments)]
    [string[]] $GradleArguments
)

$ErrorActionPreference = 'Stop'
$repoRoot = Split-Path -Parent $PSScriptRoot
Push-Location -LiteralPath $repoRoot
try {
    $buildArguments = @('--no-daemon', '--max-workers=1', '-Pkotlin.compiler.execution.strategy=in-process')
    if ($Task -eq 'test') {
        & .\gradlew.bat :app:desktopApp:test @buildArguments @GradleArguments
        exit $LASTEXITCODE
    }

    & .\gradlew.bat :app:desktopApp:createDistributable --no-configuration-cache @buildArguments @GradleArguments
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

    $app = Get-Item -LiteralPath 'app/desktopApp/build/compose/binaries/main/app/Basadrito/Basadrito.exe'
    Start-Process -FilePath $app.FullName -WorkingDirectory $app.DirectoryName
} finally {
    Pop-Location
}
