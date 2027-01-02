param(
    [switch]$Force,
    [switch]$IncludeKotlinDaemons,
    [Alias("h")]
    [switch]$Help,
    [Parameter(ValueFromRemainingArguments = $true)]
    [string[]]$RemainingArgs
)

if ($Help -or ($RemainingArgs -contains "--help") -or ($RemainingArgs -contains "-help") -or ($RemainingArgs -contains "/?")) {
    Write-Host @"
Usage: .\scripts\stop_gradle_daemons.ps1 [OPTIONS]

Shows Gradle daemon status, gracefully stops daemons via gradlew.bat --stop,
and lists any remaining Gradle/Kotlin daemon processes.

Options:
  -Force                 Force-stop any remaining GradleDaemon java.exe processes.
  -IncludeKotlinDaemons  Also match/stop KotlinCompileDaemon processes.
  -Help, -h, --help      Show this help message and exit.

Examples:
  .\scripts\stop_gradle_daemons.ps1
  .\scripts\stop_gradle_daemons.ps1 -Force
  .\scripts\stop_gradle_daemons.ps1 -Force -IncludeKotlinDaemons
"@
    exit 0
}

$ErrorActionPreference = "Continue"

$repoRoot = Resolve-Path (Join-Path $PSScriptRoot "..")
$gradlew = Join-Path $repoRoot "gradlew.bat"

Write-Host "=== Current Gradle Daemon Status ===" -ForegroundColor Cyan
if (Test-Path $gradlew) {
    & $gradlew --status
} else {
    Write-Warning "gradlew.bat not found at $gradlew"
}

Write-Host "`n=== Stopping Gradle Daemons (graceful) ===" -ForegroundColor Cyan
if (Test-Path $gradlew) {
    & $gradlew --stop
}

$pattern = "org\.gradle\.launcher\.daemon\.bootstrap\.GradleDaemon"
if ($IncludeKotlinDaemons) {
    $pattern = "$pattern|org\.jetbrains\.kotlin\.daemon\.KotlinCompileDaemon"
}

try {
    $remaining = Get-CimInstance Win32_Process -Filter "Name = 'java.exe'" -ErrorAction Stop |
        Where-Object { $_.CommandLine -match $pattern }
} catch {
    Write-Error ("Failed to query running java.exe processes: {0}" -f $_.Exception.Message)
    exit 1
}

if (-not $remaining) {
    Write-Host "`nNo stale Gradle daemon processes remaining." -ForegroundColor Green
    exit 0
}

Write-Host "`n=== Remaining Daemon Processes ===" -ForegroundColor Yellow
$remaining | ForEach-Object {
    $kind = if ($_.CommandLine -match "KotlinCompileDaemon") { "KotlinDaemon" } else { "GradleDaemon" }
    Write-Host ("  PID {0} ({1})" -f $_.ProcessId, $kind)
}

if ($Force) {
    Write-Host "`nForce-stopping remaining daemon processes..." -ForegroundColor Yellow
    foreach ($proc in $remaining) {
        try {
            Stop-Process -Id $proc.ProcessId -Force -ErrorAction Stop
            Write-Host ("  Stopped PID {0}" -f $proc.ProcessId) -ForegroundColor Green
        } catch {
            Write-Warning ("  Failed to stop PID {0}: {1}" -f $proc.ProcessId, $_.Exception.Message)
        }
    }
} else {
    Write-Host "`nTip: re-run with -Force to terminate remaining processes (or -Force -IncludeKotlinDaemons)." -ForegroundColor Gray
}
