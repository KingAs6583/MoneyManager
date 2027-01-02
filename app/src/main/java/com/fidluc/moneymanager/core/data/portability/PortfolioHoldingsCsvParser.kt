package com.fidluc.moneymanager.core.data.portability

import java.io.InputStream
import java.util.Locale

enum class HoldingImportMode(val label: String, val description: String) {
    UPSERT("Update & Insert", "Updates matching holdings and adds new ones."),
    INSERT_ONLY("Insert New Only", "Adds only symbols not already in this broker."),
    UPDATE_ONLY("Update Existing Only", "Updates prices/qty for matching symbols only.")
}

data class PortfolioColumnMapping(
    val symbolCol: Int,
    val quantityCol: Int,
    val buyPriceCol: Int? = null,
    val currentPriceCol: Int? = null,
    val companyNameCol: Int? = null,
    val assetTypeCol: Int? = null,
    val headerRowIndex: Int = 0
)

data class PortfolioFileInspection(
    val sheetNames: List<String>,
    val selectedSheetIndex: Int,
    val table: List<List<String>>,
    val suggestedHeaderRowIndex: Int,
    val mapping: PortfolioColumnMapping
)

data class ParsedHoldingRow(
    val symbol: String,
    val companyName: String,
    val quantity: Double,
    val buyPrice: Double,
    val currentPrice: Double,
    val assetType: String
)

data class PortfolioCsvParseResult(
    val rows: List<ParsedHoldingRow>,
    val skippedCount: Int
)

/**
 * Pure Kotlin CSV parser & sanitizer for broker portfolio holdings exports
 * (Major brokerages or generic CSV files).
 */
object PortfolioHoldingsCsvParser {

    private val multiSpaceRegex = Regex("\\s+")

    fun parseTableSource(
        openStream: () -> InputStream,
        sheetIndex: Int = 0
    ): List<List<String>> {
        return StatementFileSource.readAllRows(openStream, sheetIndex = sheetIndex)
    }

    fun inspectAndLoad(openStream: () -> InputStream): PortfolioFileInspection {
        val inspection = StatementFileSource.inspectFile(openStream)
        val bestSheetIndex = detectBestSheetIndex(inspection.sheetSamples)
        val table = parseTableSource(openStream, sheetIndex = bestSheetIndex)
        val headerRowIndex = detectHeaderRowIndex(table)
        val mapping = autoDetectMapping(table.getOrElse(headerRowIndex) { emptyList() })
            .copy(headerRowIndex = headerRowIndex)
        return PortfolioFileInspection(
            sheetNames = inspection.sheetNames,
            selectedSheetIndex = bestSheetIndex,
            table = table,
            suggestedHeaderRowIndex = headerRowIndex,
            mapping = mapping
        )
    }

    fun detectBestSheetIndex(samples: List<SheetSample>): Int {
        if (samples.size <= 1) return samples.firstOrNull()?.sheetIndex ?: 0
        var bestIdx = samples.first().sheetIndex
        var bestScore = Int.MIN_VALUE
        samples.forEach { sample ->
            val bestRowScore = sample.sampleRows.maxOfOrNull { scoreHeaderRow(it) } ?: 0
            val nameLower = sample.sheetName.lowercase(Locale.US)
            val nameBonus = if (
                nameLower.contains("holding") ||
                nameLower.contains("portfolio") ||
                nameLower.contains("equity") ||
                nameLower.contains("position")
            ) 2 else 0
            val totalScore = bestRowScore + nameBonus
            if (totalScore > bestScore) {
                bestScore = totalScore
                bestIdx = sample.sheetIndex
            }
        }
        return bestIdx
    }

    fun detectHeaderRowIndex(rows: List<List<String>>, maxScanRows: Int = 40): Int {
        if (rows.isEmpty()) return 0
        val limit = minOf(rows.size, maxScanRows)
        var bestIdx = 0
        var bestScore = 0
        for (i in 0 until limit) {
            val score = scoreHeaderRow(rows[i])
            if (score > bestScore) {
                bestScore = score
                bestIdx = i
            }
        }
        // Require at least two meaningful holdings-keyword matches before skipping row 0.
        return if (bestScore >= 5) bestIdx else 0
    }

    private fun scoreHeaderRow(row: List<String>): Int {
        val nonBlank = row.count { it.isNotBlank() }
        if (nonBlank < 2) return 0
        // Reject numeric data rows so a holding whose name contains header keywords cannot outrank the real header.
        if (row.any { sanitizeNumber(it) != null }) return 0
        var score = 0
        var matchedKeywords = 0
        row.forEach { rawCell ->
            val h = rawCell.trim().lowercase(Locale.US)
            if (h.isBlank()) return@forEach
            when {
                h in listOf(
                    "symbol",
                    "instrument",
                    "ticker",
                    "scrip",
                    "isin",
                    "qty",
                    "qty.",
                    "quantity",
                    "units",
                    "shares",
                    "net qty"
                ) || h.contains("symbol") || h.contains("instrument") ||
                        h.contains("ticker") || h.contains("qty") || h.contains("quantity") -> {
                    score += 3
                    matchedKeywords++
                }

                h.contains("avg") || h.contains("buy") || h.contains("cost") ||
                        h.contains("purchase") || h in listOf("ltp", "cmp", "close") ||
                        h.contains("current price") || h.contains("market price") -> {
                    score += 2
                    matchedKeywords++
                }

                h.contains("company") || h == "name" || h.contains("stock") ||
                        h.contains("share") || h.contains("security") ||
                        h.contains("asset") || h.contains("category") || h.contains("type") -> {
                    score += 1
                    matchedKeywords++
                }
            }
        }
        if (matchedKeywords >= 2 && nonBlank >= 3) {
            score += 1
        }
        return if (matchedKeywords >= 2) score else 0
    }

