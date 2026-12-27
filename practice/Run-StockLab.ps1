$ErrorActionPreference = 'Stop'
$java = Join-Path $HOME 'LabDev/runtime/jdk17/bin/java.exe'
if (!(Test-Path -LiteralPath $java)) { $java = (Get-Command java -CommandType Application).Source }
$h2 = Join-Path $HOME '.m2/repository/com/h2database/h2/2.3.232/h2-2.3.232.jar'
if (!(Test-Path -LiteralPath $h2)) { throw 'H2 missing. Run mvn dependency:get -Dartifact=com.h2database:h2:2.3.232' }
Push-Location -LiteralPath (Split-Path -Parent $PSScriptRoot)
try {
    & $java -cp $h2 practice/StockLab.java
    if ($LASTEXITCODE -ne 0) { throw "StockLab exited with $LASTEXITCODE" }
} finally {
    Pop-Location
}
