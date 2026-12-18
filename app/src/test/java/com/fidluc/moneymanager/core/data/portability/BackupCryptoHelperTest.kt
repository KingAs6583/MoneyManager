package com.fidluc.moneymanager.core.data.portability

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.FilterInputStream
import java.io.InputStream

class BackupCryptoHelperTest {

    @Test
    fun isStreamEncrypted_recognizesSignatureSplitAcrossReads() {
        val stream = oneByteReads("MMEN".toByteArray() + byteArrayOf(1))

        assertTrue(BackupCryptoHelper.isStreamEncrypted(stream))
        assertEquals(1, stream.read()) // Signature probing must leave the version byte unread.
    }

    @Test
    fun isStreamEncrypted_rejectsIncompleteAndMismatchedSignatures() {
        for (signature in listOf("", "MME", "MMEX")) {
            assertFalse(BackupCryptoHelper.isStreamEncrypted(oneByteReads(signature.toByteArray())))
        }
    }

    @Test
    fun decryptStream_reportsWhichHeaderFieldWasTruncated() {
        val magic = "MMEN".toByteArray()
        val versionAndMagic = magic + byteArrayOf(1)
        val cases = listOf(
            magic.copyOf(3) to "Not an encrypted Money Manager backup (missing MMEN signature).",
            versionAndMagic + ByteArray(15) to "Corrupted backup: salt is truncated.",
            versionAndMagic + ByteArray(16) + ByteArray(11) to "Corrupted backup: IV is truncated."
        )

        for ((header, expectedMessage) in cases) {
            val output = ByteArrayOutputStream()
            val failure = runCatching {
                BackupCryptoHelper.decryptStream(oneByteReads(header), output, "test-password")
            }.exceptionOrNull()

            assertTrue(
                "Expected a header error, got: $failure",
                failure is IllegalArgumentException
            )
            assertEquals(expectedMessage, failure?.message)
            assertEquals(0, output.size())
        }
    }

    private fun oneByteReads(bytes: ByteArray): InputStream =
        object : FilterInputStream(ByteArrayInputStream(bytes)) {
            override fun read(b: ByteArray, off: Int, len: Int): Int =
                super.read(b, off, minOf(len, 1))
        }
}
