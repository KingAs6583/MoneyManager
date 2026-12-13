package com.fidluc.moneymanager.core.data.portability

import java.io.BufferedReader
import java.io.InputStream
import java.io.InputStreamReader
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
    val assetTypeCol: Int? = null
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

    fun parseTableSource(openStream: () -> InputStream): List<List<String>> {
        return StatementFileSource.readAllRows(openStream)
    }

    fun parseCsvTable(inputStream: InputStream): List<List<String>> {
        val table = mutableListOf<List<String>>()
        BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8)).use { reader ->
            var lineIndex = 0
            reader.forEachLine { rawLine ->
                val cleanedLine = if (lineIndex == 0) rawLine.removePrefix("\uFEFF") else rawLine
                lineIndex++
                if (cleanedLine.isNotBlank()) {
                    table.add(splitCsvLine(cleanedLine))
                }
            }
        }
        return table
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
        if (table.size <= 1) return PortfolioCsvParseResult(emptyList(), 0)
        val parsed = mutableListOf<ParsedHoldingRow>()
        var skipped = 0

        for (i in 1 until table.size) {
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
        return cleaned.replace(Regex("\\s+"), " ").trim()
    }

    fun sanitizeNumber(raw: String): Double? {
        val cleaned = raw
            .replace("₹", "")
            .replace("$", "")
            .replace(",", "")
            .replace("%", "")
            .trim()
        if (cleaned.isBlank() || cleaned == "-" || cleaned == "--") return null
        return cleaned.toDoubleOrNull()
    }

    private fun normalizeAssetType(raw: String, fallback: String): String {
        val v = raw.trim().uppercase(Locale.US)
        return when {
            v.contains("ETF") -> "ETF"
            v.contains("MUTUAL") || v == "MF" -> "MUTUAL_FUND"
            v.contains("CRYPTO") -> "CRYPTO"
            v.contains("BOND") || v.contains("SGB") -> "BOND"
            v.contains("EQ") || v.contains("STOCK") -> "EQUITY"
            else -> fallback
        }
    }

    private fun splitCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            when (val ch = line[i]) {
                '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }

                ',' if !inQuotes -> {
                    result.add(current.toString().trim())
                    current.clear()
                }

                else -> current.append(ch)
            }
            i++
        }
        result.add(current.toString().trim())
        return result
    }
}
