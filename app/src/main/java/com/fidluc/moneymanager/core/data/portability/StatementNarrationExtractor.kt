package com.fidluc.moneymanager.core.data.portability

import com.fidluc.moneymanager.data.database.model.NarrationQuality
import java.util.Locale

data class ExtractedNarration(
    val cleanedDescription: String,
    val paymentRail: String?,
    val extractedMerchant: String?,
    val merchantPattern: String,
    val primaryReference: String?,
    val narrationQuality: NarrationQuality
)

/**
 * Pure Kotlin, brand-neutral structured parser for raw bank and card statement narrations.
 * Extracts payment rail, clean merchant/counterparty, canonical rule key, primary reference/UTR
 * (preferring an explicit Reference column over narration scanning), and narration clarity.
 */
object StatementNarrationExtractor {

    private val newlineRegex = Regex("\\r?\\n")
    private val multiSpaceRegex = Regex("\\s{2,}")
    private val delimiterSplitRegex = Regex("[/|;]+")
    private val tokenSplitRegex = Regex("[/|;,:()\\[\\]\\s\\-]+")
    private val ifscRegex = Regex("^[a-z]{4}0[a-z0-9]{6}$")
    private val maskedCardRegex =
        Regex("^(?:\\d{2,6}[x*]{2,8}\\d{2,4}|[x*]{2,8}\\d{2,6}|\\d{4}[x*]{2,})$")
    private val dateLikeRegex = Regex("^\\d{1,4}[/\\-.]\\d{1,2}[/\\-.]\\d{1,4}$")
    private val prefixPlusDigitsNoiseRegex =
        Regex("^(?:order|ord|inv|invoice|txn|ref|utr|rrn|chq|seq)\\d+$")
    private val taggedRefRegex = Regex(
        """(?i)\b(?:utr|rrn|ref(?:erence)?(?:\s*no\.?)?|txn(?:\s*id)?|chq(?:\s*no\.?)?|cheque(?:\s*no\.?)?)\s*[:/\-#]?\s*([A-Za-z0-9]{6,})"""
    )
    private val nonRefNumericPrefixRegex = Regex(
        """(?i)(?:^|[/|;,:()\[\]\s\-])(?:ph|phone|mob|mobile|tel|call|contact|a/c|ac|acct|account|card|cust|customer)(?:\s*no\.?)?\s*[:/\-#]?\s*$"""
    )

    private val refTrimChars =
        charArrayOf(' ', '\t', '\r', '\n', ':', '#', '-', '.', '/', '|', ';', ',')

    private val junkReferences = setOf(
        "", "-", "--", "0", "na", "n/a", "nil", "null", "none", "cash", "self",
        "online", "upi", "neft", "imps", "rtgs", "pos", "atm", "atw", "dr", "cr",
        "ach", "ecs", "nach", "bbps", "transfer", "paid"
    )

    private val railMappings: List<Pair<String, String>> = listOf(
        "autopay" to "AUTOPAY",
        "auto pay" to "AUTOPAY",
        "bbps" to "BBPS",
        "neft" to "NEFT",
        "rtgs" to "RTGS",
        "imps" to "IMPS",
        "nach" to "NACH",
        "ach" to "ACH",
        "ecs" to "ECS",
        "upi" to "UPI",
        "atw" to "ATM",
        "atm" to "ATM",
        "pos" to "POS",
        "ecom" to "CARD",
        "chq" to "CHQ",
        "cheque" to "CHQ",
        "inb" to "INB",
        "mob" to "MOB"
    )

    private val railBoundaryRegexes: List<Pair<Regex, String>> = railMappings.map { (token, rail) ->
        Regex("""(?i)(?<![a-z0-9])${Regex.escape(token)}(?![a-z0-9])""") to rail
    }

