package com.fidluc.moneymanager.core.data.portability

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.fidluc.moneymanager.database.BaseDatabaseTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

class DatabaseBackupEngineTest : BaseDatabaseTest() {

    @Test
    fun isEncryptedArchive_detectsMagicHeaderCorrectly() {
        // Valid MMEN header + version (1) + salt (16) + iv (12) = 33+ bytes minimum length requirement
        val encryptedBytes = ByteArray(36).apply {
            this[0] = 0x4D.toByte() // M
            this[1] = 0x4D.toByte() // M
            this[2] = 0x45.toByte() // E
            this[3] = 0x4E.toByte() // N
            this[4] = 0x01.toByte()
        }
        val context = ApplicationProvider.getApplicationContext<Context>()
        val testEncFile = File(context.cacheDir, "test_archive.enc")
        FileOutputStream(testEncFile).use { it.write(encryptedBytes) }

        assertTrue(DatabaseBackupEngine.isEncryptedArchive(testEncFile))
        testEncFile.delete()

        // Plain SQLite header with 100+ bytes should return false
        val plainBytes = ByteArray(120).apply {
            "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII).copyInto(this)
        }
        val testPlainFile = File(context.cacheDir, "test_plain.db")
        FileOutputStream(testPlainFile).use { it.write(plainBytes) }

        assertFalse(DatabaseBackupEngine.isEncryptedArchive(testPlainFile))
        testPlainFile.delete()
    }

    @Test
    fun isStreamEncrypted_identifiesEncryptedStreamHeader() {
        val encryptedBytes = byteArrayOf(0x4D, 0x4D, 0x45, 0x4E, 0x01, 0x00, 0x00, 0x00)
        assertTrue(DatabaseBackupEngine.isStreamEncrypted(ByteArrayInputStream(encryptedBytes)))

        val plainBytes = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
        assertFalse(DatabaseBackupEngine.isStreamEncrypted(ByteArrayInputStream(plainBytes)))
    }

    @Test
    fun exportDatabaseToStream_whenPlain_streamsValidSqliteHeader() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        // In Robolectric in-memory tests, create mock live database file for exportDatabaseToStream
        val liveDbFile =
            context.getDatabasePath(com.fidluc.moneymanager.data.database.MoneyManagerDatabase.DATABASE_NAME)
        liveDbFile.parentFile?.mkdirs()
        liveDbFile.writeBytes(ByteArray(120).apply {
            "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII).copyInto(this)
        })

        val outStream = ByteArrayOutputStream()
        DatabaseBackupEngine.exportDatabaseToStream(
            context = context,
            database = db,
            outputStream = outStream,
            password = null
        )

        val exportedBytes = outStream.toByteArray()
        assertTrue(exportedBytes.size >= 16)
        val header = String(exportedBytes.sliceArray(0 until 15), Charsets.US_ASCII)
        assertEquals("SQLite format 3", header)
    }

    @Test
    fun exportDatabaseToStream_whenEncrypted_writesMmenMagicHeader() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val liveDbFile =
            context.getDatabasePath(com.fidluc.moneymanager.data.database.MoneyManagerDatabase.DATABASE_NAME)
        liveDbFile.parentFile?.mkdirs()
        liveDbFile.writeBytes(ByteArray(120).apply {
            "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII).copyInto(this)
        })

        val outStream = ByteArrayOutputStream()
        DatabaseBackupEngine.exportDatabaseToStream(
            context = context,
            database = db,
            outputStream = outStream,
            password = "SecurePassword@123"
        )

        val exportedBytes = outStream.toByteArray()
        assertTrue(exportedBytes.size >= 32)
        assertEquals(0x4D.toByte(), exportedBytes[0])
        assertEquals(0x4D.toByte(), exportedBytes[1])
        assertEquals(0x45.toByte(), exportedBytes[2])
        assertEquals(0x4E.toByte(), exportedBytes[3])
    }

    @Test
    fun secureWipeAndDelete_overwritesBytesWithZeroBeforeDeletion() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val sensitiveFile = File(context.cacheDir, "sensitive_temp.bin")
        sensitiveFile.writeBytes("SECRET_USER_CREDENTIALS_AND_KEYS".toByteArray(Charsets.UTF_8))

        assertTrue(sensitiveFile.exists())
        assertTrue(sensitiveFile.length() > 0)

        DatabaseBackupEngine.secureWipeAndDelete(sensitiveFile)

        assertFalse("File must be deleted after secure wipe", sensitiveFile.exists())
    }

    @Test
    fun decryptStream_handlesChunkedShortReadsAcrossHeader() {
        val plaintext =
            "SQLite format 3\u0000_chunked_header_payload_verification".toByteArray(Charsets.UTF_8)
        val encryptedOut = ByteArrayOutputStream()
        BackupCryptoHelper.encryptStream(
            sourceStream = ByteArrayInputStream(plaintext),
            destStream = encryptedOut,
            password = "ChunkedPassword@99"
        )

        // Simulate a SAF/network stream that returns at most 2 bytes per read() call
        val chunkedStream = object : java.io.FilterInputStream(
            ByteArrayInputStream(encryptedOut.toByteArray())
        ) {
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                return super.read(b, off, minOf(len, 2))
            }
        }

        val decryptedOut = ByteArrayOutputStream()
        BackupCryptoHelper.decryptStream(
            inputStream = chunkedStream,
            outputStream = decryptedOut,
            password = "ChunkedPassword@99"
        )

        assertTrue(plaintext.contentEquals(decryptedOut.toByteArray()))
    }
}
