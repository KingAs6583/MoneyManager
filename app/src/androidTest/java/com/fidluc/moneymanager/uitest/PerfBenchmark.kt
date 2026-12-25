package com.fidluc.moneymanager.uitest

/**
 * Marks instrumentation benchmark runners that require pre-seeded state via
 * `scripts/run_perf_suite.ps1` and should be excluded from default
 * `:app:connectedUitestAndroidTest` runs.
 */
@Target(AnnotationTarget.CLASS, AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class PerfBenchmark
