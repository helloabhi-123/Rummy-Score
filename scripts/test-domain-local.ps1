param([Parameter(Mandatory = $true)][string]$KotlinHome)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
Push-Location $projectRoot
try {
    $testClasspath = "$KotlinHome\lib\kotlinx-coroutines-core-jvm.jar;.tools\test-libs\junit.jar;.tools\test-libs\hamcrest.jar"
    if (!(Test-Path -LiteralPath '.tools\test-libs\junit.jar') -or !(Test-Path -LiteralPath '.tools\test-libs\hamcrest.jar')) {
        throw 'Local JUnit 4.13.2 / Hamcrest 1.3 jars are required in .tools/test-libs. Prefer ./gradlew.bat :domain:test for normal development.'
    }
    & "$KotlinHome\bin\kotlinc.bat" -version
    & "$KotlinHome\bin\kotlinc.bat" 'domain\src\main\kotlin\com\rummyscore\domain\Game.kt' 'domain\src\test\kotlin\com\rummyscore\domain\ScoringEngineTest.kt' -jvm-target 17 -classpath $testClasspath -d '.tools\domain-tests.jar'
    if ($LASTEXITCODE -ne 0) { throw 'Domain compilation failed.' }
    & "$env:JAVA_HOME\bin\java.exe" -cp ".tools\domain-tests.jar;$KotlinHome\lib\kotlin-stdlib.jar;$testClasspath" org.junit.runner.JUnitCore com.rummyscore.domain.ScoringEngineTest
    if ($LASTEXITCODE -ne 0) { throw 'Domain tests failed.' }
} finally { Pop-Location }
