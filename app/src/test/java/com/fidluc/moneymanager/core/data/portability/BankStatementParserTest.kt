package com.fidluc.moneymanager.core.data.portability

import com.fidluc.sheetstream.SheetStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class BankStatementParserTest {

    @Test
    fun detectAndParse_withBankMetadataPreambleAndSplitCols_skipsPreamble() {
        val csv = """
            Account Name: John Doe
            Account Number: 1234567890
            Statement Period: 01/11/2026 to 30/11/2026
            Txn Date,Narration,Withdrawal Amt,Deposit Amt,Closing Balance
            05/11/2026,SWIGGY ORDER,450.00,,10550.00
            06/11/2026,SALARY CREDIT,,50000.00,60550.00
        """.trimIndent()

        val (mapping, _) = BankStatementParser.detectHeaderMapping(
            ByteArrayInputStream(csv.toByteArray(Charsets.UTF_8))
        )
        assertEquals(3, mapping.headerRowIndex)
        assertEquals(StatementAmountMode.SPLIT_DEBIT_CREDIT, mapping.amountMode)

        val preview = BankStatementParser.parseStatementStream(
            inputStream = ByteArrayInputStream(csv.toByteArray(Charsets.UTF_8)),
            mapping = mapping,
            targetAccountId = 1L,
            existingFingerprints = emptySet()
        )
        assertEquals(2, preview.newRowsCount)
        assertEquals(450.0, preview.totalOutflow, 0.01)
        assertEquals(50000.0, preview.totalInflow, 0.01)
    }

    @Test
    fun detectAndParse_semicolonAndSingleSignedAmount_parsesDebitAndCredit() {
        val csv =
            "\uFEFFDate;Description;Amount\n2026-11-10;UBER RIDE;-280.50\n2026-11-11;REFUND;+120.00"
        val (mapping, _) = BankStatementParser.detectHeaderMapping(
            ByteArrayInputStream(csv.toByteArray(Charsets.UTF_8))
        )
        assertEquals(';', mapping.delimiter)
        assertEquals(StatementAmountMode.SINGLE_SIGNED_AMOUNT, mapping.amountMode)

        val preview = BankStatementParser.parseStatementStream(
            inputStream = ByteArrayInputStream(csv.toByteArray(Charsets.UTF_8)),
            mapping = mapping,
            targetAccountId = 1L,
            existingFingerprints = emptySet()
        )
        assertEquals(2, preview.newRowsCount)
        assertEquals(280.50, preview.totalOutflow, 0.01)
        assertEquals(120.00, preview.totalInflow, 0.01)
    }

    @Test
    fun detectAndParse_amountWithDrCrTypeColumn_parsesCorrectly() {
        val csv = """
            Date,Details,Amount,Dr/Cr
            12/11/2026,AMAZON PAY,"INR 1,499.00",DR
            13/11/2026,DIVIDEND CREDIT,INR 500.00,CR
        """.trimIndent()

        val (mapping, _) = BankStatementParser.detectHeaderMapping(
            ByteArrayInputStream(csv.toByteArray(Charsets.UTF_8))
        )
        assertEquals(StatementAmountMode.AMOUNT_WITH_TYPE_COLUMN, mapping.amountMode)

        val preview = BankStatementParser.parseStatementStream(
            inputStream = ByteArrayInputStream(csv.toByteArray(Charsets.UTF_8)),
            mapping = mapping,
            targetAccountId = 1L,
            existingFingerprints = emptySet()
        )
        assertEquals(2, preview.newRowsCount)
        assertEquals(1499.0, preview.totalOutflow, 0.01)
        assertEquals(500.0, preview.totalInflow, 0.01)
    }

    @Test
    fun parseStatementSource_wrappedContinuationRepeatedHeaderAndFooters_cleansAndMergesBeforeHash() {
        val csv = """
            Txn Date,Particulars,Withdrawal Amt,Deposit Amt,Balance
            10/11/2026,UPI/SWIGGY/12345,350.00,,10000.00
            ,ORDER ID 998877,,,
            Page 1 of 2,,,,
            Txn Date,Particulars,Withdrawal Amt,Deposit Amt,Balance
            11/11/2026,SALARY CREDIT,,25000.00,35000.00
            Total,350.00,25000.00,,
            Closing Balance,,,,35000.00
        """.trimIndent()

        val bytes = csv.toByteArray(Charsets.UTF_8)
        val (mapping, _) = BankStatementParser.detectHeaderMapping({ ByteArrayInputStream(bytes) })
        val preview = BankStatementParser.parseStatementSource(
            openStream = { ByteArrayInputStream(bytes) },
            mapping = mapping,
            targetAccountId = 1L,
            existingFingerprints = emptySet()
        )
        assertEquals(2, preview.validRows.size)
        assertEquals("UPI-SWIGGY-12345 ORDER ID 998877", preview.validRows[0].description)
        assertEquals("UPI/SWIGGY/12345 ORDER ID 998877", preview.validRows[0].rawDescription)
        assertEquals(350.0, preview.totalOutflow, 0.01)
        assertEquals(25000.0, preview.totalInflow, 0.01)
    }

    @Test
    fun detectAndParse_excelSerialDatesAndLongPreamble_parsesCorrectly() {
        val preamble = (1..25).joinToString("\n") { "Bank Metadata Line $it" }
        val csv = """
            $preamble
            Tran Date,Transaction Remarks,Withdrawal Amt,Deposit Amt
            46331,NEFT TRANSFER,1200.00,
        """.trimIndent()

        val bytes = csv.toByteArray(Charsets.UTF_8)
        val (mapping, _) = BankStatementParser.detectHeaderMapping({ ByteArrayInputStream(bytes) })
        assertEquals(25, mapping.headerRowIndex)

        val preview = BankStatementParser.parseStatementSource(
            openStream = { ByteArrayInputStream(bytes) },
            mapping = mapping,
            targetAccountId = 1L,
            existingFingerprints = emptySet()
        )
        assertEquals(1, preview.validRows.size)
        assertTrue(preview.validRows[0].formattedDate.contains("2026"))
        assertEquals(1200.0, preview.totalOutflow, 0.01)
    }

    @Test
    fun detectAndParse_multiSheetXlsxViaSheetStream_autoSelectsTransactionsSheet() {
        val baos = ByteArrayOutputStream()
        SheetStream.build(baos) {
            sheet("Summary") {
                row(listOf("Account", "John Doe"))
                row(listOf("Branch", "Mumbai"))
            }
            sheet("Transactions") {
                row(listOf("Txn Date", "Particulars", "Withdrawal Amt", "Deposit Amt"))
                row(listOf("15/11/2026", "METRO CARD", 200.0, 0.0))
                row(listOf("16/11/2026", "INTEREST", 0.0, 150.0))
            }
        }
        val xlsxBytes = baos.toByteArray()

        val (mapping, _) = BankStatementParser.detectHeaderMapping({ ByteArrayInputStream(xlsxBytes) })
        assertEquals(listOf("Summary", "Transactions"), mapping.sheetNames)
        assertEquals(1, mapping.selectedSheetIndex)

        val preview = BankStatementParser.parseStatementSource(
            openStream = { ByteArrayInputStream(xlsxBytes) },
            mapping = mapping,
            targetAccountId = 1L,
            existingFingerprints = emptySet()
        )
        assertEquals(2, preview.newRowsCount)
        assertEquals(200.0, preview.totalOutflow, 0.01)
        assertEquals(150.0, preview.totalInflow, 0.01)
    }

    @Test
    fun detectAndParse_creditCardStatement_parsesPositiveAsOutflowAndCrOrNegativeAsInflow() {
        val csv = """
            Credit Card Statement,Card No: XXXX-1234
            Credit Limit,100000.00,Minimum Amount Due,2500.00
            Txn Date,Merchant,Amount
            10/11/2026,SWIGGY BANGALORE,450.00
            11/11/2026,BBPS PAYMENT RECEIVED,12500.00 Cr
            12/11/2026,AMAZON REFUND,-300.00
            Total Amount Due,15000.00,
        """.trimIndent()

        val (mapping, _) = BankStatementParser.detectHeaderMapping(
            ByteArrayInputStream(csv.toByteArray(Charsets.UTF_8))
        )
        assertEquals(StatementKind.CREDIT_CARD, mapping.statementKind)
        assertEquals(StatementAmountMode.SINGLE_SIGNED_AMOUNT, mapping.amountMode)

        val preview = BankStatementParser.parseStatementStream(
            inputStream = ByteArrayInputStream(csv.toByteArray(Charsets.UTF_8)),
            mapping = mapping,
            targetAccountId = 2L,
            existingFingerprints = emptySet()
        )
        assertEquals(3, preview.newRowsCount)
        assertEquals(450.0, preview.totalOutflow, 0.01)
        assertEquals(12800.0, preview.totalInflow, 0.01)
    }

    @Test
    fun parseCreditCardStatement_withFlipSigns_reversesDebitAndCredit() {
        val csv = """
            Date,Merchant,Amount
            10/11/2026,UBER TRIP,-250.00
        """.trimIndent()

        val (mapping, _) = BankStatementParser.detectHeaderMapping(
            ByteArrayInputStream(csv.toByteArray(Charsets.UTF_8))
        )
        val flipped = mapping.copy(statementKind = StatementKind.CREDIT_CARD, flipSigns = true)
        val preview = BankStatementParser.parseStatementStream(
            inputStream = ByteArrayInputStream(csv.toByteArray(Charsets.UTF_8)),
            mapping = flipped,
            targetAccountId = 2L,
            existingFingerprints = emptySet()
        )
        assertEquals(1, preview.newRowsCount)
        assertEquals(250.0, preview.totalOutflow, 0.01)
        assertEquals(0.0, preview.totalInflow, 0.01)
    }

    @Test
    fun creditCardBillPayment_suggestsPrimaryBankAccount_andRefundStaysUncategorized() {
        val bankAccount = com.fidluc.moneymanager.data.database.entity.AccountEntity(
            id = 10L,
            name = "HDFC Savings",
            type = com.fidluc.moneymanager.data.database.model.AccountType.ASSET,
            subType = com.fidluc.moneymanager.data.database.model.AccountSubType.BANK
        )
        val (paymentId, paymentLabel) = StatementCategoryMatcher.matchCategory(
            description = "BBPS PAYMENT RECEIVED - THANK YOU",
            isCredit = true,
            expenseCategories = emptyList(),
            incomeCategories = emptyList(),
            fallbackExpenseId = 0L,
            fallbackIncomeId = 0L,
            allowUnrecognizedNull = true,
            isCreditCard = true,
            primaryBankAccount = bankAccount
        )
        assertEquals(10L, paymentId)
        assertEquals("Transfer: HDFC Savings", paymentLabel)

        val (refundId, refundLabel) = StatementCategoryMatcher.matchCategory(
            description = "AMAZON REFUND",
            isCredit = true,
            expenseCategories = emptyList(),
            incomeCategories = emptyList(),
            fallbackExpenseId = 0L,
            fallbackIncomeId = 0L,
            allowUnrecognizedNull = true,
            isCreditCard = true,
            primaryBankAccount = bankAccount
        )
        assertEquals(null, refundId)
        assertEquals("Uncategorized Refund", refundLabel)
    }

    @Test
    fun isStatementTableHeader_acceptsTransactionHeaders_andRejectsSummaryHeaders() {
        org.junit.Assert.assertTrue(
            BankStatementParser.isStatementTableHeader(listOf("Txn Date", "Merchant", "Amount"))
        )
        org.junit.Assert.assertFalse(
            BankStatementParser.isStatementTableHeader(
                listOf(
                    "Credit Limit",
                    "Available Limit",
                    "Total Amount Due"
                )
            )
        )
        org.junit.Assert.assertFalse(
            BankStatementParser.isStatementTableHeader(listOf("Statement Date", "Card Number"))
        )
    }

    @Test
    fun sanitizeDescription_removesNumericTokens_joinsWithHyphen_andExtractsRefs() {
        val raw1 = "NACH/ECS/2033194347/NTPC- 1ST \nINT-DIV 26/400259001"
        org.junit.Assert.assertEquals(
            "NACH-ECS-NTPC- 1ST INT-DIV 26",
            BankStatementParser.sanitizeDescription(raw1)
        )
        org.junit.Assert.assertEquals(
            "2033194347, 400259001",
            BankStatementParser.extractReferenceTokens(raw1)
        )

        val raw2 = "NACH/10/2040013137\n/GUJARATPIPAVAVPORT"
        org.junit.Assert.assertEquals(
            "NACH-GUJARATPIPAVAVPORT",
            BankStatementParser.sanitizeDescription(raw2)
        )
        org.junit.Assert.assertEquals(
            "2040013137",
            BankStatementParser.extractReferenceTokens(raw2)
        )

        val raw3 = "UPI/BADRIYA\nSTORES/YESB/668600123041/UPI"
        org.junit.Assert.assertEquals(
            "UPI-BADRIYASTORES-YESB-UPI",
            BankStatementParser.sanitizeDescription(raw3)
        )
        org.junit.Assert.assertEquals(
            "668600123041",
            BankStatementParser.extractReferenceTokens(raw3)
        )

        org.junit.Assert.assertEquals(
            "Imported Transaction",
            BankStatementParser.sanitizeDescription("   ")
        )
        org.junit.Assert.assertEquals(
            "'=SUM(A1:A2)",
            BankStatementParser.sanitizeDescription("=SUM(A1:A2)")
        )
    }

    @Test
    fun detectAndParse_dotSeparatedDates_parsesAccurately() {
        val csv = """
            Date,Particulars,Debit,Credit
            31.07.2024,UPI/MERCHANT/123456/UPI,500.00,
        """.trimIndent()
        val bytes = csv.toByteArray(Charsets.UTF_8)
        val (mapping, _) = BankStatementParser.detectHeaderMapping({ ByteArrayInputStream(bytes) })
        org.junit.Assert.assertEquals("dd.MM.yyyy", mapping.dateFormat)
        val preview = BankStatementParser.parseStatementSource(
            openStream = { ByteArrayInputStream(bytes) },
            mapping = mapping,
            targetAccountId = 1L,
            existingFingerprints = emptySet()
        )
        org.junit.Assert.assertEquals(1, preview.validRows.size)
        org.junit.Assert.assertEquals("31 Jul 2024", preview.validRows[0].formattedDate)
    }

    @Test
    fun parseStatementSource_pdfStyleCurrencyNbspAndDetailDescriptions_parsesAllRows() {
        val csv = """
            Date,Particulars,Amount
            01/08/2024,ORDER DETAILS SWIGGY,"Rs 1,250.00 (Dr)"
            02/08/2024,REFUND REMARK AMAZON,"500.00${'\u00A0'}Cr."
            03/08/2024,ATM CASH,"- 200.00"
            04/08/2024,BANK FEE,"100.00-"
        """.trimIndent()
        val bytes = csv.toByteArray(Charsets.UTF_8)
        val (mapping, _) = BankStatementParser.detectHeaderMapping({ ByteArrayInputStream(bytes) })
        val preview = BankStatementParser.parseStatementSource(
            openStream = { ByteArrayInputStream(bytes) },
            mapping = mapping,
            targetAccountId = 1L,
            existingFingerprints = emptySet()
        )
        assertEquals(4, preview.validRows.size)
        assertEquals(1550.0, preview.totalOutflow, 0.01)
        assertEquals(500.0, preview.totalInflow, 0.01)
    }

    @Test(expected = StatementRowLimitExceededException::class)
    fun parseStatementSource_exceedingMaxRows_throwsLimitException() {
        val sb = StringBuilder("Date,Particulars,Debit,Credit\n")
        repeat(BankStatementParser.MAX_STATEMENT_ROWS + 1) { idx ->
            sb.append("01/08/2024,TXN $idx,10.00,\n")
        }
        val bytes = sb.toString().toByteArray(Charsets.UTF_8)
        val (mapping, _) = BankStatementParser.detectHeaderMapping({ ByteArrayInputStream(bytes) })
        BankStatementParser.parseStatementSource(
            openStream = { ByteArrayInputStream(bytes) },
            mapping = mapping,
            targetAccountId = 1L,
            existingFingerprints = emptySet()
        )
    }

    @Test
    fun sanitizeDescription_normalizesTabsAndStandaloneCarriageReturns() {
        assertEquals(
            "Card Payment-Coffee Shop",
            BankStatementParser.sanitizeDescription("\tCard\tPayment/123456/Coffee\rShop\r")
        )
    }

    @Test
    fun sanitizeDescription_quotesFormulaAfterNormalizingControlWhitespace() {
        assertEquals(
            "'=SUM(A1:A2) + 1",
            BankStatementParser.sanitizeDescription("\t\r=SUM(A1:A2)\t+\r1")
        )
    }

    @Test
    fun parseStatementSource_rejectsInvalidStrictDates_withoutSubstitutingCurrentTime() {
        val csv = """
            Date,Particulars,Debit,Credit
            31/02/2024,INVALID FEB DATE,100.00,
            15/02/2024,VALID FEB DATE,200.00,
        """.trimIndent()
        val bytes = csv.toByteArray(Charsets.UTF_8)
        val (mapping, _) = BankStatementParser.detectHeaderMapping({ ByteArrayInputStream(bytes) })
        val preview = BankStatementParser.parseStatementSource(
            openStream = { ByteArrayInputStream(bytes) },
            mapping = mapping,
            targetAccountId = 1L,
            existingFingerprints = emptySet()
        )
        assertEquals(1, preview.invalidDateCount)
        assertEquals(1, preview.validRows.size)
        assertEquals("VALID FEB DATE", preview.validRows[0].description)
        assertEquals("15 Feb 2024", preview.validRows[0].formattedDate)
    }

    @Test
    fun parseStatementSource_preservesDistinctFingerprintsForDifferentReferencesAfterTabNormalization() {
        val csv = """
            Date,Particulars,Debit,Credit
            10/08/2024,UPI/SHOP${'\t'}PURCHASE/111111,500.00,
            10/08/2024,UPI/SHOP PURCHASE/222222,500.00,
        """.trimIndent()
        val bytes = csv.toByteArray(Charsets.UTF_8)
        val (mapping, _) = BankStatementParser.detectHeaderMapping({ ByteArrayInputStream(bytes) })
        val preview = BankStatementParser.parseStatementSource(
            openStream = { ByteArrayInputStream(bytes) },
            mapping = mapping,
            targetAccountId = 1L,
            existingFingerprints = emptySet()
        )
        assertEquals(2, preview.validRows.size)
        assertEquals(0, preview.duplicateCount)
        assertEquals("UPI-SHOP PURCHASE", preview.validRows[0].description)
        assertEquals("UPI-SHOP PURCHASE", preview.validRows[1].description)
        assertEquals("111111", preview.validRows[0].extractedReference)
        assertEquals("222222", preview.validRows[1].extractedReference)
        org.junit.Assert.assertNotEquals(
            preview.validRows[0].fingerprint,
            preview.validRows[1].fingerprint
        )
    }

    @Test
    fun computeFingerprint_usesLocalTimezoneDayBucket() {
        val originalTz = java.util.TimeZone.getDefault()
        try {
            val ist = java.util.TimeZone.getTimeZone("Asia/Kolkata")
            java.util.TimeZone.setDefault(ist)
            val cal = java.util.Calendar.getInstance(ist)
            cal.set(2026, java.util.Calendar.JUNE, 15, 0, 15, 0)
            cal.set(java.util.Calendar.MILLISECOND, 0)
            val afterMidnightIst = cal.timeInMillis // 2026-06-14 18:45 UTC

            cal.set(2026, java.util.Calendar.JUNE, 15, 6, 15, 0)
            val morningIst = cal.timeInMillis // 2026-06-15 00:45 UTC

            cal.set(2026, java.util.Calendar.JUNE, 14, 23, 45, 0)
            val priorNightIst = cal.timeInMillis // 2026-06-14 18:15 UTC

            val fpAfterMidnight = BankStatementParser.computeFingerprint(
                accountId = 7L,
                timestamp = afterMidnightIst,
                amount = 500.0,
                description = "Coffee"
            )
            val fpMorning = BankStatementParser.computeFingerprint(
                accountId = 7L,
                timestamp = morningIst,
                amount = 500.0,
                description = "Coffee"
            )
            val fpPriorNight = BankStatementParser.computeFingerprint(
                accountId = 7L,
                timestamp = priorNightIst,
                amount = 500.0,
                description = "Coffee"
            )

            assertEquals(fpAfterMidnight, fpMorning)
            org.junit.Assert.assertNotEquals(fpAfterMidnight, fpPriorNight)
        } finally {
            java.util.TimeZone.setDefault(originalTz)
        }
    }

    @Test
    fun sanitizeNumber_rejectsNaNAndInfinity() {
        org.junit.Assert.assertNull(PortfolioHoldingsCsvParser.sanitizeNumber("NaN"))
        org.junit.Assert.assertNull(PortfolioHoldingsCsvParser.sanitizeNumber("Infinity"))
        org.junit.Assert.assertNull(PortfolioHoldingsCsvParser.sanitizeNumber("-Infinity"))
        assertEquals(1234.5, PortfolioHoldingsCsvParser.sanitizeNumber("₹1,234.50")!!, 0.001)
    }

    @Test
    fun parseStatementSource_reusesCachedNonFirstFallbackDateFormatAcrossRows() {
        val csv = """
            Date,Particulars,Debit,Credit
            2024-03-10,ROW ONE,100.00,
            2024-03-11,ROW TWO,200.00,
            2024-03-12,ROW THREE,300.00,
        """.trimIndent()
        val bytes = csv.toByteArray(Charsets.UTF_8)
        val (mapping, _) = BankStatementParser.detectHeaderMapping({ ByteArrayInputStream(bytes) })
        val preview = BankStatementParser.parseStatementSource(
            openStream = { ByteArrayInputStream(bytes) },
            mapping = mapping,
            targetAccountId = 1L,
            existingFingerprints = emptySet()
        )
        assertEquals(0, preview.invalidDateCount)
        assertEquals(3, preview.validRows.size)
        assertEquals("10 Mar 2024", preview.validRows[0].formattedDate)
        assertEquals("11 Mar 2024", preview.validRows[1].formattedDate)
        assertEquals("12 Mar 2024", preview.validRows[2].formattedDate)
    }

    @Test
    fun parseStatementSource_twoDigitYear_parsesAs2026Not0026() {
        val csv = """
            Date,Particulars,Debit,Credit
            15/03/26,METRO TICKET,50.00,
        """.trimIndent()
        val bytes = csv.toByteArray(Charsets.UTF_8)
        val (mapping, _) = BankStatementParser.detectHeaderMapping({ ByteArrayInputStream(bytes) })
        assertEquals("dd/MM/yy", mapping.dateFormat)
        val preview = BankStatementParser.parseStatementSource(
            openStream = { ByteArrayInputStream(bytes) },
            mapping = mapping,
            targetAccountId = 1L,
            existingFingerprints = emptySet()
        )
        assertEquals(0, preview.invalidDateCount)
        assertEquals(1, preview.validRows.size)
        assertEquals("15 Mar 2026", preview.validRows[0].formattedDate)
    }

    @Test
    fun parseStatementSource_hyphenatedTwoDigitYear_parsesAs2024() {
        val numericCsv = """
            Date,Particulars,Debit,Credit
            05-06-24,GROCERIES,100.00,
        """.trimIndent()
        val numericBytes = numericCsv.toByteArray(Charsets.UTF_8)
        val (numericMapping, _) =
            BankStatementParser.detectHeaderMapping({ ByteArrayInputStream(numericBytes) })
        assertEquals("dd-MM-yy", numericMapping.dateFormat)
        val numericPreview = BankStatementParser.parseStatementSource(
            openStream = { ByteArrayInputStream(numericBytes) },
            mapping = numericMapping,
            targetAccountId = 1L,
            existingFingerprints = emptySet()
        )
        assertEquals(0, numericPreview.invalidDateCount)
        assertEquals("05 Jun 2024", numericPreview.validRows.single().formattedDate)

        val alphaCsv = """
            Date,Particulars,Debit,Credit
            05-Jun-24,PHARMACY,250.00,
        """.trimIndent()
        val alphaBytes = alphaCsv.toByteArray(Charsets.UTF_8)
        val (alphaMapping, _) =
            BankStatementParser.detectHeaderMapping({ ByteArrayInputStream(alphaBytes) })
        assertEquals("dd-MMM-yy", alphaMapping.dateFormat)
        val alphaPreview = BankStatementParser.parseStatementSource(
            openStream = { ByteArrayInputStream(alphaBytes) },
            mapping = alphaMapping,
            targetAccountId = 1L,
            existingFingerprints = emptySet()
        )
        assertEquals(0, alphaPreview.invalidDateCount)
        assertEquals("05 Jun 2024", alphaPreview.validRows.single().formattedDate)
    }

    @Test
    fun statementFileSource_quoteInsideUnquotedFieldDoesNotMergeRows() {
        val csv = """
            Date,Particulars,Debit,Credit
            2026-03-01,M/S "ABC TRADERS,100.00,
            2026-03-02,NORMAL ROW,200.00,
        """.trimIndent()
        val bytes = csv.toByteArray(Charsets.UTF_8)
        val inspection =
            StatementFileSource.inspectFile(openStream = { ByteArrayInputStream(bytes) })
        assertEquals(3, inspection.sheetSamples.first().sampleRows.size)
        val streamed = mutableListOf<List<String>>()
        StatementFileSource.forEachRow(
            openStream = { ByteArrayInputStream(bytes) },
            delimiterHint = ','
        ) { streamed.add(it) }
        assertEquals(3, streamed.size)
    }

    @Test
    fun parseStatementSource_blankDateExplicitAmountHeader_isNotAppendedAsContinuation() {
        val csv = """
            Txn Date,Narration,Debit,Credit
            10/11/2026,UPI/SWIGGY/12345,350.00,
            ,order details confirmed,,
            ,Narration,Debit,Credit
            11/11/2026,SALARY CREDIT,,25000.00
        """.trimIndent()
        val bytes = csv.toByteArray(Charsets.UTF_8)
        val (mapping, _) = BankStatementParser.detectHeaderMapping({ ByteArrayInputStream(bytes) })
        val preview = BankStatementParser.parseStatementSource(
            openStream = { ByteArrayInputStream(bytes) },
            mapping = mapping,
            targetAccountId = 1L,
            existingFingerprints = emptySet()
        )
        assertEquals(2, preview.validRows.size)
        val firstRaw = preview.validRows[0].rawDescription
        assertTrue(
            "Expected wrapped continuation containing 'order details' to be appended, got: $firstRaw",
            firstRaw.contains("order details confirmed", ignoreCase = true)
        )
        org.junit.Assert.assertFalse(
            "Repeated blank-date amount header must not be appended, got: $firstRaw",
            firstRaw.contains("Narration", ignoreCase = true) ||
                    firstRaw.contains("Debit", ignoreCase = true) ||
                    firstRaw.contains("Credit", ignoreCase = true)
        )
    }

    @Test(expected = IllegalArgumentException::class)
    fun statementFileSource_inspectCsv_rejectsUnclosedMultilineQuoteAtLimit() {
        val lines = buildString {
            appendLine("Date,Particulars,Debit,Credit")
            append("2026-03-01,\"unclosed")
            repeat(25) { appendLine("\nline $it") }
        }.toByteArray(Charsets.UTF_8)
        StatementFileSource.inspectFile(openStream = { ByteArrayInputStream(lines) })
    }

    @Test
    fun detectAndParse_optionalReferenceColumn_prefersValidColAndFallsBackOnJunk() {
        val csv = """
            Date,Narration,Chq./Ref.No.,Withdrawal Amt.,Deposit Amt.
            01/12/2026,UPI/CORNER BAKERY/998877665544,UTR202612010001,450.00,
            02/12/2026,IMPS 554433221100 ACME FOODS,000000000000,1200.00,
            03/12/2026,NEFT HDFCN24123456789 GREEN GROCERS,NA,850.00,
        """.trimIndent()
        val bytes = csv.toByteArray(Charsets.UTF_8)
        val (mapping, _) = BankStatementParser.detectHeaderMapping({ ByteArrayInputStream(bytes) })
        assertEquals(2, mapping.referenceIndex)
        assertEquals(1, mapping.descIndex)

        val preview = BankStatementParser.parseStatementSource(
            openStream = { ByteArrayInputStream(bytes) },
            mapping = mapping,
            targetAccountId = 1L,
            existingFingerprints = emptySet()
        )
        assertEquals(3, preview.validRows.size)
        assertEquals("UTR202612010001", preview.validRows[0].extractedReference)
        assertEquals("554433221100", preview.validRows[1].extractedReference)
        assertEquals("HDFCN24123456789", preview.validRows[2].extractedReference)
        assertEquals("UPI", preview.validRows[0].paymentRail)
        assertEquals("IMPS", preview.validRows[1].paymentRail)
        assertEquals("NEFT", preview.validRows[2].paymentRail)
    }

    @Test
    fun parseStatementSource_fallbackDatePrecedence_ignoresPriorLowerPriorityCache() {
        val csv = """
            Date,Narration,Debit,Credit
            01/15/2026,PRIOR US DATE,100.00,
            02/03/2026,AMBIGUOUS DATE,200.00,
        """.trimIndent()
        val bytes = csv.toByteArray(Charsets.UTF_8)
        val mapping = StatementColumnMapping(
            headerRowIndex = 0,
            dateIndex = 0,
            descIndex = 1,
            debitIndex = 2,
            creditIndex = 3,
            dateFormat = "yyyy-MM-dd"
        )
        val preview = BankStatementParser.parseStatementSource(
            openStream = { ByteArrayInputStream(bytes) },
            mapping = mapping,
            targetAccountId = 1L,
            existingFingerprints = emptySet()
        )
        assertEquals(2, preview.validRows.size)
        val cal = java.util.Calendar.getInstance().apply {
            timeInMillis = preview.validRows[1].timestamp
        }
        // dd/MM/yyyy has higher priority than MM/dd/yyyy -> 2 March 2026 (NOT 3 Feb 2026)
        assertEquals(2, cal.get(java.util.Calendar.DAY_OF_MONTH))
        assertEquals(java.util.Calendar.MARCH, cal.get(java.util.Calendar.MONTH))
    }
}
