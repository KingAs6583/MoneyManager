package com.fidluc.moneymanager.core.data.portability

import java.io.InputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * High-performance, streaming on-device CSV/TSV parser for bank and card statements.
 * Supports multi-line bank metadata preambles, auto-delimiter detection (comma, semicolon, tab),
 * split debit/credit, single signed amount, and amount + Dr/Cr type column modes.
 */
object BankStatementParser {

    private val supportedDateFormats = listOf(
        "dd/MM/yyyy",
        "dd-MM-yyyy",
        "yyyy-MM-dd",
        "MM/dd/yyyy",
        "dd/MM/yy",
        "dd-MMM-yyyy",
        "dd MMM yyyy",
        "yyyy/MM/dd"
    )

    private val candidateDelimiters = charArrayOf(',', ';', '\t')

    fun detectHeaderMapping(inputStream: InputStream): Pair<StatementColumnMapping, List<List<String>>> {
        val rawLines = mutableListOf<String>()
        inputStream.bufferedReader().useLines { lines ->
            for (rawLine in lines) {
                val cleaned = rawLine.removePrefix("\uFEFF")
                if (cleaned.isNotBlank()) {
                    rawLines.add(cleaned)
                    if (rawLines.size >= 20) break
                }
            }
        }

        if (rawLines.isEmpty()) {
            return Pair(StatementColumnMapping(), emptyList())
        }

        val delimiter = detectDelimiter(rawLines)
        val sampleRows = rawLines.map { parseCsvLine(it, delimiter) }.filter { it.isNotEmpty() }
        if (sampleRows.isEmpty()) {
            return Pair(StatementColumnMapping(delimiter = delimiter), emptyList())
        }

        var bestHeaderIndex = 0
        var bestScore = -1
        var detectedDateCol = 0
        var detectedDescCol = 1
        var detectedDebitCol = 2
        var detectedCreditCol = 3
        var detectedBalanceCol: Int? = null
        var detectedTypeCol: Int? = null
        var detectedAmountMode = StatementAmountMode.SPLIT_DEBIT_CREDIT

        for ((rowIndex, row) in sampleRows.withIndex()) {
            var score = 0
            var dateCol = -1
            var descCol = -1
            var debitCol = -1
            var creditCol = -1
            var amountCol = -1
            var typeCol: Int? = null
            var balCol: Int? = null

            for ((colIndex, rawHeader) in row.withIndex()) {
                val header = rawHeader.trim().lowercase(Locale.ROOT)
                when {
                    header.contains("date") -> {
                        if (dateCol == -1) dateCol = colIndex
                        score += 3
                    }

                    header.contains("description") || header.contains("particular") ||
                            header.contains("narration") || header.contains("detail") ||
                            header.contains("remark") -> {
                        if (descCol == -1) descCol = colIndex
                        score += 3
                    }

                    header.contains("debit") || header.contains("withdrawal") ||
                            header == "dr" || header.contains("spent") -> {
                        debitCol = colIndex
                        score += 3
                    }

                    header.contains("credit") || header.contains("deposit") ||
                            header == "cr" || header.contains("received") -> {
                        creditCol = colIndex
                        score += 3
                    }

                    header.contains("amount") || header == "amt" -> {
                        if (amountCol == -1) amountCol = colIndex
                        score += 2
                    }

                    header.contains("type") || header == "dr/cr" || header == "cr/dr" || header == "d/c" -> {
                        typeCol = colIndex
                        score += 2
                    }

                    header.contains("balance") || header == "bal" -> {
                        balCol = colIndex
                        score += 1
                    }
                }
            }

            if (score > bestScore) {
                bestScore = score
                bestHeaderIndex = rowIndex
                if (dateCol != -1) detectedDateCol = dateCol
                if (descCol != -1) detectedDescCol = descCol
                detectedBalanceCol = balCol
                detectedTypeCol = typeCol

                when {
                    debitCol != -1 && creditCol != -1 -> {
                        detectedAmountMode = StatementAmountMode.SPLIT_DEBIT_CREDIT
                        detectedDebitCol = debitCol
                        detectedCreditCol = creditCol
                    }

                    amountCol != -1 && typeCol != null -> {
                        detectedAmountMode = StatementAmountMode.AMOUNT_WITH_TYPE_COLUMN
                        detectedDebitCol = amountCol
                        detectedCreditCol = amountCol
                    }

                    amountCol != -1 -> {
                        detectedAmountMode = StatementAmountMode.SINGLE_SIGNED_AMOUNT
                        detectedDebitCol = amountCol
                        detectedCreditCol = amountCol
                    }

                    else -> {
                        detectedAmountMode = StatementAmountMode.SPLIT_DEBIT_CREDIT
                        if (debitCol != -1) detectedDebitCol = debitCol
                        if (creditCol != -1) detectedCreditCol = creditCol
                    }
                }
            }
        }

        var detectedDateFormat = "dd/MM/yyyy"
        if (sampleRows.size > bestHeaderIndex + 1) {
            val dateString =
                sampleRows[bestHeaderIndex + 1].getOrNull(detectedDateCol)?.trim().orEmpty()
            if (dateString.isNotBlank()) {
                detectedDateFormat = detectDateFormat(dateString)
            }
        }

        val mapping = StatementColumnMapping(
            dateIndex = detectedDateCol,
            descIndex = detectedDescCol,
            debitIndex = detectedDebitCol,
            creditIndex = detectedCreditCol,
            balanceIndex = detectedBalanceCol,
            amountTypeIndex = detectedTypeCol,
            amountMode = detectedAmountMode,
            headerRowIndex = bestHeaderIndex,
            delimiter = delimiter,
            dateFormat = detectedDateFormat
        )
        return Pair(mapping, sampleRows)
    }

