<#
.SYNOPSIS
    Runs a feature/package-by-package code review of MoneyManager using Semgrep (optional)
    and Gemini CLI, appending all findings into a single Markdown report (GEMINI_CODE_REVIEW.md).

.DESCRIPTION
    Excludes icons, charts, tests, images, and markdown docs so free-tier LLM context and
    rate limits stay focused on application logic, security, and Compose UI.

.EXAMPLE
    .\scripts\run_gemini_package_review.ps1
    .\scripts\run_gemini_package_review.ps1 -UseCodeReviewExtension
    .\scripts\run_gemini_package_review.ps1 -PackageFilter "Security" -Model "gemini-3.8-flash"
    .\scripts\run_gemini_package_review.ps1 -RunSemgrep -UseCodeReviewExtension
    .\scripts\run_gemini_package_review.ps1 -DryRun
#>
[CmdletBinding()]
param(
    [string]$OutputFile = "GEMINI_CODE_REVIEW.md",
    [string]$PackageFilter = "",
    [string]$Model = "gemini-3.5-flash-lite",
    [int]$DelaySeconds = 15,
    [int]$MaxCharsPerBatch = 140000,
    [switch]$RunSemgrep,
    [switch]$UseCodeReviewExtension,
    [switch]$AppendExisting,
    [switch]$DryRun
)

$ErrorActionPreference = "Stop"
$RepoRoot = Resolve-Path (Join-Path $PSScriptRoot "..")
$OutputPath = if ([System.IO.Path]::IsPathRooted($OutputFile)) {
    $OutputFile
} else {
    Join-Path $RepoRoot $OutputFile
}

$Packages = @(
    @{
        Name  = "1. Security, Cloud Sync & Portability"
        Paths = @(
            "app/src/main/AndroidManifest.xml",
            "app/src/main/res/xml/data_extraction_rules.xml",
            "app/src/main/res/xml/file_paths.xml",
            "app/src/main/java/com/fidluc/moneymanager/core/security",
            "app/src/main/java/com/fidluc/moneymanager/core/cloud",
            "app/src/main/java/com/fidluc/moneymanager/core/data/portability",
            "app/src/main/java/com/fidluc/moneymanager/core/datastore"
        )
        Focus = "AES-256-GCM encryption, biometric lock lifecycle, FLAG_SECURE, SAF/FileProvider URIs, Google Drive auth/backup, SQLite merge/restore integrity, CSV formula injection."
    },
    @{
        Name  = "2. Database Schema, DAOs & Repositories"
        Paths = @(
            "app/src/main/java/com/fidluc/moneymanager/data/database",
            "app/src/main/java/com/fidluc/moneymanager/data/repository"
        )
        Focus = "Double-entry ledger balance invariants (Debits == Credits), Room @Transaction atomicity, N+1 queries, SQL injection, Flow distinctUntilChanged(), and migration safety."
    },
    @{
        Name  = "3. Ledger & Accounts Features"
        Paths = @(
            "app/src/main/java/com/fidluc/moneymanager/feature/ledger",
            "app/src/main/java/com/fidluc/moneymanager/feature/accounts",
            "app/src/main/java/com/fidluc/moneymanager/feature/calculator"
        )
        Focus = "Transaction creation/void/edit correctness, ViewModel Channel vs StateFlow event handling, Compose recomposition, and 720p layout safety."
    },
    @{
        Name  = "4. Envelopes, Debts & Loans"
        Paths = @(
            "app/src/main/java/com/fidluc/moneymanager/domain/envelope",
            "app/src/main/java/com/fidluc/moneymanager/domain/debt",
            "app/src/main/java/com/fidluc/moneymanager/feature/envelopes",
            "app/src/main/java/com/fidluc/moneymanager/feature/debts"
        )
        Focus = "Liquid cash reconciliation, envelope cap/spillover rules, EMI/amortization math, P2P inflow/outflow signs, and atomic repayments."
    },
    @{
        Name  = "5. Investments & Taxation"
        Paths = @(
            "app/src/main/java/com/fidluc/moneymanager/domain/investment",
            "app/src/main/java/com/fidluc/moneymanager/feature/investments",
            "app/src/main/java/com/fidluc/moneymanager/feature/tax"
        )
        Focus = "Dual-intent isolation (LONG_TERM vs TRADING), corporate actions, capital gains STCG/LTCG tax math, and frictional sunk cost handling."
    },
    @{
        Name  = "6. Statements, Portability UI & Reports"
        Paths = @(
            "app/src/main/java/com/fidluc/moneymanager/feature/statements",
            "app/src/main/java/com/fidluc/moneymanager/feature/portability",
            "app/src/main/java/com/fidluc/moneymanager/feature/reports",
            "app/src/main/java/com/fidluc/moneymanager/feature/templates"
        )
        Focus = "Streaming statement parsing, duplicate detection, sandbox staging/commit atomicity, Excel/CSV export accuracy, and memory limits on 2-3 GB RAM devices."
    },
    @{
        Name  = "7. Analytics, Settings, Achievements & QA Lab"
        Paths = @(
            "app/src/main/java/com/fidluc/moneymanager/feature/analytics",
            "app/src/main/java/com/fidluc/moneymanager/feature/settings",
            "app/src/main/java/com/fidluc/moneymanager/feature/achievements",
            "app/src/main/java/com/fidluc/moneymanager/feature/onboarding",
            "app/src/main/java/com/fidluc/moneymanager/feature/qalab"
        )
        Focus = "Chart/draw-pass Brush allocations, stats aggregation accuracy, settings persistence, and privacy mode masking."
    },
    @{
        Name  = "8. Navigation, App Root & Core Utils"
        Paths = @(
            "app/src/main/java/com/fidluc/moneymanager/MoneyManagerApplication.kt",
            "app/src/main/java/com/fidluc/moneymanager/MainActivity.kt",
            "app/src/main/java/com/fidluc/moneymanager/ui",
            "app/src/main/java/com/fidluc/moneymanager/core/utils",
            "app/src/main/java/com/fidluc/moneymanager/core/ui/privacy"
        )
        Focus = "Navigation backstack state/restore, DI lifecycle, FinancialMathUtils rounding, AppLogger release gating, and FinancialPrivacyFormatter."
    }
)

