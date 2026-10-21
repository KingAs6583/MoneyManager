package com.fidluc.moneymanager.core.data.portability

import java.io.InputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * High-performance, streaming on-device CSV parser for bank and card statements.
 * Features automatic header column auto-detection, multi-format date resolution,
 * and SHA-256 duplicate transaction fingerprinting.
 */
object BankStatementParser {

    private val supportedDateFormats = listOf(
        "dd/MM/yyyy",
        "dd-MM-yyyy",
        "yyyy-MM-dd",
        "MM/dd/yyyy",
        "dd/MM/yy",
        "dd-MMM-yyyy",
        "yyyy/MM/dd"
    )

    /**
     * Inspects the first 15 lines of a CSV stream to identify candidate column headers.
     */
    fun detectHeaderMapping(inputStream: InputStream): Pair<StatementColumnMapping, List<List<String>>> {
        val sampleRows = mutableListOf<List<String>>()

        inputStream.bufferedReader().useLines { lines ->
            for (line in lines.take(15)) {
                val tokens = parseCsvLine(line)
                if (tokens.isNotEmpty()) {
                    sampleRows.add(tokens)
                }
            }
        }

        if (sampleRows.isEmpty()) {
            return Pair(StatementColumnMapping(), emptyList())
        }

        // Find the row that best matches header names
        var bestHeaderIndex = 0
        var bestScore = -1
        var detectedDateCol = 0
        var detectedDescCol = 1
        var detectedDebitCol = 2
        var detectedCreditCol = 3
        var detectedBalanceCol: Int? = null

        for ((rowIndex, row) in sampleRows.withIndex()) {
            var score = 0
            var dateCol = -1
            var descCol = -1
            var debitCol = -1
            var creditCol = -1
            var balCol: Int? = null

            for ((colIndex, rawHeader) in row.withIndex()) {
                val header = rawHeader.trim().lowercase(Locale.ROOT)
                when {
                    header.contains("date") || header.contains("txn date") || header.contains("value date") -> {
                        dateCol = colIndex
                        score += 3
                    }
                    header.contains("description") || header.contains("particulars") || header.contains("narration") || header.contains("details") || header.contains("remark") -> {
                        descCol = colIndex
                        score += 3
                    }
                    header.contains("debit") || header.contains("withdrawal") || header.contains("dr") || header.contains("spent") -> {
                        debitCol = colIndex
                        score += 3
                    }
                    header.contains("credit") || header.contains("deposit") || header.contains("cr") || header.contains("received") -> {
                        creditCol = colIndex
                        score += 3
                    }
                    header.contains("balance") || header.contains("bal") -> {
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
                if (debitCol != -1) detectedDebitCol = debitCol
                if (creditCol != -1) detectedCreditCol = creditCol
                detectedBalanceCol = balCol
            }
        }

        // Auto-detect date format from subsequent row sample
        var detectedDateFormat = "dd/MM/yyyy"
        if (sampleRows.size > bestHeaderIndex + 1) {
            val sampleDataRow = sampleRows[bestHeaderIndex + 1]
            if (sampleDataRow.size > detectedDateCol) {
                val dateString = sampleDataRow[detectedDateCol].trim()
                detectedDateFormat = detectDateFormat(dateString)
            }
        }

        val mapping = StatementColumnMapping(
            dateIndex = detectedDateCol,
            descIndex = detectedDescCol,
            debitIndex = detectedDebitCol,
            creditIndex = detectedCreditCol,
            balanceIndex = detectedBalanceCol,
            dateFormat = detectedDateFormat
        )

        return Pair(mapping, sampleRows)
    }

    /**
     * Parses the entire CSV stream into validated statement rows, computing
     * duplicate flags against the set of known existing fingerprints.
     */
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

        val dateFormat = SimpleDateFormat(mapping.dateFormat, Locale.getDefault())

        inputStream.bufferedReader().useLines { lines ->
            var isFirstLine = true
            for (line in lines) {
                val tokens = parseCsvLine(line)
                if (tokens.isEmpty()) continue

                // Skip header line if tokens look like text
                if (isFirstLine) {
                    isFirstLine = false
                    val firstCol = tokens.getOrNull(mapping.dateIndex)?.lowercase(Locale.ROOT) ?: ""
                    if (firstCol.contains("date") || firstCol.contains("particular") || firstCol.contains("desc")) {
                        continue
                    }
                }

                totalRows++

                // Extract fields
                val rawDate = tokens.getOrNull(mapping.dateIndex)?.trim() ?: ""
                val rawDesc = tokens.getOrNull(mapping.descIndex)?.trim() ?: "Imported Transaction"
                val rawDebit = tokens.getOrNull(mapping.debitIndex)?.trim() ?: ""
                val rawCredit = tokens.getOrNull(mapping.creditIndex)?.trim() ?: ""
                val rawBalance = mapping.balanceIndex?.let { tokens.getOrNull(it)?.trim() }

                val debitAmount = parseNumericAmount(rawDebit)
                val creditAmount = parseNumericAmount(rawCredit)
                val balanceAmount = rawBalance?.let { parseNumericAmount(it) }

                // Must have at least one non-zero amount
                if (debitAmount <= 0.0 && creditAmount <= 0.0) {
                    continue
                }

                // Parse timestamp
                val timestamp = parseDateTimestamp(rawDate, dateFormat)

                // Compute fingerprint
                val amountForHash = if (debitAmount > 0) debitAmount else creditAmount
                val fingerprint = computeFingerprint(targetAccountId, timestamp, amountForHash, rawDesc)
                val isDuplicate = existingFingerprints.contains(fingerprint)

                if (isDuplicate) {
                    duplicateCount++
                } else {
                    if (creditAmount > 0) totalInflow += creditAmount
                    if (debitAmount > 0) totalOutflow += debitAmount
                }

                validRows.add(
                    ParsedStatementRow(
                        timestamp = timestamp,
                        formattedDate = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(timestamp)),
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

    fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false

        for (ch in line) {
            when {
                ch == '\"' -> {
                    inQuotes = !inQuotes
                }
                ch == ',' && !inQuotes -> {
                    result.add(sb.toString().trim())
                    sb.clear()
                }
                else -> {
                    sb.append(ch)
                }
            }
        }
        result.add(sb.toString().trim())
        return result
    }

    private fun parseNumericAmount(raw: String): Double {
        if (raw.isBlank()) return 0.0
        // Clean out commas, spaces, currency symbols
        val cleaned = raw.replace(",", "")
            .replace("₹", "")
            .replace("$", "")
            .replace("€", "")
            .replace("£", "")
            .replace("Cr", "", ignoreCase = true)
            .replace("Dr", "", ignoreCase = true)
            .trim()

        return cleaned.toDoubleOrNull()?.let { abs(it) } ?: 0.0
    }

    private fun detectDateFormat(sample: String): String {
        for (pattern in supportedDateFormats) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.getDefault())
                sdf.isLenient = false
                sdf.parse(sample)
                return pattern
            } catch (_: Exception) {
            }
        }
        return "dd/MM/yyyy"
    }

    private fun parseDateTimestamp(rawDate: String, primaryFormat: SimpleDateFormat): Long {
        if (rawDate.isBlank()) return System.currentTimeMillis()
        try {
            primaryFormat.isLenient = true
            val date = primaryFormat.parse(rawDate)
            if (date != null) return date.time
        } catch (_: Exception) {
        }

        for (pattern in supportedDateFormats) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.getDefault())
                val d = sdf.parse(rawDate)
                if (d != null) return d.time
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
