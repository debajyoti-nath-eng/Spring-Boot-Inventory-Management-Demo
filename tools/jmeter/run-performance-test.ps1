param(
    [string]$JMeterExecutable = "jmeter",
    [string]$HostName = "localhost",
    [int]$Port = 8080,
    [int]$Threads = 10,
    [int]$RampUpSeconds = 10,
    [int]$Loops = 10
)

$ErrorActionPreference = "Stop"
$repositoryRoot = (Resolve-Path (Join-Path $PSScriptRoot "..\..")).Path
$testPlan = Join-Path $repositoryRoot "src\test\jmeter\inventory-api-load-test.jmx"
$runId = Get-Date -Format "yyyyMMdd-HHmmss"
$outputDirectory = Join-Path $repositoryRoot "target\jmeter"
$resultsFile = Join-Path $outputDirectory "results-$runId.jtl"
$reportDirectory = Join-Path $outputDirectory "report-$runId"

if ($Threads -lt 1 -or $RampUpSeconds -lt 0 -or $Loops -lt 1) {
    throw "Threads and Loops must be positive, and RampUpSeconds cannot be negative."
}
if (-not (Get-Command $JMeterExecutable -ErrorAction SilentlyContinue)) {
    throw "Apache JMeter was not found. Install JMeter 5.6+ or pass -JMeterExecutable with its path."
}

New-Item -ItemType Directory -Path $outputDirectory -Force | Out-Null
& $JMeterExecutable -n -t $testPlan `
    "-Jhost=$HostName" "-Jport=$Port" "-Jthreads=$Threads" `
    "-JrampUp=$RampUpSeconds" "-Jloops=$Loops" `
    -l $resultsFile -e -o $reportDirectory
if ($LASTEXITCODE -ne 0) {
    throw "JMeter failed with exit code $LASTEXITCODE."
}

Write-Output "JTL results: $resultsFile"
Write-Output "HTML dashboard: $(Join-Path $reportDirectory 'index.html')"