if (-not $AppendExisting -and -not $DryRun) {
    $Header = @"
# MoneyManager Feature-by-Package Code Review

Generated: $(Get-Date -Format "yyyy-MM-dd HH:mm:ss")
Excluded from AI pass: core/ui/icons, core/ui/charts, *.md, src/test, src/androidTest, images/assets.

---

"@
    Set-Content -Path $OutputPath -Value $Header -Encoding UTF8
}

if ($RunSemgrep) {
    Write-Host "[Semgrep] Running static security scan across app/src/main..." -ForegroundColor Cyan
    if ($DryRun) {
        Write-Host "  DRY-RUN: semgrep scan --config auto --exclude '*icons*' --exclude '*test*' app/src/main"
    } else {
        $SemgrepExe = Join-Path $RepoRoot ".venv\Scripts\semgrep.exe"
        $SemgrepCmd = if (Test-Path $SemgrepExe) {
            Get-Command $SemgrepExe -ErrorAction SilentlyContinue
        } else {
            Get-Command semgrep -ErrorAction SilentlyContinue
        }
        if (-not $SemgrepCmd) {
            Write-Warning "semgrep CLI not found in .venv or PATH. Install with: .\.venv\Scripts\python.exe -m pip install semgrep"
        } else {
            $SemgrepOut = & $SemgrepCmd.Source scan --config auto --exclude "*icons*" --exclude "*test*" (Join-Path $RepoRoot "app/src/main") 2>&1 | Out-String
            $SemgrepExitCode = $LASTEXITCODE
            if ($SemgrepExitCode -ne 0) {
                throw "Semgrep scan failed with exit code $SemgrepExitCode`: $SemgrepOut"
            }
            Add-Content -Path $OutputPath -Value "## 0. Semgrep Static Scan`r`n`r`n``````text`r`n$SemgrepOut`r`n```````r`n---`r`n" -Encoding UTF8
        }
    }
}

$SelectedPackages = @(if ([string]::IsNullOrWhiteSpace($PackageFilter)) {
    $Packages
} else {
    $Packages | Where-Object { $_.Name -like "*$PackageFilter*" }
})

if ($SelectedPackages.Count -eq 0) {
    throw "No packages matched filter '$PackageFilter'."
}

if (-not $DryRun) {
    $GeminiCmd = Get-Command gemini -ErrorAction SilentlyContinue
    if (-not $GeminiCmd) {
        throw "gemini CLI not found in PATH. Install with: npm install -g @google/gemini-cli"
    }
}

