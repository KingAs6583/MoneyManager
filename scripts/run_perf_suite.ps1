param(
    [ValidateSet("demo", "stress10k", "both")]
    [string]$Dataset = "both",
    [switch]$CaptureSimpleperf,
    [string]$Package = "com.fidluc.moneymanager.uitest",
    [string]$TestPackage = "com.fidluc.moneymanager.uitest.test",
    [string]$DeviceId = "TKCUGIINXS7DNNYT",
    [int]$StartupIterations = 5
)

$ErrorActionPreference = "Continue"
$Adb = "C:\Users\kinga\AppData\Local\Android\Sdk\platform-tools\adb.exe"
$Timestamp = Get-Date -Format "yyyyMMdd_HHmmss"
$OutDir = Join-Path "d:\Projects\MoneyManager\perf-results" $Timestamp
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

function Invoke-Adb {
    param([string[]]$AdbArgs)
    & $Adb -s $DeviceId @AdbArgs
}

function Get-Percentile {
    param([double[]]$Values, [double]$Pct)
    if (-not $Values -or $Values.Count -eq 0) { return 0 }
    $sorted = $Values | Sort-Object
    $idx = [Math]::Ceiling(($Pct / 100.0) * $sorted.Count) - 1
    if ($idx -lt 0) { $idx = 0 }
    if ($idx -ge $sorted.Count) { $idx = $sorted.Count - 1 }
    return [Math]::Round($sorted[$idx], 1)
}

function Parse-GfxInfo {
    param([string]$Text)
    $result = [ordered]@{
        totalFrames = 0
        jankyFrames = 0
        jankyPct    = 0.0
        p50Ms       = 0
        p90Ms       = 0
        p95Ms       = 0
        p99Ms       = 0
        slowUi      = 0
        slowDraw    = 0
    }
    if ($Text -match "Total frames rendered:\s*(\d+)") { $result.totalFrames = [int]$Matches[1] }
    if ($Text -match "Janky frames:\s*(\d+)\s*\(([\d.]+)%\)") {
        $result.jankyFrames = [int]$Matches[1]
        $result.jankyPct = [double]$Matches[2]
    }
    if ($Text -match "50th percentile:\s*(\d+)ms") { $result.p50Ms = [int]$Matches[1] }
    if ($Text -match "90th percentile:\s*(\d+)ms") { $result.p90Ms = [int]$Matches[1] }
    if ($Text -match "95th percentile:\s*(\d+)ms") { $result.p95Ms = [int]$Matches[1] }
    if ($Text -match "99th percentile:\s*(\d+)ms") { $result.p99Ms = [int]$Matches[1] }
    if ($Text -match "Slow UI thread:\s*(\d+)") { $result.slowUi = [int]$Matches[1] }
    if ($Text -match "Slow issue draw commands:\s*(\d+)") { $result.slowDraw = [int]$Matches[1] }
    return $result
}

function Parse-MemInfo {
    param([string]$Text)
    $result = [ordered]@{
        totalPssMb = 0.0
        javaHeapMb = 0.0
        nativeMb   = 0.0
        graphicsMb = 0.0
    }
    if ($Text -match "TOTAL PSS:\s*(\d+)") { $result.totalPssMb = [Math]::Round([double]$Matches[1] / 1024.0, 2) }
    if ($Text -match "Java Heap:\s*(\d+)") { $result.javaHeapMb = [Math]::Round([double]$Matches[1] / 1024.0, 2) }
    if ($Text -match "Native Heap:\s*(\d+)") { $result.nativeMb = [Math]::Round([double]$Matches[1] / 1024.0, 2) }
    if ($Text -match "Graphics:\s*(\d+)") { $result.graphicsMb = [Math]::Round([double]$Matches[1] / 1024.0, 2) }
    return $result
}

Write-Host "[*] Output directory: $OutDir"
$packagesBefore = Invoke-Adb @("shell", "pm", "list", "packages", "com.fidluc.moneymanager")
$packagesBefore | Out-File -FilePath (Join-Path $OutDir "packages_before.txt") -Encoding utf8
Write-Host "[*] Installed Money Manager packages:"
$packagesBefore | ForEach-Object { Write-Host "    $_" }

$datasetsToRun = if ($Dataset -eq "both") { @("demo", "stress10k") } else { @($Dataset) }
$flows = @(
    "flow_ledgerScrollAndSearch",
    "flow_statsTabsAndTimeframes",
    "flow_accountsEnvelopesWealth",
    "flow_settingsAndPortability"
)

$summary = [ordered]@{
    device    = $DeviceId
    package   = $Package
    timestamp = $Timestamp
    datasets  = @{}
}

$mdLines = @(
    "# On-Device ADB Performance Results ($Timestamp)",
    "",
    "- **Device:** ``$DeviceId``",
    "- **Package:** ``$Package`` (isolated from ``com.fidluc.moneymanager``)",
    ""
)

