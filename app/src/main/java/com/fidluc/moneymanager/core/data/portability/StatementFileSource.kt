package com.fidluc.moneymanager.core.data.portability

import com.fidluc.pdftablestream.EncryptedPdfException
import com.fidluc.pdftablestream.ParserConfig
import com.fidluc.pdftablestream.PdfTableStream
import com.fidluc.sheetstream.SheetStream
import com.fidluc.sheetstream.read
import java.io.BufferedInputStream
import java.io.InputStream
import java.util.Locale

/**
 * Thrown when an input spreadsheet or PDF is encrypted/password-protected.
 */
class EncryptedStatementFileException(
    message: String = "This file is password-protected. Please unlock it or export an unencrypted PDF, Excel, or CSV file."
) : Exception(message)

enum class StatementFileFormat {
    CSV,
    SPREADSHEET,
    PDF
}

data class SheetSample(
    val sheetIndex: Int,
    val sheetName: String,
    val sampleRows: List<List<String>>
)

data class FileInspectionResult(
    val format: StatementFileFormat,
    val sheetNames: List<String> = emptyList(),
    val sheetSamples: List<SheetSample> = emptyList(),
    val delimiter: Char = ','
)

/**
 * Unified, magic-byte-sniffing streaming row source for CSV/TSV, Excel (.xls/.xlsx/HTML/XML),
 * and digital PDF (.pdf) statements.
 *
 * Uses O(1) streaming readers (`SheetStream` and `PdfTableStream`) and never loads whole files into memory.
 */
object StatementFileSource {

    private const val HEADER_SNIFF_BYTES = 64
    private const val MAX_SAMPLE_ROWS = 40
    private const val MAX_MULTILINE_CSV_LINES = 32
    private val candidateDelimiters = charArrayOf(',', ';', '\t')

    fun detectFormat(buffered: BufferedInputStream): StatementFileFormat {
        buffered.mark(HEADER_SNIFF_BYTES)
        val header = ByteArray(HEADER_SNIFF_BYTES)
        val readCount = buffered.read(header).coerceAtLeast(0)
        buffered.reset()

        if (readCount >= 4) {
            // PDF: %PDF
            if (header[0] == 0x25.toByte() &&
                header[1] == 0x50.toByte() &&
                header[2] == 0x44.toByte() &&
                header[3] == 0x46.toByte()
            ) {
                return StatementFileFormat.PDF
            }
            // XLSX / ZIP: PK\x03\x04
            if (header[0] == 0x50.toByte() &&
                header[1] == 0x4B.toByte() &&
                header[2] == 0x03.toByte() &&
                header[3] == 0x04.toByte()
            ) {
                return StatementFileFormat.SPREADSHEET
            }
            // BIFF8 OLE2 (.xls): D0 CF 11 E0 A1 B1 1A E1
            if (readCount >= 8 &&
                header[0] == 0xD0.toByte() &&
                header[1] == 0xCF.toByte() &&
                header[2] == 0x11.toByte() &&
                header[3] == 0xE0.toByte() &&
                header[4] == 0xA1.toByte() &&
                header[5] == 0xB1.toByte() &&
                header[6] == 0x1A.toByte() &&
                header[7] == 0xE1.toByte()
            ) {
                return StatementFileFormat.SPREADSHEET
            }
        }

        val textHead = String(header, 0, readCount, Charsets.UTF_8)
            .removePrefix("\uFEFF")
            .trimStart()
            .lowercase(Locale.ROOT)
        if (textHead.startsWith("<html") ||
            textHead.startsWith("<!doctype") ||
            textHead.startsWith("<table") ||
            textHead.startsWith("<?xml")
        ) {
            return StatementFileFormat.SPREADSHEET
        }

        return StatementFileFormat.CSV
    }

    fun inspectFile(
        openStream: () -> InputStream,
        password: String? = null
    ): FileInspectionResult {
        return openStream().use { raw ->
            val buffered = BufferedInputStream(raw, 8192)
            val format = detectFormat(buffered)
            when (format) {
                StatementFileFormat.SPREADSHEET -> inspectSpreadsheet(buffered)
                StatementFileFormat.PDF -> inspectPdf(buffered, password)
                StatementFileFormat.CSV -> inspectCsv(buffered)
            }
        }
    }

