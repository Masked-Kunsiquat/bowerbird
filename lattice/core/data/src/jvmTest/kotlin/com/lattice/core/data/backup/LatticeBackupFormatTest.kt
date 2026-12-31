package com.lattice.core.data.backup

import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import shared.backup.BackupLock

/** What makes an encrypted backup Lattice's: the rest of the format is tested in `shared/backup`. */
class LatticeBackupFormatTest {
    /**
     * The first member's name and first line are how a backup is known for Lattice's, in every version. The stored
     * text is what 0.6.0 writes; words after the first line may change, together with it.
     */
    @Test fun theReadableMemberIsWhatEarlierVersionsWrote() {
        val locks = BackupLock(workFactor = 4).make("correct horse battery staple", "7K3M-9QXT-2VBH-WN5R-C8JD-P4GF")
        val file = ByteArrayOutputStream().also { out -> latticeBackupFormat.write(out, locks).use { it.write(ByteArray(10)) } }.toByteArray()
        ZipInputStream(file.inputStream()).use { zip ->
            assertEquals("lattice-encrypted-backup.txt", zip.nextEntry.name)
            assertEquals(javaClass.getResource("/backup-format/lattice-encrypted-backup.txt")!!.readText(), zip.readBytes().decodeToString())
        }
    }
}