    fun autoDetectMapping(headers: List<String>): PortfolioColumnMapping {
        var symbolCol = 0
        var foundSymbol = false
        var quantityCol = 1.coerceAtMost((headers.size - 1).coerceAtLeast(0))
        var buyPriceCol: Int? = null
        var currentPriceCol: Int? = null
        var companyNameCol: Int? = null
        var assetTypeCol: Int? = null

        headers.forEachIndexed { idx, rawHeader ->
            val h = rawHeader.trim().lowercase(Locale.US)
            when {
                h in listOf(
                    "symbol",
                    "instrument",
                    "ticker",
                    "scrip",
                    "stock",
                    "share",
                    "share name",
                    "security"
                ) ||
                        (h.contains("symbol") || h.contains("instrument") || h.contains("ticker")) -> {
                    symbolCol = idx
                    foundSymbol = true
                }

                h in listOf("qty", "qty.", "quantity", "units", "shares", "net qty") ||
                        h.contains("qty") || h.contains("quantity") -> {
                    quantityCol = idx
                }

                h.contains("avg") || h.contains("buy") || h.contains("cost") || h.contains("purchase") -> {
                    buyPriceCol = idx
                }

                h in listOf("ltp", "cmp", "price", "current price", "market price", "close") ||
                        h.contains("ltp") || h.contains("current") || h.contains("market") -> {
                    currentPriceCol = idx
                }

                h.contains("company") || h == "name" || h.contains("description") -> {
                    companyNameCol = idx
                }

                h.contains("type") || h.contains("asset") || h.contains("category") -> {
                    assetTypeCol = idx
                }
            }
        }

        if (!foundSymbol && companyNameCol != null) {
            symbolCol = companyNameCol
        }

        return PortfolioColumnMapping(
            symbolCol = symbolCol,
            quantityCol = quantityCol,
            buyPriceCol = buyPriceCol,
            currentPriceCol = currentPriceCol,
            companyNameCol = companyNameCol,
            assetTypeCol = assetTypeCol
        )
    }

    fun parseRows(
        table: List<List<String>>,
        mapping: PortfolioColumnMapping,
        defaultAssetType: String = "EQUITY"
    ): PortfolioCsvParseResult {
        val startRow = (mapping.headerRowIndex + 1).coerceAtLeast(1)
        if (table.size <= startRow) return PortfolioCsvParseResult(emptyList(), 0)
        val parsed = mutableListOf<ParsedHoldingRow>()
        var skipped = 0

        for (i in startRow until table.size) {
            val cols = table[i]
            val rawSymbol = cols.getOrNull(mapping.symbolCol).orEmpty()
            val symbol = sanitizeSymbol(rawSymbol)
            val qty = sanitizeNumber(cols.getOrNull(mapping.quantityCol).orEmpty())

            if (symbol.isBlank() || qty == null || qty <= 0.0) {
                skipped++
                continue
            }

            val rawBuy = mapping.buyPriceCol?.let { sanitizeNumber(cols.getOrNull(it).orEmpty()) }
            val rawCurr =
                mapping.currentPriceCol?.let { sanitizeNumber(cols.getOrNull(it).orEmpty()) }

            val buyPrice = (rawBuy ?: rawCurr ?: 0.0).coerceAtLeast(0.0)
            val currentPrice = (rawCurr ?: rawBuy ?: 0.0).coerceAtLeast(0.0)
            if (buyPrice <= 0.0 && currentPrice <= 0.0) {
                skipped++
                continue
            }

            val companyName = mapping.companyNameCol
                ?.let { cols.getOrNull(it)?.trim() }
                ?.takeIf { it.isNotBlank() }
                ?: symbol

            val assetType = mapping.assetTypeCol
                ?.let { normalizeAssetType(cols.getOrNull(it).orEmpty(), defaultAssetType) }
                ?: defaultAssetType

            parsed.add(
                ParsedHoldingRow(
                    symbol = symbol,
                    companyName = companyName,
                    quantity = qty,
                    buyPrice = if (buyPrice > 0.0) buyPrice else currentPrice,
                    currentPrice = if (currentPrice > 0.0) currentPrice else buyPrice,
                    assetType = assetType
                )
            )
        }

        return PortfolioCsvParseResult(rows = parsed, skippedCount = skipped)
    }

    fun sanitizeSymbol(raw: String): String {
        var cleaned = raw.trim().uppercase(Locale.US)
        if (cleaned.isBlank()) return ""
        cleaned = cleaned
            .removeSuffix("-EQ")
            .removeSuffix("-BE")
            .removeSuffix(".NS")
            .removeSuffix(".BO")
        return cleaned.replace(multiSpaceRegex, " ").trim()
    }

    fun sanitizeNumber(raw: String): Double? {
        val cleaned = raw
            .replace("₹", "")
            .replace("$", "")
            .replace("€", "")
            .replace("£", "")
            .replace("¥", "")
            .replace(",", "")
            .replace("%", "")
            .trim()
        if (cleaned.isBlank() || cleaned == "-" || cleaned == "--") return null
        return cleaned.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    private fun normalizeAssetType(raw: String, fallback: String): String {
        val v = raw.trim().uppercase(Locale.US)
        return when {
            v.contains("ETF") -> "ETF"
            v.contains("MUTUAL") || v == "MF" -> "MUTUAL_FUND"
            v.contains("FIXED DEPOSIT") || v.contains("FIXED_DEPOSIT") || v == "FD" -> "FIXED_DEPOSIT"
            v.contains("CRYPTO") -> "CRYPTO"
            v.contains("BOND") || v.contains("SGB") -> "BOND"
            v.contains("EQ") || v.contains("STOCK") -> "EQUITY"
            else -> fallback
        }
    }

}
