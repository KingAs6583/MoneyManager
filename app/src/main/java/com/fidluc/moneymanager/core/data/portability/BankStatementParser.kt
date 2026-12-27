package com.fidluc.moneymanager.core.data.portability

import com.fidluc.moneymanager.core.utils.formatFixed
import java.io.InputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

class StatementRowLimitExceededException(val limit: Int) :
    Exception("Statement exceeds the $limit-row import limit. Please split the file into smaller date ranges.")

/**
 * High-performance, streaming on-device CSV/TSV parser for bank and card statements.
 * Supports multi-line bank metadata preambles, auto-delimiter detection (comma, semicolon, tab),
 * split debit/credit, single signed amount, and amount + Dr/Cr type column modes.
 */
object BankStatementParser {

    private val supportedDateFormats = listOf(
        "dd/MM/yyyy",
        "dd-MM-yyyy",
        "dd.MM.yyyy",
        "yyyy-MM-dd",
        "MM/dd/yyyy",
        "dd/MM/yy",
        "dd.MM.yy",
        "dd-MM-yy",
        "dd-MMM-yyyy",
        "dd-MMM-yy",
        "dd MMM yyyy",
        "yyyy/MM/dd"
    )

    private val candidateDelimiters = charArrayOf(',', ';', '\t')

    private const val EXCEL_SERIAL_MIN = 20000.0
    private const val EXCEL_SERIAL_MAX = 80000.0
    const val MAX_STATEMENT_ROWS = 5_000

    private val typeColumnExclusions = setOf("dr/cr", "cr/dr", "dr / cr", "cr / dr", "d/c")
    private val pageOfRegex = Regex("""^page\s+\d+\s+of\s+\d+$""", RegexOption.IGNORE_CASE)
    private val inlineCrRegex = Regex("""(?:^|\b|\d)cr\b""", RegexOption.IGNORE_CASE)
    private val inlineDrRegex = Regex("""(?:^|\b|\d)dr\b""", RegexOption.IGNORE_CASE)
    private val FOUR_DIGIT_YEAR_REGEX = Regex("""\d{4}""")
    private val creditCardMarkers = listOf(
        "credit limit",
        "minimum amount due",
        "min amount due",
        "total amount due",
        "available credit",
        "credit card statement",
        "card no",
        "card number"
    )

    private data class ScoredSheetHeader(
        val sheetIndex: Int,
        val score: Int,
        val mapping: StatementColumnMapping,
        val sampleRows: List<List<String>>
    )

    private data class PendingStatementRow(
        val timestamp: Long,
        val formattedDate: String,
        var description: String,
        val referenceColumnValue: String?,
        val debitAmount: Double,
        val creditAmount: Double,
        val balance: Double?
    )

    fun detectHeaderMapping(inputStream: InputStream): Pair<StatementColumnMapping, List<List<String>>> {
        val inspection = StatementFileSource.inspectFile(openStream = { inputStream })
        return detectHeaderMappingFromInspection(inspection, preferredSheetIndex = null)
    }

    fun detectHeaderMapping(
        openStream: () -> InputStream,
        preferredSheetIndex: Int? = null,
        password: String? = null
    ): Pair<StatementColumnMapping, List<List<String>>> {
        val inspection = StatementFileSource.inspectFile(openStream, password = password)
        return detectHeaderMappingFromInspection(inspection, preferredSheetIndex)
    }

    private fun detectHeaderMappingFromInspection(
        inspection: FileInspectionResult,
        preferredSheetIndex: Int?
    ): Pair<StatementColumnMapping, List<List<String>>> {
        if (inspection.sheetSamples.isEmpty()) {
            return Pair(
                StatementColumnMapping(
                    delimiter = inspection.delimiter,
                    sheetNames = inspection.sheetNames,
                    detectedFormat = inspection.format.toSourceLabel()
                ),
                emptyList()
            )
        }

        val scoredSheets = inspection.sheetSamples.map { sample ->
            scoreSheetSample(
                sheetIndex = sample.sheetIndex,
                sampleRows = sample.sampleRows,
                delimiter = inspection.delimiter,
                sheetNames = inspection.sheetNames,
                detectedFormat = inspection.format.toSourceLabel()
            )
        }

        val chosen = if (preferredSheetIndex != null) {
            scoredSheets.firstOrNull { it.sheetIndex == preferredSheetIndex }
                ?: scoredSheets.first()
        } else {
            scoredSheets.maxByOrNull { it.score } ?: scoredSheets.first()
        }

        return Pair(chosen.mapping, chosen.sampleRows)
    }

