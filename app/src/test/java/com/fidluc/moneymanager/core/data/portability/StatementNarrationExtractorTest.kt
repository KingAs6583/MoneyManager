package com.fidluc.moneymanager.core.data.portability

import com.fidluc.moneymanager.data.database.model.NarrationQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StatementNarrationExtractorTest {

    @Test
    fun extract_goldenCorpus_extractsRailMerchantRefAndQuality() {
        data class Sample(
            val raw: String,
            val refCol: String?,
            val expectedRail: String?,
            val expectedMerchantContains: String?,
            val expectedRef: String?,
            val expectedQuality: NarrationQuality
        )

        val corpus = listOf(
            // Slash-delimited UPI with numeric UTR & VPA
            Sample(
                raw = "UPI/SWIGGY/412345678901/Order/swiggy@icici",
                refCol = null,
                expectedRail = "UPI",
                expectedMerchantContains = "Swiggy",
                expectedRef = "412345678901",
                expectedQuality = NarrationQuality.CLEAR
            ),
            // Dedicated Ref column overrides narration scanning
            Sample(
                raw = "UPI/P2M/999888777666/CORNER BAKERY",
                refCol = "UTR202612019999",
                expectedRail = "UPI",
                expectedMerchantContains = "Corner Bakery",
                expectedRef = "UTR202612019999",
                expectedQuality = NarrationQuality.CLEAR
            ),
            // Junk ref column cell falls back to narration UTR
            Sample(
                raw = "IMPS 412398765432 ACME FOODS",
                refCol = "000000000000",
                expectedRail = "IMPS",
                expectedMerchantContains = "Acme Foods",
                expectedRef = "412398765432",
                expectedQuality = NarrationQuality.CLEAR
            ),
            Sample(
                raw = "NEFT CR SBIN0001234 MR RAHUL SHARMA SALARY",
                refCol = "NA",
                expectedRail = "NEFT",
                expectedMerchantContains = "Rahul Sharma",
                expectedRef = null,
                expectedQuality = NarrationQuality.CLEAR
            ),
            // Space-delimited POS with masked card number
            Sample(
                raw = "POS 4321XX9981 STARBUCKS MUMBAI",
                refCol = null,
                expectedRail = "POS",
                expectedMerchantContains = "Starbucks",
                expectedRef = null,
                expectedQuality = NarrationQuality.CLEAR
            ),
            // Alphanumeric UTR without slashes
            Sample(
                raw = "NEFT HDFCN24123456789 GREEN GROCERS LTD",
                refCol = null,
                expectedRail = "NEFT",
                expectedMerchantContains = "Green Grocers",
                expectedRef = "HDFCN24123456789",
                expectedQuality = NarrationQuality.CLEAR
            ),
            // Tagged ref after UTR label
            Sample(
                raw = "CITY ELECTRICITY BILL UTR: SBINR52026120198",
                refCol = "-",
                expectedRail = null,
                expectedMerchantContains = "City Electricity",
                expectedRef = "SBINR52026120198",
                expectedQuality = NarrationQuality.CLEAR
            ),
            // ATM withdrawal
            Sample(
                raw = "ATW-CITY BANK ATM-MUMBAI-123456",
                refCol = null,
                expectedRail = "ATM",
                expectedMerchantContains = "City",
                expectedRef = "123456",
                expectedQuality = NarrationQuality.CLEAR
            ),
            // Pipe-delimited NACH mandate
            Sample(
                raw = "NACH|DR|887766554433|HOME LOAN EMI",
                refCol = null,
                expectedRail = "NACH",
                expectedMerchantContains = "Home Loan",
                expectedRef = "887766554433",
                expectedQuality = NarrationQuality.CLEAR
            ),
            // Cryptic / unclear narrations
            Sample(
                raw = "UPI/412398765432",
                refCol = null,
                expectedRail = "UPI",
                expectedMerchantContains = null,
                expectedRef = "412398765432",
                expectedQuality = NarrationQuality.UNCLEAR
            ),
            Sample(
                raw = "UPI/9876543210@ybl/445566778899",
                refCol = null,
                expectedRail = "UPI",
                expectedMerchantContains = null,
                expectedRef = "445566778899",
                expectedQuality = NarrationQuality.UNCLEAR
            ),
            Sample(
                raw = "POS 4321XX9981 000000",
                refCol = "NIL",
                expectedRail = "POS",
                expectedMerchantContains = null,
                expectedRef = null,
                expectedQuality = NarrationQuality.UNCLEAR
            ),
            Sample(
                raw = "TRANSFER",
                refCol = "CASH",
                expectedRail = null,
                expectedMerchantContains = null,
                expectedRef = null,
                expectedQuality = NarrationQuality.UNCLEAR
            )
        )

        for (sample in corpus) {
            val result = StatementNarrationExtractor.extract(sample.raw, sample.refCol)
            assertEquals(
                "Rail mismatch for '${sample.raw}'",
                sample.expectedRail,
                result.paymentRail
            )
            assertEquals(
                "Ref mismatch for '${sample.raw}'",
                sample.expectedRef,
                result.primaryReference
            )
            assertEquals(
                "Quality mismatch for '${sample.raw}'",
                sample.expectedQuality,
                result.narrationQuality
            )
            if (sample.expectedMerchantContains == null) {
                assertNull("Expected null merchant for '${sample.raw}'", result.extractedMerchant)
            } else {
                assertNotNull(
                    "Expected non-null merchant for '${sample.raw}'",
                    result.extractedMerchant
                )
                assertTrue(
                    "Expected merchant '${result.extractedMerchant}' to contain '${sample.expectedMerchantContains}' for '${sample.raw}'",
                    result.extractedMerchant!!.contains(
                        sample.expectedMerchantContains,
                        ignoreCase = true
                    )
                )
            }
        }
    }

    @Test
    fun normalizeReference_rejectsJunkAndDatesAndShortNumbers() {
        listOf(
            "",
            "   ",
            "-",
            "--",
            "0",
            "000000000000",
            "NA",
            "N/A",
            "NIL",
            "NULL",
            "CASH",
            "2026",
            "12/04/2026",
            "user@bank",
            "4321XX9981",
            "12.50"
        )
            .forEach { junk ->
                assertNull(
                    "Expected junk '$junk' to be rejected",
                    StatementNarrationExtractor.normalizeReference(junk)
                )
            }
        assertEquals("000123", StatementNarrationExtractor.normalizeReference("000123"))
        assertEquals(
            "HDFCN24123456789",
            StatementNarrationExtractor.normalizeReference("  hdfcn24123456789  ")
        )
    }

    @Test
    fun extract_stripsOrderInvTxnDigits_butKeepsShopNamesWithShortDigits() {
        val withOrder = StatementNarrationExtractor.extract("UPI/SWIGGY/9988/ORDER123/INV456")
        assertEquals("Swiggy", withOrder.extractedMerchant)

        val shopName = StatementNarrationExtractor.extract("UPI/PAY1 MART/412345678901")
        assertEquals("Pay1 Mart", shopName.extractedMerchant)

        val no1Name = StatementNarrationExtractor.extract("POS NO1 BAKERY")
        assertEquals("No1 Bakery", no1Name.extractedMerchant)
    }

    @Test
    fun extract_taggedReference_keepsUpTo48Chars_andRejectsOver48Chars() {
        val thirtyTwoCharRef = "AB123456789012345678901234567890"
        val resValid = StatementNarrationExtractor.extract("UTR:$thirtyTwoCharRef SHOP")
        assertEquals(thirtyTwoCharRef, resValid.primaryReference)

        val fiftyCharRef = "AB" + "1".repeat(48)
        val resTooLong = StatementNarrationExtractor.extract("UTR:$fiftyCharRef SHOP")
        assertNull(resTooLong.primaryReference)
    }

    @Test
    fun extract_numericFallback_requiresRailContext_andExcludesPhoneOrAccountNumbers() {
        // No rail context -> untagged numeric token should NOT become primaryReference
        val noRail = StatementNarrationExtractor.extract("CORNER STORE 9876543210")
        assertNull(noRail.primaryReference)

        // With rail context, phone/mobile/account/card/customer prefixes are excluded
        assertNull(
            StatementNarrationExtractor.extract("UPI/CORNER STORE PH 9876543210").primaryReference
        )
        assertNull(
            StatementNarrationExtractor.extract("NEFT TRANSFER AC 123456789012").primaryReference
        )
        assertNull(
            StatementNarrationExtractor.extract("POS PURCHASE CARD 456789012345").primaryReference
        )

        // With rail context and non-excluded prefix, UTR/RRN digits ARE captured
        assertEquals(
            "412345678901",
            StatementNarrationExtractor.extract("UPI/CORNER STORE/412345678901").primaryReference
        )
    }
}