    fun readAllRows(
        openStream: () -> InputStream,
        sheetIndex: Int = 0,
        delimiterHint: Char? = null
    ): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        forEachRow(openStream, sheetIndex, delimiterHint) { row ->
            rows.add(row)
        }
        return rows
    }

    fun forEachRow(
        openStream: () -> InputStream,
        sheetIndex: Int = 0,
        delimiterHint: Char? = null,
        password: String? = null,
        onRow: (List<String>) -> Unit
    ) {
        openStream().use { raw ->
            val buffered = BufferedInputStream(raw, 8192)
            when (detectFormat(buffered)) {
                StatementFileFormat.SPREADSHEET -> {
                    try {
                        SheetStream.read(buffered) {
                            val targetIdx =
                                sheetIndex.coerceIn(0, (sheetNames.size - 1).coerceAtLeast(0))
                            if (sheetNames.isNotEmpty()) {
                                sheet(targetIdx) {
                                    forEachRow { record ->
                                        val cells = record.toList().map { it.orEmpty() }
                                        if (cells.any { it.isNotBlank() }) {
                                            onRow(cells)
                                        }
                                    }
                                }
                            }
                        }
                    } catch (e: EncryptedStatementFileException) {
                        throw e
                    } catch (e: Exception) {
                        if (looksEncryptedError(e)) throw EncryptedStatementFileException()
                        throw e
                    }
                }

                StatementFileFormat.PDF -> {
                    try {
                        var emittedHeader = false
                        PdfTableStream.read(
                            inputStream = buffered,
                            config = ParserConfig(password = password),
                            ocrFallback = null
                        ) { table ->
                            val hasNonBlankHeader = table.headers.any { it.isNotBlank() }
                            if (hasNonBlankHeader && !BankStatementParser.isStatementTableHeader(
                                    table.headers
                                )
                            ) {
                                return@read
                            }
                            if (!emittedHeader && hasNonBlankHeader) {
                                onRow(table.headers)
                                emittedHeader = true
                            }
                            var headerConfirmed = hasNonBlankHeader || emittedHeader
                            val bufferedRows =
                                if (!headerConfirmed) ArrayList<List<String>>(3) else null
                            table.forEachRow { row ->
                                if (row.rawCells.none { it.isNotBlank() }) return@forEachRow
                                if (!headerConfirmed && bufferedRows != null) {
                                    bufferedRows.add(row.rawCells)
                                    if (BankStatementParser.isStatementTableHeader(row.rawCells)) {
                                        headerConfirmed = true
                                        emittedHeader = true
                                        bufferedRows.forEach(onRow)
                                        bufferedRows.clear()
                                    } else if (bufferedRows.size >= 3) {
                                        bufferedRows.clear()
                                    }
                                } else {
                                    onRow(row.rawCells)
                                }
                            }
                        }
                    } catch (e: EncryptedPdfException) {
                        throw EncryptedStatementFileException()
                    } catch (e: Exception) {
                        if (looksEncryptedError(e)) throw EncryptedStatementFileException()
                        throw e
                    }
                }

                StatementFileFormat.CSV -> {
                    val lines = mutableListOf<String>()
                    var detectedDelimiter = delimiterHint
                    val recordBuilder = StringBuilder()
                    var recordLineCount = 0

                    fun flushRecord(logicalLine: String) {
                        if (logicalLine.isBlank()) return
                        if (detectedDelimiter == null) {
                            lines.add(logicalLine)
                            if (lines.size >= 15) {
                                val delim = detectDelimiter(lines)
                                detectedDelimiter = delim
                                for (l in lines) {
                                    val cells = parseCsvLine(l, delim)
                                    if (cells.isNotEmpty()) onRow(cells)
                                }
                                lines.clear()
                            }
                        } else {
                            val delim = detectedDelimiter ?: return
                            val cells = parseCsvLine(logicalLine, delim)
                            if (cells.isNotEmpty()) onRow(cells)
                        }
                    }

                    buffered.bufferedReader(Charsets.UTF_8).useLines { seq ->
                        var inQuotes = false
                        val candidateInQuotes = BooleanArray(candidateDelimiters.size)
                        for (rawLine in seq) {
                            val cleaned = rawLine.removePrefix("\uFEFF")
                            if (recordLineCount == 0 && cleaned.isBlank()) continue
                            if (recordLineCount > 0) recordBuilder.append('\n')
                            recordBuilder.append(cleaned)
                            recordLineCount++
                            val knownDelimiter = detectedDelimiter
                            inQuotes = if (knownDelimiter != null) {
                                advanceCsvQuoteState(
                                    line = cleaned,
                                    startInQuotes = inQuotes,
                                    delimiter = knownDelimiter
                                )
                            } else {
                                var anyOpen = false
                                for (idx in candidateDelimiters.indices) {
                                    val open = advanceCsvQuoteState(
                                        line = cleaned,
                                        startInQuotes = candidateInQuotes[idx],
                                        delimiter = candidateDelimiters[idx]
                                    )
                                    candidateInQuotes[idx] = open
                                    if (open) anyOpen = true
                                }
                                if (!anyOpen) {
                                    false
                                } else {
                                    val bestDelim = resolveOpenQuoteDelimiter(
                                        closedLines = lines,
                                        candidateInQuotes = candidateInQuotes,
                                        currentLogicalLine = recordBuilder.toString()
                                    )
                                    val bestIdx =
                                        bestDelim?.let { candidateDelimiters.indexOf(it) } ?: -1
                                    if (bestIdx >= 0) candidateInQuotes[bestIdx] else anyOpen
                                }
                            }
                            if (inQuotes && recordLineCount >= MAX_MULTILINE_CSV_LINES) {
                                throw IllegalArgumentException(
                                    "CSV contains an unclosed or overly long quoted field (exceeds $MAX_MULTILINE_CSV_LINES lines)."
                                )
                            }
                            if (!inQuotes) {
                                flushRecord(recordBuilder.toString())
                                recordBuilder.clear()
                                recordLineCount = 0
                                candidateInQuotes.fill(false)
                            }
                        }
                        if (inQuotes) {
                            throw IllegalArgumentException(
                                "CSV contains an unclosed quoted field at end of file."
                            )
                        }
                    }
                    if (recordLineCount > 0) {
                        flushRecord(recordBuilder.toString())
                    }
                    if (lines.isNotEmpty()) {
                        val delim = detectedDelimiter ?: detectDelimiter(lines)
                        for (l in lines) {
                            val cells = parseCsvLine(l, delim)
                            if (cells.isNotEmpty()) onRow(cells)
                        }
                    }
                }
            }
        }
    }

    private fun inspectSpreadsheet(buffered: BufferedInputStream): FileInspectionResult {
        val samples = mutableListOf<SheetSample>()
        var names: List<String> = emptyList()
        try {
            SheetStream.read(buffered) {
                names = sheetNames
                sheetNames.forEachIndexed { idx, name ->
                    val rows = ArrayList<List<String>>(MAX_SAMPLE_ROWS)
                    sheet(idx) {
                        forEachRow { record ->
                            if (rows.size < MAX_SAMPLE_ROWS) {
                                val cells = record.toList().map { it.orEmpty() }
                                if (cells.any { it.isNotBlank() }) {
                                    rows.add(cells)
                                }
                            }
                        }
                    }
                    samples.add(SheetSample(sheetIndex = idx, sheetName = name, sampleRows = rows))
                }
            }
        } catch (e: Exception) {
            if (looksEncryptedError(e)) throw EncryptedStatementFileException()
            throw e
        }
        return FileInspectionResult(
            format = StatementFileFormat.SPREADSHEET,
            sheetNames = names,
            sheetSamples = samples
        )
    }

    private fun inspectPdf(
        buffered: BufferedInputStream,
        password: String? = null
    ): FileInspectionResult {
        val rows = ArrayList<List<String>>(MAX_SAMPLE_ROWS)
        var emittedHeader = false
        try {
            PdfTableStream.read(
                inputStream = buffered,
                config = ParserConfig(password = password),
                ocrFallback = null
            ) { table ->
                val hasNonBlankHeader = table.headers.any { it.isNotBlank() }
                if (hasNonBlankHeader && !BankStatementParser.isStatementTableHeader(table.headers)) {
                    return@read
                }
                if (!emittedHeader && hasNonBlankHeader) {
                    if (rows.size < MAX_SAMPLE_ROWS) {
                        rows.add(table.headers)
                    }
                    emittedHeader = true
                }
                var headerConfirmed = hasNonBlankHeader || emittedHeader
                val bufferedRows = if (!headerConfirmed) ArrayList<List<String>>(3) else null
                table.forEachRow { row ->
                    if (rows.size >= MAX_SAMPLE_ROWS || row.rawCells.none { it.isNotBlank() }) return@forEachRow
                    if (!headerConfirmed && bufferedRows != null) {
                        bufferedRows.add(row.rawCells)
                        if (BankStatementParser.isStatementTableHeader(row.rawCells)) {
                            headerConfirmed = true
                            emittedHeader = true
                            bufferedRows.forEach { if (rows.size < MAX_SAMPLE_ROWS) rows.add(it) }
                            bufferedRows.clear()
                        } else if (bufferedRows.size >= 3) {
                            bufferedRows.clear()
                        }
                    } else {
                        rows.add(row.rawCells)
                    }
                }
            }
        } catch (_: EncryptedPdfException) {
            throw EncryptedStatementFileException()
        } catch (e: Exception) {
            if (looksEncryptedError(e)) throw EncryptedStatementFileException()
            throw e
        }
        return FileInspectionResult(
            format = StatementFileFormat.PDF,
            sheetNames = emptyList(),
            sheetSamples = listOf(SheetSample(sheetIndex = 0, sheetName = "PDF", sampleRows = rows))
        )
    }

    private fun inspectCsv(buffered: BufferedInputStream): FileInspectionResult {
        val rawLines = ArrayList<String>(MAX_SAMPLE_ROWS)
        buffered.bufferedReader(Charsets.UTF_8).useLines { seq ->
            val iterator = seq.iterator()
            var isFirstLine = true
            while (iterator.hasNext() && rawLines.size < MAX_SAMPLE_ROWS) {
                var physicalLine = iterator.next()
                if (isFirstLine) {
                    physicalLine = physicalLine.removePrefix("\uFEFF")
                    isFirstLine = false
                }
                if (physicalLine.isBlank()) continue
                var logicalLine = physicalLine
                var joinedLines = 1
                val candidateInQuotes = BooleanArray(candidateDelimiters.size)
                var inQuotes = run {
                    var anyOpen = false
                    for (idx in candidateDelimiters.indices) {
                        val open = advanceCsvQuoteState(
                            line = physicalLine,
                            startInQuotes = false,
                            delimiter = candidateDelimiters[idx]
                        )
                        candidateInQuotes[idx] = open
                        if (open) anyOpen = true
                    }
                    if (!anyOpen) {
                        false
                    } else {
                        val bestDelim = resolveOpenQuoteDelimiter(
                            closedLines = rawLines,
                            candidateInQuotes = candidateInQuotes,
                            currentLogicalLine = logicalLine
                        )
                        val bestIdx = bestDelim?.let { candidateDelimiters.indexOf(it) } ?: -1
                        if (bestIdx >= 0) candidateInQuotes[bestIdx] else anyOpen
                    }
                }
                while (inQuotes) {
                    if (joinedLines >= MAX_MULTILINE_CSV_LINES) {
                        throw IllegalArgumentException(
                            "CSV contains an unclosed or overly long quoted field (exceeds $MAX_MULTILINE_CSV_LINES lines)."
                        )
                    }
                    if (!iterator.hasNext()) {
                        throw IllegalArgumentException(
                            "CSV contains an unclosed quoted field at end of file."
                        )
                    }
                    val nextLine = iterator.next()
                    logicalLine = "$logicalLine\n$nextLine"
                    joinedLines++
                    var anyOpen = false
                    for (idx in candidateDelimiters.indices) {
                        val open = advanceCsvQuoteState(
                            line = nextLine,
                            startInQuotes = candidateInQuotes[idx],
                            delimiter = candidateDelimiters[idx]
                        )
                        candidateInQuotes[idx] = open
                        if (open) anyOpen = true
                    }
                    inQuotes = if (!anyOpen) {
                        false
                    } else {
                        val bestDelim = resolveOpenQuoteDelimiter(
                            closedLines = rawLines,
                            candidateInQuotes = candidateInQuotes,
                            currentLogicalLine = logicalLine
                        )
                        val bestIdx = bestDelim?.let { candidateDelimiters.indexOf(it) } ?: -1
                        if (bestIdx >= 0) candidateInQuotes[bestIdx] else anyOpen
                    }
                }
                if (logicalLine.isNotBlank()) {
                    rawLines.add(logicalLine)
                }
            }
        }
        if (rawLines.isEmpty()) {
            return FileInspectionResult(format = StatementFileFormat.CSV)
        }
        val delimiter = detectDelimiter(rawLines)
        val rows = rawLines.map { parseCsvLine(it, delimiter) }.filter { it.isNotEmpty() }
        return FileInspectionResult(
            format = StatementFileFormat.CSV,
            sheetSamples = listOf(
                SheetSample(
                    sheetIndex = 0,
                    sheetName = "CSV",
                    sampleRows = rows
                )
            ),
            delimiter = delimiter
        )
    }

    private fun looksEncryptedError(e: Throwable): Boolean {
        val msg = e.message?.lowercase(Locale.ROOT).orEmpty()
        return msg.contains("encrypt") || msg.contains("password") || msg.contains("protected")
    }

    internal fun advanceCsvQuoteState(
        line: CharSequence,
        startInQuotes: Boolean,
        delimiter: Char?
    ): Boolean {
        var inQuotes = startInQuotes
        var atFieldStart = !startInQuotes
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            val isDelimiter = if (delimiter != null) {
                ch == delimiter
            } else {
                ch == ',' || ch == ';' || ch == '\t'
            }
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < line.length && line[i + 1] == '"') {
                        i++
                    } else {
                        inQuotes = false
                    }
                }
            } else {
                when {
                    isDelimiter -> atFieldStart = true
                    ch == '"' && atFieldStart -> {
                        inQuotes = true
                        atFieldStart = false
                    }

                    ch == ' ' && atFieldStart -> {
                        // Stay at field start for leading whitespace before an opening quote.
                    }

                    else -> atFieldStart = false
                }
            }
            i++
        }
        return inQuotes
    }

    internal fun hasOddQuoteCount(text: CharSequence): Boolean {
        var quotes = 0
        for (i in text.indices) {
            if (text[i] == '"') quotes++
        }
        return (quotes and 1) == 1
    }

    private fun resolveOpenQuoteDelimiter(
        closedLines: List<String>,
        candidateInQuotes: BooleanArray,
        currentLogicalLine: String? = null
    ): Char? {
        val sample = if (closedLines.isNotEmpty()) {
            closedLines.take(15)
        } else if (!currentLogicalLine.isNullOrBlank()) {
            listOf(currentLogicalLine)
        } else {
            return null
        }
        var bestScore = 0
        var bestDelim: Char? = null
        var bestIsOpen = false
        for (idx in candidateDelimiters.indices) {
            val delim = candidateDelimiters[idx]
            val score = sample.sumOf { line ->
                val count = parseCsvLine(line, delim).size
                if (count > 1) count else 0
            }
            val isOpen = candidateInQuotes.getOrNull(idx) == true
            if (score > bestScore || (score == bestScore && score > 0 && isOpen && !bestIsOpen)) {
                bestScore = score
                bestDelim = delim
                bestIsOpen = isOpen
            }
        }
        return if (bestScore > 0) bestDelim else null
    }

    internal fun detectDelimiter(sampleLines: List<String>): Char {
        return resolveOpenQuoteDelimiter(sampleLines, BooleanArray(candidateDelimiters.size)) ?: ','
    }

    internal fun parseCsvLine(line: String, delimiter: Char): List<String> {
        val result = ArrayList<String>()
        val current = StringBuilder()
        var inQuotes = false
        var atFieldStart = true
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    current.append(ch)
                }
            } else {
                when {
                    ch == delimiter -> {
                        result.add(current.toString().trim())
                        current.clear()
                        atFieldStart = true
                    }

                    ch == '"' && atFieldStart -> {
                        inQuotes = true
                        atFieldStart = false
                    }

                    ch == ' ' && atFieldStart -> {
                        current.append(ch)
                    }

                    else -> {
                        current.append(ch)
                        atFieldStart = false
                    }
                }
            }
            i++
        }
        result.add(current.toString().trim())
        return result
    }
}