Push-Location $RepoRoot
try {
    for ($i = 0; $i -lt $SelectedPackages.Count; $i++) {
        $Pkg = $SelectedPackages[$i]
        $ExistingPaths = $Pkg.Paths | Where-Object { Test-Path (Join-Path $RepoRoot $_) }
        $PathList = $ExistingPaths -join ", "
        $Files = @($ExistingPaths | ForEach-Object {
            $Full = Join-Path $RepoRoot $_
            if (Test-Path $Full -PathType Leaf) {
                Get-Item $Full
            } else {
                Get-ChildItem -Path $Full -Recurse -File -Include *.kt, *.xml | Where-Object {
                    $_.FullName -notmatch '[\\/](icons|charts|test|androidTest|build)[\\/]'
                }
            }
        } | Sort-Object FullName -Unique)

        # Split files into ~35K-token batches so single-turn requests stay well under 250K TPM.
        $Batches = [System.Collections.Generic.List[object]]::new()
        $CurrentBatch = [System.Collections.Generic.List[System.IO.FileInfo]]::new()
        $CurrentChars = 0
        foreach ($F in $Files) {
            $Len = [int]$F.Length + 120
            if ($CurrentBatch.Count -gt 0 -and ($CurrentChars + $Len) -gt $MaxCharsPerBatch) {
                $Batches.Add($CurrentBatch.ToArray())
                $CurrentBatch = [System.Collections.Generic.List[System.IO.FileInfo]]::new()
                $CurrentChars = 0
            }
            $CurrentBatch.Add($F)
            $CurrentChars += $Len
        }
        if ($CurrentBatch.Count -gt 0) {
            $Batches.Add($CurrentBatch.ToArray())
        }

        $StartTime = Get-Date
        Write-Host "[$($i + 1)/$($SelectedPackages.Count)] Reviewing: $($Pkg.Name) ($($Files.Count) files in $($Batches.Count) batch(es), model=$Model, started $($StartTime.ToString('HH:mm:ss')))" -ForegroundColor Green
        if ($DryRun) {
            for ($b = 0; $b -lt $Batches.Count; $b++) {
                $BatchFiles = $Batches[$b]
                $BatchKB = [math]::Round((($BatchFiles | Measure-Object Length -Sum).Sum / 1KB), 1)
                Write-Host "  Batch $($b + 1)/$($Batches.Count): $($BatchFiles.Count) files (~${BatchKB} KB)" -ForegroundColor DarkGray
            }
            continue
        }

        $SectionHeader = @"
## $($Pkg.Name)

**Reviewed Paths:** ``$PathList``

"@
        Add-Content -Path $OutputPath -Value $SectionHeader -Encoding UTF8

        for ($b = 0; $b -lt $Batches.Count; $b++) {
            $BatchFiles = $Batches[$b]
            $BatchStart = Get-Date
            Write-Host "  [Batch $($b + 1)/$($Batches.Count)] Sending $($BatchFiles.Count) files..." -ForegroundColor Yellow

            $Sb = [System.Text.StringBuilder]::new()
            foreach ($F in $BatchFiles) {
                $RelPath = $F.FullName.Substring($RepoRoot.Path.Length).TrimStart('\', '/') -replace '\\', '/'
                [void]$Sb.AppendLine("=== FILE: $RelPath ===")
                [void]$Sb.AppendLine((Get-Content -Path $F.FullName -Raw -Encoding UTF8))
                [void]$Sb.AppendLine("")
            }
            $BatchInput = $Sb.ToString()

            $Prompt = @"
Review ONLY the Kotlin/XML files provided in stdin above.
Do NOT call any tools, do NOT search or read other files on disk.
Focus areas: $($Pkg.Focus)

False-positive guardrails:
- Do NOT flag Kotlin labeled returns (such as return@launch, return@Button, return@remember, return@update) or annotations (@Composable, @Entity, @Dao, etc.) as invalid file-path labels.
- Do NOT flag UTF-8 currency/UI separator glyphs (such as ₹, €, £, •, —, ≥, ×, ÷) as encoding errors.
- Treat investment_trades as an immutable historical order log when reviewing corporate actions (splits/bonuses).
- Treat QaLab and StressDataSeeder as debug-only test harnesses.

Report only concrete, verified findings with exact file paths, line numbers (or symbol names), severity (Critical/High/Medium/Low), root cause, and concise fix recommendation. If no issues are found, state 'No significant issues found.' Format the output cleanly in Markdown without emojis.
"@

            $GeminiArgs = @("-p", $Prompt, "--skip-trust")
            if (-not [string]::IsNullOrWhiteSpace($Model)) {
                $GeminiArgs += @("-m", $Model)
            }
            if ($UseCodeReviewExtension) {
                $GeminiArgs += @("-e", "code-review")
            }

            # PowerShell 5.1 turns native stderr (e.g. CLI startup warnings) into a terminating
            # NativeCommandError when ErrorActionPreference is "Stop", and defaults pipe encoding to ASCII.
            $PrevEap = $ErrorActionPreference
            $PrevTrust = $env:GEMINI_CLI_TRUST_WORKSPACE
            $PrevInputEnc = [Console]::InputEncoding
            $PrevOutputEnc = [Console]::OutputEncoding
            $PrevPipeEnc = $OutputEncoding
            $ErrorActionPreference = "Continue"
            $env:GEMINI_CLI_TRUST_WORKSPACE = "true"
            [Console]::InputEncoding = [System.Text.Encoding]::UTF8
            [Console]::OutputEncoding = [System.Text.Encoding]::UTF8
            $OutputEncoding = [System.Text.Encoding]::UTF8
            try {
                $RawLines = $BatchInput | & gemini @GeminiArgs 2>&1
                $ExitCode = $LASTEXITCODE
            } finally {
                [Console]::InputEncoding = $PrevInputEnc
                [Console]::OutputEncoding = $PrevOutputEnc
                $OutputEncoding = $PrevPipeEnc
                $ErrorActionPreference = $PrevEap
                $env:GEMINI_CLI_TRUST_WORKSPACE = $PrevTrust
            }

            $CleanedLines = $RawLines | ForEach-Object { $_.ToString() } | Where-Object {
                $_ -notmatch '^YOLO mode is enabled\.' -and
                $_ -notmatch '^Warning: Windows 10 detected\.' -and
                $_ -notmatch '^Warning: 256-color support not detected\.' -and
                $_ -notmatch '^Skill conflict detected:' -and
                $_ -notmatch '^Ripgrep is not available\.' -and
                $_ -notmatch '^Code discovery: prefer codebase-memory-mcp' -and
                $_ -notmatch '^Hook system message:' -and
                $_ -notmatch '^Hook execution for ' -and
                $_ -notmatch '^Hook\(s\) \[' -and
                $_ -notmatch '^\[WARNING\] Hook\(s\) \[' -and
                $_ -notmatch '^System\.Management\.Automation\.RemoteException' -and
                $_ -notmatch '^\(node:\d+\)' -and
                $_ -notmatch '^\(Use `node --trace-deprecation'
            }
            $ReviewOutput = ($CleanedLines -join "`r`n").Trim()
            if ($ExitCode -ne 0) {
                Write-Warning "Gemini CLI exited with code $ExitCode on '$($Pkg.Name)' batch $($b + 1)."
                if ([string]::IsNullOrWhiteSpace($ReviewOutput)) {
                    $ReviewOutput = "Gemini CLI exited with code $ExitCode."
                }
            }

            $BatchElapsed = [math]::Round(((Get-Date) - $BatchStart).TotalSeconds, 1)
            Write-Host "  Batch $($b + 1)/$($Batches.Count) completed in ${BatchElapsed}s (exit code $ExitCode)" -ForegroundColor Cyan

            $BatchHeading = if ($Batches.Count -gt 1) { "### Batch $($b + 1) of $($Batches.Count)`r`n`r`n" } else { "" }
            Add-Content -Path $OutputPath -Value "${BatchHeading}${ReviewOutput}`r`n" -Encoding UTF8

            if ($b -lt ($Batches.Count - 1) -and $DelaySeconds -gt 0) {
                Write-Host "  Cooling down ${DelaySeconds}s between batches for TPM limit..." -ForegroundColor DarkGray
                Start-Sleep -Seconds $DelaySeconds
            }
        }

        Add-Content -Path $OutputPath -Value "`r`n---`r`n" -Encoding UTF8
        $Elapsed = [math]::Round(((Get-Date) - $StartTime).TotalSeconds, 1)
        Write-Host "  Slice completed in ${Elapsed}s -> appended to $OutputFile" -ForegroundColor Cyan

        if ($i -lt ($SelectedPackages.Count - 1) -and $DelaySeconds -gt 0) {
            Write-Host "  Cooling down ${DelaySeconds}s for free-tier rate limits..." -ForegroundColor DarkGray
            Start-Sleep -Seconds $DelaySeconds
        }
    }
} finally {
    Pop-Location
}

if (-not $DryRun) {
    Write-Host "Done! Combined review written to $OutputPath" -ForegroundColor Cyan
}