    /**
     * Returns true when [headers] contains at least one Date column and at least one
     * Description or Amount/Debit/Credit column, filtering out summary/reward tables.
     */
    fun isStatementTableHeader(headers: List<String>): Boolean {
        if (headers.isEmpty()) return false
        var hasDate = false
        var hasDescOrAmount = false
        for (raw in headers) {
            val h = raw.trim().lowercase(Locale.ROOT)
            if (h.isEmpty()) continue
            if (h.contains("date") || h == "txn date" || h == "tran date" ||
                h == "value date" || h == "post date" || h == "posting date"
            ) {
                hasDate = true
            }
            if (h.contains("description") || h.contains("particular") ||
                h.contains("narration") || h.contains("detail") ||
                h.contains("remark") || h.contains("merchant") ||
                h.contains("debit") || h.contains("withdrawal") || h == "dr" ||
                h.contains("credit") || h.contains("deposit") || h == "cr" ||
                (!h.contains("bal") && (h.contains("amount") || h == "amt"))
            ) {
                hasDescOrAmount = true
            }
        }
        return hasDate && hasDescOrAmount
    }

    private fun StatementFileFormat.toSourceLabel(): String = when (this) {
        StatementFileFormat.CSV -> "CSV"
        StatementFileFormat.SPREADSHEET -> "EXCEL"
        StatementFileFormat.PDF -> "PDF"
    }

    private fun isReferenceColumnHeader(header: String): Boolean {
        if (header.contains("date") || header.contains("amount") || header.contains("amt") ||
            header.contains("bal") || header.contains("type")
        ) {
            return false
        }
        return header.contains("chq") ||
                header.contains("cheque") ||
                header.contains("utr") ||
                header.contains("rrn") ||
                header.contains("ref") ||
                header.contains("txn id") ||
                header.contains("transaction id") ||
                header.contains("instrument") ||
                header.contains("doc no") ||
                header.contains("voucher")
    }

