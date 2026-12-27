param([switch]$CheckOnly)
$ErrorActionPreference = 'Stop'
$java = Join-Path $HOME 'LabDev/runtime/jdk17/bin/java.exe'
if (!(Test-Path -LiteralPath $java)) { $java = (Get-Command java -CommandType Application).Source }
$jdbc = Join-Path $HOME '.m2/repository/com/mysql/mysql-connector-j/8.3.0/mysql-connector-j-8.3.0.jar'
if (!(Test-Path -LiteralPath $jdbc)) { throw 'Missing MySQL Connector/J 8.3.0.' }
$profile = [xml](Get-Content -LiteralPath "$PSScriptRoot/../.run/LabDev-Engine.run.xml" -Raw -Encoding UTF8)
$vars = $profile.component.configuration.envs.env
$oldPassword = $env:COUPON_DB_PASSWORD
Push-Location -LiteralPath (Split-Path -Parent $PSScriptRoot)
try {
    $env:COUPON_DB_PASSWORD = ($vars | Where-Object name -eq COUPON_DB_PASSWORD).value
    if (!$env:COUPON_DB_PASSWORD) { throw 'Missing LabDev DB settings' }
    $mode = if ($CheckOnly) { '--check' } else { '--exercise' }
    & $java -cp $jdbc practice/StockLab.java $mode
    if ($LASTEXITCODE -ne 0) { throw "StockLab exited with $LASTEXITCODE" }
} finally {
    $env:COUPON_DB_PASSWORD = $oldPassword
    Pop-Location
}