    fun parseStatementStream(
        inputStream: InputStream,
        mapping: StatementColumnMapping,
        targetAccountId: Long,
        existingFingerprints: Set<String>
    ): StatementImportPreview {
        val validRows = mutableListOf<ParsedStatementRow>()
        var totalRows = 0
        var totalInflow = 0.0
        var totalOutflow = 0.0
        var duplicateCount = 0

        val primaryFormat =
            SimpleDateFormat(mapping.dateFormat, Locale.US).apply { isLenient = true }
        val fallbackFormats = supportedDateFormats.map {
            SimpleDateFormat(it, Locale.US).apply { isLenient = false }
        }
        val displayFormat = SimpleDateFormat("dd MMM yyyy", Locale.US)

        inputStream.bufferedReader().useLines { lines ->
            var nonEmptyRowIndex = -1
            for (rawLine in lines) {
                val cleaned = rawLine.removePrefix("\uFEFF")
                if (cleaned.isBlank()) continue
                nonEmptyRowIndex++

                if (nonEmptyRowIndex < mapping.headerRowIndex) continue

                val tokens = parseCsvLine(cleaned, mapping.delimiter)
                if (tokens.isEmpty()) continue

                if (nonEmptyRowIndex == mapping.headerRowIndex && isLikelyHeaderRow(
                        tokens,
                        mapping
                    )
                ) {
                    continue
                }

                totalRows++

                val rawDate = tokens.getOrNull(mapping.dateIndex)?.trim().orEmpty()
                val rawDesc =
                    sanitizeDescription(tokens.getOrNull(mapping.descIndex)?.trim().orEmpty())
                val rawBalance = mapping.balanceIndex?.let { tokens.getOrNull(it)?.trim() }
                val balanceAmount = rawBalance?.let { parseSignedAmount(it)?.let(::abs) }

                val (debitAmount, creditAmount) = resolveDebitCredit(tokens, mapping)
                if (debitAmount <= 0.0 && creditAmount <= 0.0) continue

                val timestamp = parseDateTimestampFast(rawDate, primaryFormat, fallbackFormats)
                val amountForHash = if (debitAmount > 0.0) debitAmount else creditAmount
                val fingerprint = computeFingerprint(targetAccountId, timestamp, amountForHash, rawDesc)
                val isDuplicate = existingFingerprints.contains(fingerprint)

                if (isDuplicate) {
                    duplicateCount++
                } else {
                    if (creditAmount > 0.0) totalInflow += creditAmount
                    if (debitAmount > 0.0) totalOutflow += debitAmount
                }

                validRows.add(
                    ParsedStatementRow(
                        timestamp = timestamp,
                        formattedDate = displayFormat.format(Date(timestamp)),
                        description = rawDesc,
                        debitAmount = debitAmount,
                        creditAmount = creditAmount,
                        balance = balanceAmount,
                        isDuplicate = isDuplicate,
                        fingerprint = fingerprint
                    )
                )
            }
        }

        return StatementImportPreview(
            totalRows = totalRows,
            validRows = validRows,
            totalInflow = totalInflow,
            totalOutflow = totalOutflow,
            duplicateCount = duplicateCount,
            newRowsCount = validRows.size - duplicateCount
        )
    }

