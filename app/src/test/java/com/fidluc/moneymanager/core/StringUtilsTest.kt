package com.fidluc.moneymanager.core

import com.fidluc.moneymanager.core.utils.toDisplaySentenceCase
import com.fidluc.moneymanager.core.utils.toFtsQuery
import com.fidluc.moneymanager.core.utils.toSentenceCase
import com.fidluc.moneymanager.core.utils.toStandardizedName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * Unit tests verifying StringUtils sanitization, casing standards,
 * acronym retention, and SQLite FTS query formatting.
 */
class StringUtilsTest {

    @Test
    fun toStandardizedName_standardWords_capitalizesEachWord() {
        assertEquals("Dining Out", "dining out".toStandardizedName())
        assertEquals("Groceries", "groceries".toStandardizedName())
        assertEquals("Cash In Hand", "cash in hand".toStandardizedName())
    }

    @Test
    fun toStandardizedName_allCapsAcronyms_preservesAcronyms() {
        assertEquals("HDFC Bank", "HDFC bank".toStandardizedName())
        assertEquals("GST Payment", "GST payment".toStandardizedName())
        assertEquals("USDT Wallet", "USDT wallet".toStandardizedName())
        assertEquals("TDS Deduction", "TDS deduction".toStandardizedName())
        assertEquals("SBI Salary Account", "SBI salary account".toStandardizedName())
    }

    @Test
    fun toStandardizedName_camelCase_convertsToTitleCase() {
        assertEquals("Iphone 15 Pro", "iPhone 15 pro".toStandardizedName())
        assertEquals("Ebay Order", "eBay order".toStandardizedName())
    }

    @Test
    fun toStandardizedName_extraWhitespace_collapsesAndTrims() {
        assertEquals("Dining Out", "   dining    out   ".toStandardizedName())
        assertEquals("HDFC Salary Account", "   HDFC    salary    account  ".toStandardizedName())
        assertEquals("", "    ".toStandardizedName())
    }

    @Test
    fun toSentenceCase_lowerCaseStart_capitalizesFirstLetterOnly() {
        assertEquals("Dinner with friends", "dinner with friends".toSentenceCase())
        assertEquals("Coffee and cake", "coffee and cake".toSentenceCase())
    }

    @Test
    fun toSentenceCase_preservesInternalAcronymsAndCasing() {
        assertEquals("Paid via HDFC credit card", "paid via HDFC credit card".toSentenceCase())
        assertEquals("Bought gold with 3% GST fee", "bought gold with 3% GST fee".toSentenceCase())
    }

    @Test
    fun toSentenceCase_extraWhitespace_collapsesAndTrims() {
        assertEquals("Monthly salary credit", "   monthly   salary  credit   ".toSentenceCase())
        assertEquals("", "    ".toSentenceCase())
    }

    @Test
    fun toDisplaySentenceCase_alreadyCapitalized_returnsSameInstance() {
        val alreadyCapitalized = "Dinner with friends"
        // Verifies zero-allocation identity check
        assertSame(alreadyCapitalized, alreadyCapitalized.toDisplaySentenceCase())

        val lowerStart = "dinner with friends"
        assertEquals("Dinner with friends", lowerStart.toDisplaySentenceCase())
    }

    @Test
    fun toFtsQuery_stripsSpecialChars_formatsPrefixQuery() {
        assertEquals("coffee* shop*", "co*ffee (shop)".toFtsQuery())
        assertEquals("lunch* dinner*", "lunch-dinner".toFtsQuery())
        assertEquals("starbucks* latte*", "starbucks:latte^".toFtsQuery())
        assertEquals("dmart*", "dmart".toFtsQuery())
    }

    @Test
    fun toFtsQuery_blankOrOnlySpecialChars_returnsEmptyString() {
        assertEquals("", "***".toFtsQuery())
        assertEquals("", "   ()--   ".toFtsQuery())
        assertEquals("", "".toFtsQuery())
    }
}