    private val noiseTokens = setOf(
        // Payment rails & channels
        "upi", "neft", "imps", "rtgs", "pos", "atm", "atw", "ach", "ecs", "nach",
        "bbps", "autopay", "inb", "mob", "ecom", "card", "chq", "cheque", "txn",
        "trf", "transfer", "ib", "mb", "web", "app", "net", "netbanking",
        // Direction & transaction type codes
        "dr", "cr", "p2m", "p2a", "p2p", "pay", "payment", "paid", "rev", "reversal",
        "refund", "credit", "debit", "amt", "amount", "no", "num", "ref", "utr",
        "rrn", "id", "to", "from", "by", "for", "via", "at", "on", "the", "of", "and",
        // Honorifics & legal entity suffixes
        "mr", "ms", "mrs", "miss", "shri", "smt", "messrs", "pvt", "ltd", "llp",
        "inc", "corp", "co", "limited", "private",
        // Generic filler words that do not identify a merchant
        "bank", "account", "acct", "ac", "savings", "current", "branch", "wallet",
        "online", "order", "purchase", "remarks", "remark", "na", "nil", "none",
        "misc", "self", "cash", "mandate", "debitcard", "creditcard", "intl", "dom",
        "in", "us", "uk", "eu", "info", "tx", "sent", "received", "recd", "wdl"
    )

    private val genericBankWords = setOf(
        "upi", "payment", "transfer", "debit", "credit", "withdrawal", "deposit", "transaction",
        "charge", "charges", "fee", "fees", "misc", "other", "general", "self"
    )

    fun extract(
        rawDescription: String,
        referenceColumnValue: String? = null
    ): ExtractedNarration {
        val flattened = flatten(rawDescription)
        val cleaned = sanitizeFlattened(flattened)
        val rail = detectPaymentRail(flattened)
        val primaryRef = resolvePrimaryReference(referenceColumnValue, flattened)
        val meaningfulTokens = extractMeaningfulTokens(flattened)
        val merchantPattern = meaningfulTokens.take(3).joinToString(" ")
        val letterCount = merchantPattern.count { it.isLetter() }
        val isGenericOnly = meaningfulTokens.isEmpty() ||
                (meaningfulTokens.size == 1 && meaningfulTokens[0] in genericBankWords)
        val hasClearMerchant = merchantPattern.isNotBlank() && letterCount >= 3 && !isGenericOnly

        val extractedMerchant = if (hasClearMerchant) {
            meaningfulTokens.take(3).joinToString(" ") { token ->
                token.replaceFirstChar { ch -> ch.titlecase(Locale.ROOT) }
            }
        } else {
            null
        }

        val quality = if (hasClearMerchant) NarrationQuality.CLEAR else NarrationQuality.UNCLEAR

        return ExtractedNarration(
            cleanedDescription = cleaned,
            paymentRail = rail,
            extractedMerchant = extractedMerchant,
            merchantPattern = merchantPattern,
            primaryReference = primaryRef,
            narrationQuality = quality
        )
    }

    fun extractMerchantPattern(rawDescription: String): String {
        val flattened = flatten(rawDescription)
        val meaningful = extractMeaningfulTokens(flattened)
        return if (meaningful.isNotEmpty()) {
            meaningful.take(3).joinToString(" ")
        } else {
            ""
        }
    }

    fun detectPaymentRail(rawDescription: String): String? {
        if (rawDescription.isBlank()) return null
        for ((regex, rail) in railBoundaryRegexes) {
            if (regex.containsMatchIn(rawDescription)) {
                return rail
            }
        }
        return null
    }

    /**
     * Resolves a single clean primary reference/UTR:
     * Priority 1: Dedicated Reference/UTR column cell (if non-blank and passes junk filter).
     * Priority 2: Fallback extraction from raw narration (supports space, hyphen, slash, pipe, semicolon).
     */
    fun resolvePrimaryReference(
        columnValue: String?,
        rawNarration: String
    ): String? {
        normalizeReference(columnValue)?.let { return it }
        return extractPrimaryReferenceFromNarration(rawNarration)
    }

    fun normalizeReference(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim(*refTrimChars)
            .replace(multiSpaceRegex, " ")
            .trim()
        if (trimmed.isEmpty()) return null
        val lower = trimmed.lowercase(Locale.ROOT)
        if (lower in junkReferences) return null
        if (trimmed.all { it == '0' || it == '-' || it == '_' || it == '*' || it == 'x' || it == 'X' }) return null
        if (dateLikeRegex.matches(trimmed)) return null
        if (trimmed.contains('@')) return null
        if (maskedCardRegex.matches(lower)) return null

        val digitCount = trimmed.count { it.isDigit() }
        if (trimmed.length < 4 || digitCount == 0) return null
        // Purely numeric 4-digit values are almost always calendar years or short branch/PIN codes.
        if (trimmed.all { it.isDigit() } && trimmed.length < 6) return null
        if (trimmed.contains('.')) return null

        val candidate = if (trimmed.length <= 48) {
            trimmed
        } else {
            trimmed.substringBefore(' ').substringBefore(',').takeIf { it.length in 4..48 }
                ?: return null
        }
        return candidate.uppercase(Locale.ROOT)
    }