foreach ($ds in $datasetsToRun) {
    Write-Host "`n==================== DATASET: $ds ===================="
    $seedMethod = if ($ds -eq "demo") { "seedDemoOnly" } else { "seedStress10kOnly" }
    $seedOut = Invoke-Adb @(
        "shell", "am", "instrument", "-w",
        "-e", "class", "com.fidluc.moneymanager.uitest.PerfFlowRunnerUiTest#$seedMethod",
        "$TestPackage/androidx.test.runner.AndroidJUnitRunner"
    )
    $seedOut | Out-File -FilePath (Join-Path $OutDir "${ds}_seed.log") -Encoding utf8
    Write-Host "[*] Seeded $ds"

    # Cold Startup Loop
    $coldTimes = @()
    for ($i = 1; $i -le $StartupIterations; $i++) {
        Invoke-Adb @("shell", "am", "force-stop", $Package) | Out-Null
        Start-Sleep -Milliseconds 600
        $out = (Invoke-Adb @("shell", "am", "start", "-W", "-n", "$Package/com.fidluc.moneymanager.MainActivity")) -join "`n"
        if ($out -match "TotalTime:\s*(\d+)") {
            $coldTimes += [double]$Matches[1]
        }
        Start-Sleep -Milliseconds 500
    }

    # Warm Startup Loop
    $warmTimes = @()
    for ($i = 1; $i -le $StartupIterations; $i++) {
        Invoke-Adb @("shell", "input", "keyevent", "3") | Out-Null
        Start-Sleep -Milliseconds 600
        $out = (Invoke-Adb @("shell", "am", "start", "-W", "-n", "$Package/com.fidluc.moneymanager.MainActivity")) -join "`n"
        if ($out -match "TotalTime:\s*(\d+)") {
            $warmTimes += [double]$Matches[1]
        }
        Start-Sleep -Milliseconds 400
    }

    $coldMedian = Get-Percentile -Values $coldTimes -Pct 50
    $coldP90 = Get-Percentile -Values $coldTimes -Pct 90
    $warmMedian = Get-Percentile -Values $warmTimes -Pct 50
    $warmP90 = Get-Percentile -Values $warmTimes -Pct 90
    Write-Host "[*] Startup ($ds): Cold med=${coldMedian}ms (p90=${coldP90}ms) | Warm med=${warmMedian}ms (p90=${warmP90}ms)"

    $mdLines += "## Dataset: ``$ds``"
    $mdLines += ""
    $mdLines += "### Startup (``am start -W``, $StartupIterations iterations)"
    $mdLines += "| Mode | Samples (ms) | Median (ms) | p90 (ms) | Status |"
    $mdLines += "| :--- | :--- | ---: | ---: | :--- |"
    $coldStatus = if ($coldMedian -le 1500) { "OK" } elseif ($coldMedian -le 2200) { "WARN" } else { "HOTSPOT" }
    $warmStatus = if ($warmMedian -le 800) { "OK" } else { "WARN" }
    $mdLines += "| Cold | $($coldTimes -join ', ') | $coldMedian | $coldP90 | **$coldStatus** |"
    $mdLines += "| Warm | $($warmTimes -join ', ') | $warmMedian | $warmP90 | **$warmStatus** |"
    $mdLines += ""
    $mdLines += "### Flow Frame Timing & Memory"
    $mdLines += "| Flow | Frames | Janky % | p50 (ms) | p90 (ms) | p95 (ms) | p99 (ms) | Slow UI | PSS Before (MB) | PSS After (MB) | Delta (MB) | Status |"
    $mdLines += "| :--- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: | :--- |"

    $flowResults = [ordered]@{}
    foreach ($flow in $flows) {
        Write-Host "[*] Running $ds :: $flow ..."
        Invoke-Adb @("shell", "am", "force-stop", $Package) | Out-Null
        Start-Sleep -Milliseconds 500
        Invoke-Adb @("shell", "am", "start", "-W", "-n", "$Package/com.fidluc.moneymanager.MainActivity") | Out-Null
        Start-Sleep -Milliseconds 1200

        $memBeforeRaw = (Invoke-Adb @("shell", "dumpsys", "meminfo", $Package)) -join "`n"
        $memBefore = Parse-MemInfo $memBeforeRaw
        Invoke-Adb @("shell", "dumpsys", "gfxinfo", $Package, "reset") | Out-Null

        $simpleperfJob = $null
        $remotePerf = "/data/local/tmp/perf_${ds}_${flow}.data"
        if ($CaptureSimpleperf -and ($flow -in @("flow_ledgerScrollAndSearch", "flow_statsTabsAndTimeframes"))) {
            $simpleperfJob = Start-Job -ScriptBlock {
                param($adbPath, $dev, $pkg, $outRemote)
                & $adbPath -s $dev shell "simpleperf record -g --app $pkg -f 1000 --duration 10 -o $outRemote" 2>&1
            } -ArgumentList $Adb, $DeviceId, $Package, $remotePerf
        }

        $instOut = (Invoke-Adb @(
            "shell", "am", "instrument", "-w",
            "-e", "class", "com.fidluc.moneymanager.uitest.PerfFlowRunnerUiTest#$flow",
            "$TestPackage/androidx.test.runner.AndroidJUnitRunner"
        )) -join "`n"
        $instOut | Out-File -FilePath (Join-Path $OutDir "${ds}_${flow}_instrument.log") -Encoding utf8

        $gfxLocal = Join-Path $OutDir "${ds}_${flow}_gfxinfo.txt"
        $memLocal = Join-Path $OutDir "${ds}_${flow}_meminfo.txt"
        $remotePerfDir = "/sdcard/Android/data/$Package/files/perf"
        Invoke-Adb @("pull", "$remotePerfDir/gfx_${flow}.txt", $gfxLocal) | Out-Null
        Invoke-Adb @("pull", "$remotePerfDir/mem_${flow}.txt", $memLocal) | Out-Null
        $gfxRaw = if (Test-Path $gfxLocal) { Get-Content $gfxLocal -Raw } else { "" }
        $gfx = Parse-GfxInfo $gfxRaw

        $memAfterRaw = if (Test-Path $memLocal) { Get-Content $memLocal -Raw } else { "" }
        $memAfter = Parse-MemInfo $memAfterRaw

        if ($simpleperfJob) {
            Wait-Job $simpleperfJob -Timeout 20 | Out-Null
            $spLog = Receive-Job $simpleperfJob
            Remove-Job $simpleperfJob -Force | Out-Null
            $spLog | Out-File -FilePath (Join-Path $OutDir "${ds}_${flow}_simpleperf_rec.log") -Encoding utf8
            $report = Invoke-Adb @("shell", "simpleperf", "report", "-i", $remotePerf, "--sort", "symbol", "-n", "--percent-limit", "0.5")
            if ($report) {
                $report | Select-Object -First 80 | Out-File -FilePath (Join-Path $OutDir "${ds}_${flow}_simpleperf_top.txt") -Encoding utf8
            }
            Invoke-Adb @("shell", "rm", "-f", $remotePerf) | Out-Null
        }

        $pssDelta = [Math]::Round($memAfter.totalPssMb - $memBefore.totalPssMb, 2)
        $status = if ($gfx.jankyPct -gt 15 -or $gfx.p95Ms -gt 33 -or $memAfter.totalPssMb -gt 260) {
            "HOTSPOT"
        } elseif ($gfx.jankyPct -gt 5 -or $gfx.p90Ms -gt 17 -or $memAfter.totalPssMb -gt 200) {
            "WARN"
        } else {
            "OK"
        }

        $flowResults[$flow] = [ordered]@{
            gfx       = $gfx
            memBefore = $memBefore
            memAfter  = $memAfter
            pssDelta  = $pssDelta
            status    = $status
        }

        $mdLines += "| ``$flow`` | $($gfx.totalFrames) | $($gfx.jankyPct)% | $($gfx.p50Ms) | $($gfx.p90Ms) | $($gfx.p95Ms) | $($gfx.p99Ms) | $($gfx.slowUi) | $($memBefore.totalPssMb) | $($memAfter.totalPssMb) | $pssDelta | **$status** |"
        Write-Host "    Frames=$($gfx.totalFrames) Jank=$($gfx.jankyPct)% p90=$($gfx.p90Ms)ms p95=$($gfx.p95Ms)ms PSS=$($memAfter.totalPssMb)MB (delta=$pssDelta) [$status]"
    }

    $mdLines += ""
    $summary.datasets[$ds] = [ordered]@{
        startup = [ordered]@{
            coldSamples = $coldTimes
            coldMedian  = $coldMedian
            coldP90     = $coldP90
            warmSamples = $warmTimes
            warmMedian  = $warmMedian
            warmP90     = $warmP90
        }
        flows = $flowResults
    }
}

$packagesAfter = Invoke-Adb @("shell", "pm", "list", "packages", "com.fidluc.moneymanager")
$packagesAfter | Out-File -FilePath (Join-Path $OutDir "packages_after.txt") -Encoding utf8

$summary | ConvertTo-Json -Depth 6 | Out-File -FilePath (Join-Path $OutDir "summary.json") -Encoding utf8
$mdLines | Out-File -FilePath (Join-Path $OutDir "summary.md") -Encoding utf8
Write-Host "`n[+] Perf suite complete! Summary saved to: $(Join-Path $OutDir 'summary.md')"
