package com.fidluc.moneymanager.core.data.portability

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UserFolderBackupHelperTest {

    @Test
    fun buildAutoBackupFileName_respectsEncryptionExtension() {
        val plain = UserFolderBackupHelper.buildAutoBackupFileName(
            isEncrypted = false,
            nowMillis = 1_700_000_000_000L
        )
        val enc = UserFolderBackupHelper.buildAutoBackupFileName(
            isEncrypted = true,
            nowMillis = 1_700_000_000_000L
        )

        assertTrue(plain.startsWith("mmbackup_") && plain.endsWith(".db"))
        assertTrue(enc.startsWith("mmbackup_") && enc.endsWith(".enc"))
    }

    @Test
    fun isSupportedBackupFileName_filtersDbAndEncOnly() {
        assertTrue(UserFolderBackupHelper.isSupportedBackupFileName("mmbackup_20261202.db"))
        assertTrue(UserFolderBackupHelper.isSupportedBackupFileName("MMBACKUP_20261202.ENC"))
        assertFalse(UserFolderBackupHelper.isSupportedBackupFileName("report.csv"))
        assertFalse(UserFolderBackupHelper.isSupportedBackupFileName(null))
    }

    @Test
    fun selectFilesToPrune_keepsLatestFiveFiles() {
        val newestFirst = listOf("f1.db", "f2.db", "f3.db", "f4.db", "f5.db", "f6.db", "f7.db")
        val pruned = UserFolderBackupHelper.selectFilesToPrune(newestFirst, maxKeep = 5)
        assertEquals(listOf("f6.db", "f7.db"), pruned)
    }

    @Test
    fun selectFilesToPrune_underLimit_returnsEmpty() {
        val newestFirst = listOf("f1.db", "f2.db", "f3.db")
        assertTrue(UserFolderBackupHelper.selectFilesToPrune(newestFirst, maxKeep = 5).isEmpty())
    }

    @Test
    fun isAutoBackupFileName_matchesAutoBackupsOnly() {
        assertTrue(UserFolderBackupHelper.isAutoBackupFileName("mmbackup_20261202_120000.db"))
        assertTrue(UserFolderBackupHelper.isAutoBackupFileName("MMBACKUP_20261202_120000.ENC"))
        assertFalse(UserFolderBackupHelper.isAutoBackupFileName("my_backup.db"))
        assertFalse(UserFolderBackupHelper.isAutoBackupFileName("FY2025_audit.enc"))
        assertFalse(UserFolderBackupHelper.isAutoBackupFileName("mmbackup_notes.txt"))
        assertFalse(UserFolderBackupHelper.isAutoBackupFileName(null))
    }
}