    fun extractPrimaryReferenceFromNarration(rawNarration: String): String? {
        if (rawNarration.isBlank()) return null

        // 1. Explicitly tagged references (UTR/RRN/REF/TXN/CHQ)
        for (match in taggedRefRegex.findAll(rawNarration)) {
            val token = match.groupValues.getOrNull(1)
            val normalized = normalizeReference(token)
            if (normalized != null && !ifscRegex.matches(normalized.lowercase(Locale.ROOT))) {
                return normalized
            }
        }

        // 2. Scan delimited/space-separated tokens for alphanumeric bank refs (10..24 chars)
        val hasRailContext = detectPaymentRail(rawNarration) != null
        var numericFallback: String? = null
        for (match in tokenSplitRegex.split(rawNarration).withIndex()) {
            val rawTok = match.value
            val tok = rawTok.trim(*refTrimChars)
            if (tok.isEmpty() || tok.contains('@') || tok.contains('.')) continue
            val lower = tok.lowercase(Locale.ROOT)
            if (ifscRegex.matches(lower) || maskedCardRegex.matches(lower)) continue
            if (lower in junkReferences) continue

            val letters = tok.count { it.isLetter() }
            val digits = tok.count { it.isDigit() }

            if (tok.length in 10..24 && letters >= 1 && digits >= 6 && tok.all { it.isLetterOrDigit() }) {
                normalizeReference(tok)?.let { return it }
            }
            if (numericFallback == null && hasRailContext && tok.length in 6..22 && tok.all { it.isDigit() }) {
                val tokIdx = rawNarration.indexOf(tok)
                val prefix =
                    if (tokIdx > 0) rawNarration.substring(maxOf(0, tokIdx - 20), tokIdx) else ""
                if (!nonRefNumericPrefixRegex.containsMatchIn(prefix)) {
                    numericFallback = normalizeReference(tok)
                }
            }
        }

        return numericFallback
    }

    internal fun flatten(raw: String): String {
        if (raw.isEmpty()) return ""
        return raw.replace(newlineRegex, "")
            .replace("\t", " ")
            .replace("\r", " ")
            .replace(multiSpaceRegex, " ")
            .trim()
    }

    internal fun sanitizeFlattened(flattened: String): String {
        if (flattened.isEmpty()) return "Imported Transaction"
        val result = if (delimiterSplitRegex.containsMatchIn(flattened)) {
            val parts = flattened.split(delimiterSplitRegex)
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

    private fun extractMeaningfulTokens(flattened: String): List<String> {
        if (flattened.isEmpty()) return emptyList()
        val result = ArrayList<String>(4)
        val seen = HashSet<String>(6)

        for (rawTok in tokenSplitRegex.split(flattened)) {
            val cleanedTok = if (rawTok.contains('@')) {
                rawTok.substringBefore('@')
            } else {
                rawTok
            }.trim().lowercase(Locale.ROOT)

            if (cleanedTok.length < 2) continue
            if (cleanedTok in noiseTokens) continue
            if (ifscRegex.matches(cleanedTok)) continue
            if (maskedCardRegex.matches(cleanedTok)) continue
            if (dateLikeRegex.matches(cleanedTok)) continue

            // Strip any stray punctuation inside the token
            val alnum = cleanedTok.filter { it.isLetterOrDigit() }
            if (alnum.length < 2 || alnum in noiseTokens) continue
            if (ifscRegex.matches(alnum) || maskedCardRegex.matches(alnum) || prefixPlusDigitsNoiseRegex.matches(
                    alnum
                )
            ) continue

            val letters = alnum.count { it.isLetter() }
            val digits = alnum.count { it.isDigit() }
            // Skip pure numbers, phone numbers, UTRs, and alphanumeric refs mostly made of digits
            if (letters < 2) continue
            if (digits >= 4 && digits >= letters) continue
            if (alnum.length >= 10 && digits >= 6) continue

            if (seen.add(alnum)) {
                result.add(alnum)
                if (result.size >= 4) break
            }
        }
        return result
    }
}
