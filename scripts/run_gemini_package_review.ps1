<#
.SYNOPSIS
    Runs a feature/package-by-package code review of MoneyManager using Semgrep (optional)
    and Gemini CLI, appending all findings into a single Markdown report (GEMINI_CODE_REVIEW.md).

.DESCRIPTION
    Excludes icons, charts, tests, images, and markdown docs so free-tier LLM context and
    rate limits stay focused on application logic, security, and Compose UI.

.EXAMPLE
    .\scripts\run_gemini_package_review.ps1
    .\scripts\run_gemini_package_review.ps1 -RunSemgrep -UseCodeReviewExtension
    .\scripts\run_gemini_package_review.ps1 -PackageFilter "Security" -DelaySeconds 5
    .\scripts\run_gemini_package_review.ps1 -DryRun
#>
[CmdletBinding()]
param(
    [string]$OutputFile = "GEMINI_CODE_REVIEW.md",
    [string]$PackageFilter = "",
    [int]$DelaySeconds = 15,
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
            Add-Content -Path $OutputPath -Value "## 0. Semgrep Static Scan`r`n`r`n``````text`r`n$SemgrepOut`r`n```````r`n---`r`n" -Encoding UTF8
        }
    }
}

$SelectedPackages = if ([string]::IsNullOrWhiteSpace($PackageFilter)) {
    $Packages
} else {
    $Packages | Where-Object { $_.Name -like "*$PackageFilter*" }
}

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

        $Prompt = @"
Review ONLY the Kotlin/XML files in these paths: $PathList.
Skip any icons, images, tests, or markdown files.
Focus areas: $($Pkg.Focus)

Report only concrete, verified findings with exact file paths, line numbers, severity (Critical/High/Medium/Low), root cause, and concise fix recommendation. If no issues are found, state 'No significant issues found.' Format the output cleanly in Markdown without emojis.
"@

        Write-Host "[$($i + 1)/$($SelectedPackages.Count)] Reviewing: $($Pkg.Name)" -ForegroundColor Green
        if ($DryRun) {
            Write-Host "  Paths: $PathList" -ForegroundColor DarkGray
            continue
        }

        $GeminiArgs = @("-p", $Prompt, "--yolo")
        if ($UseCodeReviewExtension) {
            $GeminiArgs += @("-e", "code-review")
        }

        $ReviewOutput = (& gemini @GeminiArgs 2>&1 | Out-String).Trim()
        $Section = @"
## $($Pkg.Name)

**Reviewed Paths:** ``$PathList``

$ReviewOutput

---

"@
        Add-Content -Path $OutputPath -Value $Section -Encoding UTF8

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