    private fun resolveDebitCredit(
        tokens: List<String>,
        mapping: StatementColumnMapping
    ): Pair<Double, Double> {
        return when (mapping.amountMode) {
            StatementAmountMode.SPLIT_DEBIT_CREDIT -> {
                val rawDebit = tokens.getOrNull(mapping.debitIndex)?.trim().orEmpty()
                val rawCredit = tokens.getOrNull(mapping.creditIndex)?.trim().orEmpty()
                val debit = parseSignedAmount(rawDebit)?.let(::abs) ?: 0.0
                val credit = parseSignedAmount(rawCredit)?.let(::abs) ?: 0.0
                debit to credit
            }

            StatementAmountMode.SINGLE_SIGNED_AMOUNT -> {
                val rawAmt = tokens.getOrNull(mapping.debitIndex)?.trim().orEmpty()
                val signed = parseSignedAmount(rawAmt) ?: return 0.0 to 0.0
                val isExplicitCr = rawAmt.contains("cr", ignoreCase = true)
                val isExplicitDr = rawAmt.contains("dr", ignoreCase = true)
                when {
                    isExplicitCr -> 0.0 to abs(signed)
                    isExplicitDr || signed < 0.0 -> abs(signed) to 0.0
                    else -> 0.0 to signed
                }
            }

            StatementAmountMode.AMOUNT_WITH_TYPE_COLUMN -> {
                val rawAmt = tokens.getOrNull(mapping.debitIndex)?.trim().orEmpty()
                val amount = parseSignedAmount(rawAmt)?.let(::abs) ?: return 0.0 to 0.0
                val typeToken =
                    mapping.amountTypeIndex?.let { tokens.getOrNull(it)?.trim().orEmpty() }
                        .orEmpty()
                val isCredit = typeToken.equals("CR", ignoreCase = true) ||
                        typeToken.contains("credit", ignoreCase = true) ||
                        typeToken.contains("deposit", ignoreCase = true) ||
                        typeToken == "+"
                if (isCredit) 0.0 to amount else amount to 0.0
            }
        }
    }

    private fun isLikelyHeaderRow(tokens: List<String>, mapping: StatementColumnMapping): Boolean {
        val dateCol = tokens.getOrNull(mapping.dateIndex)?.lowercase(Locale.ROOT).orEmpty()
        val descCol = tokens.getOrNull(mapping.descIndex)?.lowercase(Locale.ROOT).orEmpty()
        return dateCol.contains("date") || descCol.contains("particular") ||
                descCol.contains("desc") || descCol.contains("narration") || descCol.contains("detail")
    }

    private fun detectDelimiter(lines: List<String>): Char {
        var bestDelimiter = ','
        var bestScore = lines.size
        for (delim in candidateDelimiters) {
            val totalCols = lines.sumOf { parseCsvLine(it, delim).size }
            if (totalCols > bestScore) {
                bestScore = totalCols
                bestDelimiter = delim
            }
        }
        return bestDelimiter
    }

    fun parseCsvLine(line: String, delimiter: Char = ','): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == delimiter && !inQuotes -> {
                    result.add(sb.toString().trim())
                    sb.clear()
                }

                else -> sb.append(ch)
            }
        }
        result.add(sb.toString().trim())
        return result
    }

    fun sanitizeDescription(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return "Imported Transaction"
        val firstChar = trimmed[0]
        return if (firstChar == '=' || firstChar == '+' || firstChar == '-' || firstChar == '@') {
            "'$trimmed"
        } else {
            trimmed
        }
    }

    private fun parseSignedAmount(raw: String): Double? {
        if (raw.isBlank()) return null
        var text = raw.trim()
        val isParenNegative = text.startsWith("(") && text.endsWith(")")
        if (isParenNegative) text = text.substring(1, text.length - 1)
        val cleaned = text.replace(",", "")
            .replace("INR", "", ignoreCase = true)
            .replace("Rs.", "", ignoreCase = true)
            .replace("₹", "")
            .replace("$", "")
            .replace("€", "")
            .replace("£", "")
            .replace("Cr", "", ignoreCase = true)
            .replace("Dr", "", ignoreCase = true)
            .trim()
        val parsed = cleaned.toDoubleOrNull() ?: return null
        return if (isParenNegative) -abs(parsed) else parsed
    }

    private fun detectDateFormat(sample: String): String {
        for (pattern in supportedDateFormats) {
            try {
                SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }.parse(sample)
                return pattern
            } catch (_: Exception) {
            }
        }
        return "dd/MM/yyyy"
    }

    private fun parseDateTimestampFast(
        rawDate: String,
        primaryFormat: SimpleDateFormat,
        fallbackFormats: List<SimpleDateFormat>
    ): Long {
        if (rawDate.isBlank()) return System.currentTimeMillis()
        try {
            primaryFormat.parse(rawDate)?.let { return it.time }
        } catch (_: Exception) {
        }
        for (sdf in fallbackFormats) {
            try {
                sdf.parse(rawDate)?.let { return it.time }
            } catch (_: Exception) {
            }
        }
        return System.currentTimeMillis()
    }

    fun computeFingerprint(accountId: Long, timestamp: Long, amount: Double, description: String): String {
        val normalized = "${accountId}|${timestamp / (1000 * 60 * 60 * 24)}|${String.format(Locale.US, "%.2f", amount)}|${description.trim().lowercase(Locale.ROOT)}"
        val md = MessageDigest.getInstance("SHA-256")
        val bytes = md.digest(normalized.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