    private fun scoreSheetSample(
        sheetIndex: Int,
        sampleRows: List<List<String>>,
        delimiter: Char,
        sheetNames: List<String>,
        detectedFormat: String
    ): ScoredSheetHeader {
        if (sampleRows.isEmpty()) {
            return ScoredSheetHeader(
                sheetIndex = sheetIndex,
                score = -1,
                mapping = StatementColumnMapping(
                    delimiter = delimiter,
                    sheetNames = sheetNames,
                    selectedSheetIndex = sheetIndex,
                    detectedFormat = detectedFormat
                ),
                sampleRows = emptyList()
            )
        }

        var bestHeaderIndex = 0
        var bestScore = -1
        var detectedDateCol = 0
        var detectedDescCol = 1
        var detectedDebitCol = 2
        var detectedCreditCol = 3
        var detectedBalanceCol: Int? = null
        var detectedTypeCol: Int? = null
        var detectedReferenceCol: Int? = null
        var detectedAmountMode = StatementAmountMode.SPLIT_DEBIT_CREDIT

        for ((rowIndex, row) in sampleRows.withIndex()) {
            var score = 0
            var dateCol = -1
            var descCol = -1
            var fallbackRefCol = -1
            var debitCol = -1
            var creditCol = -1
            var amountCol = -1
            var typeCol: Int? = null
            var balCol: Int? = null

            for ((colIndex, rawHeader) in row.withIndex()) {
                val header = rawHeader.trim().lowercase(Locale.ROOT)
                val isTypeMarker = typeColumnExclusions.any { header == it || header.contains(it) }
                when {
                    header.contains("date") || header == "txn date" ||
                            header == "tran date" || header == "value date" -> {
                        if (dateCol == -1) dateCol = colIndex
                        score += 3
                    }

                    header.contains("description") || header.contains("particular") ||
                            header.contains("narration") || header.contains("detail") ||
                            header.contains("remark") || header.contains("merchant") -> {
                        if (descCol == -1) descCol = colIndex
                        score += 3
                    }

                    isReferenceColumnHeader(header) -> {
                        if (fallbackRefCol == -1) fallbackRefCol = colIndex
                        score += 1
                    }

                    !isTypeMarker && (header.contains("debit") || header.contains("withdrawal") ||
                            header == "dr" || header.contains("spent")) -> {
                        debitCol = colIndex
                        score += 3
                    }

                    !isTypeMarker && (header.contains("credit") || header.contains("deposit") ||
                            header == "cr" || header.contains("received")) -> {
                        creditCol = colIndex
                        score += 3
                    }

                    !header.contains("bal") && (header.contains("amount") || header == "amt") -> {
                        if (amountCol == -1) amountCol = colIndex
                        score += 2
                    }

                    isTypeMarker || header.contains("type") -> {
                        typeCol = colIndex
                        score += 2
                    }

                    header.contains("balance") || header == "bal" -> {
                        balCol = colIndex
                        score += 1
                    }
                }
            }

            if (descCol == -1 && fallbackRefCol != -1) {
                descCol = fallbackRefCol
            }

            if (score > bestScore) {
                bestScore = score
                bestHeaderIndex = rowIndex
                if (dateCol != -1) detectedDateCol = dateCol
                if (descCol != -1) detectedDescCol = descCol
                detectedBalanceCol = balCol
                detectedTypeCol = typeCol
                detectedReferenceCol = if (fallbackRefCol != -1 && fallbackRefCol != descCol) {
                    fallbackRefCol
                } else {
                    null
                }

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

        val detectedStatementKind = if (
            sampleRows.any { row ->
                val joined = row.joinToString(" ").lowercase(Locale.ROOT)
                creditCardMarkers.any { marker -> joined.contains(marker) }
            }
        ) {
            StatementKind.CREDIT_CARD
        } else {
            StatementKind.BANK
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
            referenceIndex = detectedReferenceCol,
            amountMode = detectedAmountMode,
            headerRowIndex = bestHeaderIndex,
            delimiter = delimiter,
            dateFormat = detectedDateFormat,
            sheetNames = sheetNames,
            selectedSheetIndex = sheetIndex,
            statementKind = detectedStatementKind,
            detectedFormat = detectedFormat
        )
        return ScoredSheetHeader(
            sheetIndex = sheetIndex,
            score = if (bestScore >= 5) bestScore else -1,
            mapping = mapping,
            sampleRows = sampleRows
        )
    }

    fun parseStatementStream(
        inputStream: InputStream,
        mapping: StatementColumnMapping,
        targetAccountId: Long,
        existingFingerprints: Set<String>
    ): StatementImportPreview {
        return parseStatementSource(
            openStream = { inputStream },
            mapping = mapping,
            targetAccountId = targetAccountId,
            existingFingerprints = existingFingerprints
        )
    }

    fun parseStatementSource(
        openStream: () -> InputStream,
        mapping: StatementColumnMapping,
        targetAccountId: Long,
        existingFingerprints: Set<String>,
        password: String? = null
    ): StatementImportPreview {
        val validRows = mutableListOf<ParsedStatementRow>()
        var totalRows = 0
        var totalInflow = 0.0
        var totalOutflow = 0.0
        var duplicateCount = 0
        var invalidDateCount = 0

        val primaryFormat =
            SimpleDateFormat(mapping.dateFormat, Locale.US).apply { isLenient = false }
        val primaryTwoDigitFormat =
            if (mapping.dateFormat.contains("yyyy")) {
                SimpleDateFormat(mapping.dateFormat.replace("yyyy", "yy"), Locale.US).apply {
                    isLenient = false
                }
            } else {
                null
            }
        val fallbackFormats = buildList {
            if (primaryTwoDigitFormat != null) add(primaryTwoDigitFormat)
            for (pattern in supportedDateFormats) {
                add(SimpleDateFormat(pattern, Locale.US).apply { isLenient = false })
            }
        }
        val displayFormat = SimpleDateFormat("dd MMM yyyy", Locale.US)
        val sha256 = MessageDigest.getInstance("SHA-256")
        val localTimeZone = TimeZone.getDefault()
        var cachedFallbackFormat: SimpleDateFormat? = null
        val reusableDate = Date()

        var pending: PendingStatementRow? = null

        fun flushPending() {
            val row = pending ?: return
            pending = null
            val rawDesc = row.description.trim()
            val extracted = StatementNarrationExtractor.extract(
                rawDescription = rawDesc,
                referenceColumnValue = row.referenceColumnValue
            )
            val cleanDesc = extracted.cleanedDescription
            val extractedRef = extracted.primaryReference
            val amountForHash = if (row.debitAmount > 0.0) row.debitAmount else row.creditAmount
            val fingerprint =
                computeFingerprintWithDayBucket(
                    accountId = targetAccountId,
                    dayBucket = CalendarDayDeduplicator.toEpochDay(row.timestamp, localTimeZone),
                    amount = amountForHash,
                    description = cleanDesc,
                    reference = extractedRef,
                    versionPrefix = "v2",
                    digest = sha256
                )
            val isDuplicate = existingFingerprints.contains(fingerprint)

            if (isDuplicate) {
                duplicateCount++
            } else {
                if (row.creditAmount > 0.0) totalInflow += row.creditAmount
                if (row.debitAmount > 0.0) totalOutflow += row.debitAmount
            }

            validRows.add(
                ParsedStatementRow(
                    timestamp = row.timestamp,
                    formattedDate = row.formattedDate,
                    description = cleanDesc,
                    debitAmount = row.debitAmount,
                    creditAmount = row.creditAmount,
                    balance = row.balance,
                    isDuplicate = isDuplicate,
                    fingerprint = fingerprint,
                    rawDescription = rawDesc,
                    extractedReference = extractedRef,
                    extractedMerchant = extracted.extractedMerchant,
                    paymentRail = extracted.paymentRail,
                    narrationQuality = extracted.narrationQuality
                )
            )
        }

        var rowIndex = -1
        StatementFileSource.forEachRow(
            openStream = openStream,
            sheetIndex = mapping.selectedSheetIndex,
            delimiterHint = mapping.delimiter,
            password = password
        ) { tokens ->
            rowIndex++
            if (rowIndex < mapping.headerRowIndex) return@forEachRow
            if (tokens.isEmpty()) return@forEachRow
            if (isLikelyHeaderRow(tokens, mapping, hasPending = pending != null)) return@forEachRow
            if (isFooterOrSummaryRow(tokens)) return@forEachRow

            val rawDate = tokens.getOrNull(mapping.dateIndex)?.trim().orEmpty()
            val rawDescText = tokens.getOrNull(mapping.descIndex)?.trim().orEmpty()
            val rawRefText = mapping.referenceIndex?.let { tokens.getOrNull(it)?.trim() }
            val rawBalance = mapping.balanceIndex?.let { tokens.getOrNull(it)?.trim() }
            val balanceAmount = rawBalance?.let { parseSignedAmount(it)?.let(::abs) }

            val (debitAmount, creditAmount) = resolveDebitCredit(tokens, mapping)

            // Wrapped continuation row: blank date + zero debit/credit + non-blank description
            if (rawDate.isBlank() && debitAmount <= 0.0 && creditAmount <= 0.0) {
                val currentPending = pending
                if (rawDescText.isNotBlank() && currentPending != null) {
                    currentPending.description = "${currentPending.description} $rawDescText".trim()
                }
                return@forEachRow
            }

            if (debitAmount <= 0.0 && creditAmount <= 0.0) return@forEachRow

            flushPending()
            if (totalRows >= MAX_STATEMENT_ROWS) {
                throw StatementRowLimitExceededException(MAX_STATEMENT_ROWS)
            }
            totalRows++

            val timestamp =
                parseDateTimestampCached(
                    rawDate = rawDate,
                    primaryFormat = primaryFormat,
                    cachedFallbackFormat = cachedFallbackFormat,
                    fallbackFormats = fallbackFormats
                ) { matched ->
                    cachedFallbackFormat = matched
                }
            if (timestamp == null) {
                invalidDateCount++
                return@forEachRow
            }
            reusableDate.time = timestamp
            pending = PendingStatementRow(
                timestamp = timestamp,
                formattedDate = displayFormat.format(reusableDate),
                description = rawDescText,
                referenceColumnValue = rawRefText,
                debitAmount = debitAmount,
                creditAmount = creditAmount,
                balance = balanceAmount
            )
        }

        flushPending()

        return StatementImportPreview(
            totalRows = totalRows,
            validRows = validRows,
            totalInflow = totalInflow,
            totalOutflow = totalOutflow,
            duplicateCount = duplicateCount,
            newRowsCount = validRows.size - duplicateCount,
            invalidDateCount = invalidDateCount
        )
    }

    private fun resolveDebitCredit(
        tokens: List<String>,
        mapping: StatementColumnMapping
    ): Pair<Double, Double> {
        val rawPair = when (mapping.amountMode) {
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
                val isExplicitCr = inlineCrRegex.containsMatchIn(rawAmt)
                val isExplicitDr = inlineDrRegex.containsMatchIn(rawAmt)
                when {
                    isExplicitCr -> 0.0 to abs(signed)
                    isExplicitDr -> abs(signed) to 0.0
                    mapping.statementKind == StatementKind.CREDIT_CARD -> {
                        if (signed < 0.0) 0.0 to abs(signed) else signed to 0.0
                    }

                    else -> {
                        if (signed < 0.0) abs(signed) to 0.0 else 0.0 to signed
                    }
                }
            }

            StatementAmountMode.AMOUNT_WITH_TYPE_COLUMN -> {
                val rawAmt = tokens.getOrNull(mapping.debitIndex)?.trim().orEmpty()
                val amount = parseSignedAmount(rawAmt)?.let(::abs) ?: return 0.0 to 0.0
                val typeToken =
                    mapping.amountTypeIndex?.let { tokens.getOrNull(it)?.trim().orEmpty() }
                        .orEmpty()
                val normalizedType = typeToken
                    .trim { it.isWhitespace() || it == '(' || it == ')' || it == '.' || it == '[' || it == ']' }
                    .uppercase(Locale.ROOT)
                val isCredit = normalizedType == "CR" ||
                        normalizedType == "C" ||
                        normalizedType == "+" ||
                        normalizedType.contains("CREDIT") ||
                        normalizedType.contains("DEPOSIT")
                if (isCredit) 0.0 to amount else amount to 0.0
            }
        }
        return if (mapping.flipSigns) rawPair.second to rawPair.first else rawPair
    }

    private fun isLikelyHeaderRow(
        tokens: List<String>,
        mapping: StatementColumnMapping,
        hasPending: Boolean
    ): Boolean {
        val dateCol = tokens.getOrNull(mapping.dateIndex)?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (dateCol == "date" || dateCol.contains("txn date") || dateCol.contains("tran date") ||
            dateCol.contains("value date") || dateCol.contains("post date") || dateCol.contains("posting date")
        ) {
            return true
        }
        // Explicit amount-column headings (e.g. ",Narration,Debit,Credit") must never be treated as continuation text.
        val hasExplicitAmountHeading = tokens.any { raw ->
            val t = raw.trim().lowercase(Locale.ROOT)
            t == "debit" || t == "credit" || t == "withdrawal" || t == "deposit" ||
                    t == "withdrawals" || t == "deposits" || t == "amount" ||
                    t == "dr" || t == "cr" || t == "debit amount" || t == "credit amount" ||
                    t == "withdrawal amt" || t == "deposit amt" || t == "withdrawal amt." ||
                    t == "deposit amt." || t == "txn amount" || t == "transaction amount"
        }
        if (hasExplicitAmountHeading) {
            val (debit, credit) = resolveDebitCredit(tokens, mapping)
            if (debit == 0.0 && credit == 0.0) {
                val descCol = tokens.getOrNull(mapping.descIndex)?.lowercase(Locale.ROOT).orEmpty()
                if (descCol.contains("particular") || descCol.contains("desc") ||
                    descCol.contains("narration") || descCol.contains("detail") ||
                    descCol.contains("remark") || tokens.count { it.isNotBlank() } >= 2
                ) {
                    return true
                }
            }
        }
        // Preserve wrapped continuation rows with blank date whose narration mentions header words.
        if (hasPending && dateCol.isBlank()) return false
        val (debit, credit) = resolveDebitCredit(tokens, mapping)
        if (debit > 0.0 || credit > 0.0) return false
        val descCol = tokens.getOrNull(mapping.descIndex)?.lowercase(Locale.ROOT).orEmpty()
        return dateCol.contains("date") || descCol.contains("particular") ||
                descCol.contains("desc") || descCol.contains("narration") ||
                descCol.contains("detail") || descCol.contains("remark")
    }

    private fun isFooterOrSummaryRow(tokens: List<String>): Boolean {
        val joined = tokens.joinToString(" ") { it.trim() }.trim().lowercase(Locale.ROOT)
        if (joined.isEmpty()) return true
        if (pageOfRegex.matches(joined)) return true
        val firstNonBlank =
            tokens.firstOrNull { it.isNotBlank() }?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return firstNonBlank == "total" ||
                firstNonBlank.startsWith("total ") ||
                firstNonBlank.startsWith("opening balance") ||
                firstNonBlank.startsWith("closing balance") ||
                firstNonBlank.startsWith("statement summary") ||
                firstNonBlank.startsWith("total amount due") ||
                firstNonBlank.startsWith("minimum amount due") ||
                firstNonBlank.startsWith("min amount due") ||
                firstNonBlank.startsWith("credit limit") ||
                firstNonBlank.startsWith("available credit") ||
                firstNonBlank.startsWith("available cash limit") ||
                firstNonBlank.startsWith("reward points summary") ||
                joined.startsWith("opening balance") ||
                joined.startsWith("closing balance") ||
                joined.startsWith("statement summary")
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

    fun parseCsvLine(line: String, delimiter: Char = ','): List<String> =
        StatementFileSource.parseCsvLine(line, delimiter)

    private val NEWLINE_REGEX = Regex("\\r?\\n")
    private val MULTI_SPACE_REGEX = Regex("\\s{2,}")
    private val DELIMITER_SPLIT_REGEX = Regex("[/|;]+")

    private fun flattenDescription(raw: String): String {
        if (raw.isEmpty()) return ""
        return raw.replace(NEWLINE_REGEX, "")
            .replace("\t", " ")
            .replace("\r", " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }

    /**
     * Normalizes banking descriptions by collapsing wrapped newlines, splitting on common
     * delimiters (`/`, `|`, `;`), stripping purely numeric reference tokens, and joining
     * remaining alphanumeric segments with `-`. Guards against CSV formula injection.
     */
    fun sanitizeDescription(raw: String): String =
        sanitizeFlattenedDescription(flattenDescription(raw))

    private fun sanitizeFlattenedDescription(flattened: String): String {
        if (flattened.isEmpty()) return "Imported Transaction"

        val result = if (DELIMITER_SPLIT_REGEX.containsMatchIn(flattened)) {
            val parts = flattened.split(DELIMITER_SPLIT_REGEX)
                .map { it.trim() }
                .filter { token -> token.isNotEmpty() && !token.all { it.isDigit() } }
            if (parts.isNotEmpty()) parts.joinToString("-") else flattened
        } else {
            flattened
        }

        val firstChar = result[0]
        return if (firstChar == '=' || firstChar == '+' || firstChar == '-' || firstChar == '@') {
            "'$result"
        } else {
            result
        }
    }

    /**
     * Extracts long numeric reference tokens (length >= 6, e.g. UTR or NACH refs) from
     * delimited bank descriptions for exact duplicate matching and audit notes.
     */
    fun extractReferenceTokens(raw: String): String? =
        extractReferenceTokensFromFlattened(flattenDescription(raw))

    private fun extractReferenceTokensFromFlattened(flattened: String): String? {
        if (flattened.isEmpty() || !DELIMITER_SPLIT_REGEX.containsMatchIn(flattened)) return null
        val refs = flattened.split(DELIMITER_SPLIT_REGEX)
            .map { it.trim() }
            .filter { token -> token.length >= 6 && token.all { it.isDigit() } }
            .distinct()
        return if (refs.isEmpty()) null else refs.joinToString(", ")
    }

    private val whitespaceOrNbspRegex = Regex("""[\s\u00A0\u2007\u202F]+""")
    private val currencyPrefixSuffixRegex = Regex("""(?i)(?:inr|rs\.?|usd|eur|gbp|[₹$€£])""")
    private val crDrMarkerRegex = Regex("""(?i)\(?(?:\b|(?<=\d))(?:cr|dr)\.?\)?(?=\s|$|\))""")

    private fun parseSignedAmount(raw: String): Double? {
        if (raw.isEmpty()) return null
        var start = 0
        var end = raw.length
        while (start < end && isAmountWhitespace(raw[start])) start++
        while (end > start && isAmountWhitespace(raw[end - 1])) end--
        if (start >= end) return null

        // Fast path for plain numeric cells (digits, commas, decimal point, leading/trailing +/-)
        var hasComma = false
        var hasDigit = false
        var isSimpleNumeric = true
        for (i in start until end) {
            val c = raw[i]
            when {
                c in '0'..'9' -> hasDigit = true
                c == '.' -> Unit
                c == ',' -> hasComma = true
                (c == '-' || c == '+') && (i == start || i == end - 1) -> Unit
                else -> {
                    isSimpleNumeric = false
                    break
                }
            }
        }
        if (isSimpleNumeric && hasDigit) {
            val slice = if (start == 0 && end == raw.length) raw else raw.substring(start, end)
            var normalized = if (hasComma) slice.replace(",", "") else slice
            if (normalized.endsWith("-") && normalized.length > 1) {
                normalized = "-" + normalized.dropLast(1)
            } else if (normalized.endsWith("+") && normalized.length > 1) {
                normalized = normalized.dropLast(1)
            }
            return normalized.toDoubleOrNull()?.takeIf { it.isFinite() }
        }

        var text = if (start == 0 && end == raw.length) raw else raw.substring(start, end)

        val isParenNegative = text.startsWith("(") && text.endsWith(")")
        if (isParenNegative) {
            text = text.substring(1, text.length - 1)
        }

        var cleaned = text.replace(",", "")
            .replace(currencyPrefixSuffixRegex, "")
            .replace(crDrMarkerRegex, "")
            .replace(whitespaceOrNbspRegex, "")
            .trim()
        if (cleaned.isEmpty()) return null

        if (cleaned.endsWith("-") && cleaned.length > 1) {
            cleaned = "-" + cleaned.dropLast(1)
        } else if (cleaned.endsWith("+") && cleaned.length > 1) {
            cleaned = cleaned.dropLast(1)
        }

        val parsed = cleaned.toDoubleOrNull()?.takeIf { it.isFinite() } ?: return null
        return if (isParenNegative) -abs(parsed) else parsed
    }

    private fun isAmountWhitespace(c: Char): Boolean =
        c.isWhitespace() || c == '\u00A0' || c == '\u2007' || c == '\u202F'

    private fun isValidParsedDate(
        sdf: SimpleDateFormat,
        sample: String,
        parsed: java.util.Date
    ): Boolean {
        if (sdf.toPattern().contains("yyyy")) {
            val cal = Calendar.getInstance(TimeZone.getDefault(), Locale.US).apply { time = parsed }
            if (cal.get(Calendar.YEAR) < 1900) return false
            val yearToken = FOUR_DIGIT_YEAR_REGEX.find(sample)
            if (yearToken == null) return false
        }
        return true
    }

    private fun detectDateFormat(sample: String): String {
        val serial = sample.toDoubleOrNull()
        if (serial != null && serial in EXCEL_SERIAL_MIN..EXCEL_SERIAL_MAX) {
            return "dd/MM/yyyy"
        }
        for (pattern in supportedDateFormats) {
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
                val parsed = sdf.parse(sample) ?: continue
                if (!isValidParsedDate(sdf, sample, parsed)) continue
                return pattern
            } catch (_: Exception) {
            }
        }
        return "dd/MM/yyyy"
    }

    private inline fun parseDateTimestampCached(
        rawDate: String,
        primaryFormat: SimpleDateFormat,
        cachedFallbackFormat: SimpleDateFormat?,
        fallbackFormats: List<SimpleDateFormat>,
        onFallbackMatched: (SimpleDateFormat) -> Unit
    ): Long? {
        if (rawDate.isBlank()) return null
        val firstChar = rawDate[0]
        if (firstChar in '0'..'9') {
            val serial = rawDate.toDoubleOrNull()
            if (serial != null && serial in EXCEL_SERIAL_MIN..EXCEL_SERIAL_MAX) {
                val cal = Calendar.getInstance(TimeZone.getDefault(), Locale.US).apply {
                    clear()
                    set(1899, Calendar.DECEMBER, 30, 0, 0, 0)
                    add(Calendar.DAY_OF_YEAR, serial.toInt())
                }
                return cal.timeInMillis
            }
        }
        try {
            primaryFormat.parse(rawDate)?.takeIf { isValidParsedDate(primaryFormat, rawDate, it) }
                ?.let { return it.time }
        } catch (_: Exception) {
        }
        if (cachedFallbackFormat != null && cachedFallbackFormat !== primaryFormat) {
            try {
                cachedFallbackFormat.parse(rawDate)
                    ?.takeIf { isValidParsedDate(cachedFallbackFormat, rawDate, it) }
                    ?.let { return it.time }
            } catch (_: Exception) {
            }
        }
        for (sdf in fallbackFormats) {
            if (sdf === primaryFormat || sdf === cachedFallbackFormat) continue
            try {
                sdf.parse(rawDate)?.takeIf { isValidParsedDate(sdf, rawDate, it) }?.let {
                    onFallbackMatched(sdf)
                    return it.time
                }
            } catch (_: Exception) {
            }
        }
        return null
    }

    private val HEX_CHARS = "0123456789abcdef".toCharArray()

    private fun toHexLower(bytes: ByteArray): String {
        val chars = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            chars[i * 2] = HEX_CHARS[v ushr 4]
            chars[i * 2 + 1] = HEX_CHARS[v and 0x0F]
        }
        return String(chars)
    }

    fun computeFingerprint(
        accountId: Long,
        timestamp: Long,
        amount: Double,
        description: String,
        reference: String? = null
    ): String {
        val dayBucket = CalendarDayDeduplicator.toEpochDay(timestamp)
        return computeFingerprintWithDayBucket(
            accountId = accountId,
            dayBucket = dayBucket,
            amount = amount,
            description = description,
            reference = reference,
            versionPrefix = "v2"
        )
    }

    /**
     * Legacy UTC-day fingerprint retained for commit-time compatibility with pending staged rows
     * created before day bucketing switched to device-local calendar days.
     */
    fun computeLegacyUtcFingerprint(
        accountId: Long,
        timestamp: Long,
        amount: Double,
        description: String,
        reference: String? = null
    ): String {
        val dayBucket = Math.floorDiv(timestamp, 86_400_000L)
        return computeFingerprintWithDayBucket(
            accountId = accountId,
            dayBucket = dayBucket,
            amount = amount,
            description = description,
            reference = reference,
            versionPrefix = null
        )
    }

    private fun computeFingerprintWithDayBucket(
        accountId: Long,
        dayBucket: Long,
        amount: Double,
        description: String,
        reference: String?,
        versionPrefix: String?,
        digest: MessageDigest? = null
    ): String {
        val refPart = reference?.trim()?.takeIf { it.isNotEmpty() }?.lowercase(Locale.ROOT)
        val amountStr = formatFixed(amount, 2)
        val descNorm = description.trim().lowercase(Locale.ROOT)
        val basePayload = if (refPart != null) {
            "$accountId|$dayBucket|$amountStr|$descNorm|$refPart"
        } else {
            "$accountId|$dayBucket|$amountStr|$descNorm"
        }
        val normalized = if (versionPrefix != null) "$versionPrefix|$basePayload" else basePayload
        val md = digest?.apply { reset() } ?: MessageDigest.getInstance("SHA-256")
        val bytes = md.digest(normalized.toByteArray(Charsets.UTF_8))
        return toHexLower(bytes)
    }
}
