package com.fidluc.moneymanager.core.utils

import com.fidluc.moneymanager.domain.privacy.NumberScaleSystem
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Locale
import java.util.TimeZone

/**
 * Unit tests for LocaleCurrencyHelper verifying accurate ISO-4217 currency resolution,
 * symbol mappings, number scale detection, and OEM format locale disambiguation (e.g. Oppo/ColorOS).
 */
@Suppress("DEPRECATION")
class LocaleCurrencyHelperTest {

    private lateinit var originalDefaultLocale: Locale
    private lateinit var originalFormatLocale: Locale
    private lateinit var originalTimeZone: TimeZone

    @Before
    fun setUp() {
        originalDefaultLocale = Locale.getDefault()
        originalFormatLocale = Locale.getDefault(Locale.Category.FORMAT)
        originalTimeZone = TimeZone.getDefault()
    }

    @After
    fun tearDown() {
        Locale.setDefault(originalDefaultLocale)
        Locale.setDefault(Locale.Category.FORMAT, originalFormatLocale)
        TimeZone.setDefault(originalTimeZone)
    }

    @Test
    fun isIndianTimeZone_withAsiaKolkata_returnsTrue() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"))
        assertTrue(LocaleCurrencyHelper.isIndianTimeZone())
    }

    @Test
    fun isIndianTimeZone_withAsiaCalcutta_returnsTrue() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Calcutta"))
        assertTrue(LocaleCurrencyHelper.isIndianTimeZone())
    }

    @Test
    fun isIndianTimeZone_withIST_returnsTrue() {
        TimeZone.setDefault(TimeZone.getTimeZone("IST"))
        assertTrue(LocaleCurrencyHelper.isIndianTimeZone())
    }

    @Test
    fun isIndianTimeZone_withEuropeDublin_returnsFalse() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Dublin"))
        assertFalse(LocaleCurrencyHelper.isIndianTimeZone())
    }

    @Test
    fun isIndianTimeZone_withAmericaNewYork_returnsFalse() {
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
        assertFalse(LocaleCurrencyHelper.isIndianTimeZone())
    }

    @Test
    fun oppoPhoneInIndia_withColorOSFormatLocaleEnIE_resolvesToINR() {
        // ColorOS in India typically runs on Asia/Kolkata timezone with Category.FORMAT set to en_IE
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"))
        Locale.setDefault(Locale.Category.FORMAT, Locale("en", "IE"))
        Locale.setDefault(Locale("en", "US"))

        assertEquals("IN", LocaleCurrencyHelper.resolveCountryCode())
        assertEquals("INR", LocaleCurrencyHelper.getDefaultCurrencyCode())
        assertEquals("₹", LocaleCurrencyHelper.getDefaultCurrencySymbol())
        assertEquals(NumberScaleSystem.INDIAN, LocaleCurrencyHelper.getDefaultNumberScaleSystem())
        assertEquals(
            FiscalYearStartMonth.APRIL,
            LocaleCurrencyHelper.getDefaultFiscalYearStartMonth()
        )
    }

    @Test
    fun genuineIrelandDevice_withDublinTimeZone_resolvesToEuro() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Dublin"))
        Locale.setDefault(Locale.Category.FORMAT, Locale("en", "IE"))
        Locale.setDefault(Locale("en", "IE"))

        assertEquals("IE", LocaleCurrencyHelper.resolveCountryCode())
        assertEquals("EUR", LocaleCurrencyHelper.getDefaultCurrencyCode())
        assertEquals("€", LocaleCurrencyHelper.getDefaultCurrencySymbol())
        assertEquals(
            NumberScaleSystem.INTERNATIONAL,
            LocaleCurrencyHelper.getDefaultNumberScaleSystem()
        )
        assertEquals(
            FiscalYearStartMonth.JANUARY,
            LocaleCurrencyHelper.getDefaultFiscalYearStartMonth()
        )
    }

    @Test
    fun unitedStatesDevice_resolvesToUSD() {
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
        Locale.setDefault(Locale.Category.FORMAT, Locale.US)
        Locale.setDefault(Locale.US)

        assertEquals("US", LocaleCurrencyHelper.resolveCountryCode())
        assertEquals("USD", LocaleCurrencyHelper.getDefaultCurrencyCode())
        assertEquals("$", LocaleCurrencyHelper.getDefaultCurrencySymbol())
        assertEquals(
            NumberScaleSystem.INTERNATIONAL,
            LocaleCurrencyHelper.getDefaultNumberScaleSystem()
        )
        assertEquals(
            FiscalYearStartMonth.JANUARY,
            LocaleCurrencyHelper.getDefaultFiscalYearStartMonth()
        )
    }

    @Test
    fun unitedKingdomDevice_resolvesToGBP() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/London"))
        Locale.setDefault(Locale.Category.FORMAT, Locale.UK)
        Locale.setDefault(Locale.UK)

        assertEquals("GB", LocaleCurrencyHelper.resolveCountryCode())
        assertEquals("GBP", LocaleCurrencyHelper.getDefaultCurrencyCode())
        assertEquals("£", LocaleCurrencyHelper.getDefaultCurrencySymbol())
        assertEquals(
            FiscalYearStartMonth.APRIL,
            LocaleCurrencyHelper.getDefaultFiscalYearStartMonth()
        )
    }

    @Test
    fun getSymbolForCurrencyCode_mapsMajorCurrenciesAccurately() {
        assertEquals("$", LocaleCurrencyHelper.getSymbolForCurrencyCode("USD"))
        assertEquals("€", LocaleCurrencyHelper.getSymbolForCurrencyCode("EUR"))
        assertEquals("£", LocaleCurrencyHelper.getSymbolForCurrencyCode("GBP"))
        assertEquals("₹", LocaleCurrencyHelper.getSymbolForCurrencyCode("INR"))
        assertEquals("¥", LocaleCurrencyHelper.getSymbolForCurrencyCode("JPY"))
        assertEquals("¥", LocaleCurrencyHelper.getSymbolForCurrencyCode("CNY"))
        assertEquals("C$", LocaleCurrencyHelper.getSymbolForCurrencyCode("CAD"))
        assertEquals("A$", LocaleCurrencyHelper.getSymbolForCurrencyCode("AUD"))
        assertEquals("CHF", LocaleCurrencyHelper.getSymbolForCurrencyCode("CHF"))
    }

    @Test
    fun getCurrencyCodeForSymbol_mapsSymbolsBackToCodes() {
        assertEquals("USD", LocaleCurrencyHelper.getCurrencyCodeForSymbol("$"))
        assertEquals("EUR", LocaleCurrencyHelper.getCurrencyCodeForSymbol("€"))
        assertEquals("GBP", LocaleCurrencyHelper.getCurrencyCodeForSymbol("£"))
        assertEquals("INR", LocaleCurrencyHelper.getCurrencyCodeForSymbol("₹"))
        assertEquals("JPY", LocaleCurrencyHelper.getCurrencyCodeForSymbol("¥"))
        assertEquals("CAD", LocaleCurrencyHelper.getCurrencyCodeForSymbol("C$"))
        assertEquals("AUD", LocaleCurrencyHelper.getCurrencyCodeForSymbol("A$"))
        assertEquals("CHF", LocaleCurrencyHelper.getCurrencyCodeForSymbol("CHF"))
    }

    @Test
    fun getCurrencyCodeForSymbol_blankOrGenericSymbol_fallsBackToDefault() {
        TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
        Locale.setDefault(Locale.Category.FORMAT, Locale.US)
        Locale.setDefault(Locale.US)

        assertEquals("USD", LocaleCurrencyHelper.getCurrencyCodeForSymbol(""))
        assertEquals("USD", LocaleCurrencyHelper.getCurrencyCodeForSymbol("¤"))
    }

    @Test
    fun getSymbolForCurrencyCode_unknownCodeAndLowercaseWithSpaces_areSafe() {
        val unknown = LocaleCurrencyHelper.getSymbolForCurrencyCode("XYZ")
        assertTrue(unknown.isNotBlank() && unknown != "XXX")
        assertEquals("₹", LocaleCurrencyHelper.getSymbolForCurrencyCode(" inr "))
    }

    @Test
    fun australiaDevice_resolvesToAUDAndJulyFiscalYear() {
        TimeZone.setDefault(TimeZone.getTimeZone("Australia/Sydney"))
        Locale.setDefault(Locale.Category.FORMAT, Locale("en", "AU"))
        Locale.setDefault(Locale("en", "AU"))

        assertEquals("AU", LocaleCurrencyHelper.resolveCountryCode())
        assertEquals("AUD", LocaleCurrencyHelper.getDefaultCurrencyCode())
        assertEquals("A$", LocaleCurrencyHelper.getDefaultCurrencySymbol())
        assertEquals(
            NumberScaleSystem.INTERNATIONAL,
            LocaleCurrencyHelper.getDefaultNumberScaleSystem()
        )
        assertEquals(
            FiscalYearStartMonth.JULY,
            LocaleCurrencyHelper.getDefaultFiscalYearStartMonth()
        )
    }

    @Test
    fun hindiLanguageWithoutCountry_resolvesToINR() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        Locale.setDefault(Locale.Category.FORMAT, Locale("hi"))
        Locale.setDefault(Locale("hi"))

        assertEquals("IN", LocaleCurrencyHelper.resolveCountryCode())
        assertEquals("INR", LocaleCurrencyHelper.getDefaultCurrencyCode())
        assertEquals("₹", LocaleCurrencyHelper.getDefaultCurrencySymbol())
    }
}
