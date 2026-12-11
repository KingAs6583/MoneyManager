package com.fidluc.moneymanager.core.data.portability

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
class DatabaseMergeEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun isSQLiteHeaderValid_returnsFalseForNonSQLiteFile() {
        val nonSqliteFile = tempFolder.newFile("dummy.txt")
        FileOutputStream(nonSqliteFile).use { out ->
            out.write("This is plain text file, not SQLite".toByteArray())
        }

        val isValid = BackupSqliteValidator.isSQLiteHeaderValid(nonSqliteFile)
        assertFalse(isValid)
    }

    @Test
    fun isSQLiteHeaderValid_returnsFalseForShortFile() {
        val shortFile = tempFolder.newFile("short.db")
        FileOutputStream(shortFile).use { out ->
            out.write("Short".toByteArray())
        }

        val isValid = BackupSqliteValidator.isSQLiteHeaderValid(shortFile)
        assertFalse(isValid)
    }

    @Test
    fun isSQLiteHeaderValid_returnsTrueForValidHeader() {
        val sqliteHeader = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
        val validFile = tempFolder.newFile("valid_header.db")
        FileOutputStream(validFile).use { out ->
            out.write(sqliteHeader)
            out.write(ByteArray(120)) // Pad to > 100 bytes
        }

        val isValid = BackupSqliteValidator.isSQLiteHeaderValid(validFile)
        assertTrue(isValid)
    }

    @Test
    fun verifyDatabaseIntegrity_failsForInvalidFile() {
        val invalidFile = tempFolder.newFile("corrupt.db")
        FileOutputStream(invalidFile).use { out ->
            out.write(ByteArray(200))
        }

        val (isValid, reason) = BackupSqliteValidator.verifyDatabaseIntegrity(invalidFile)
        assertFalse(isValid)
        assertTrue(reason.isNotEmpty())
    }
}
