package shared.backup

import java.io.EOFException
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.PipedInputStream
import java.io.PipedOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kage.Age
import kage.crypto.mlkem.MlKem768X25519Recipient
import kotlin.concurrent.thread
import kotlin.coroutines.cancellation.CancellationException

/**
 * An encrypted backup being read: a zip of four members, in this order (#195). [password] and
 * [recoveryCode] are the locked copies of its key, for [BackupLock.open]; [open] then gives what is
 * inside, an ordinary backup.
 */
class LockedBackup internal constructor(val password: ByteArray, val recoveryCode: ByteArray, private val zip: ZipInputStream) {
    /**
     * Gives [read] the backup inside, decrypted. age confirms each 64 KB before it is handed on, so
     * nothing altered reaches [read]; a missing end only shows at the end, so whatever [read] leaves
     * is read too. A result is therefore only returned for a whole file: **act on it after, not in, [read].**
     *
     * Can be called once. Throws [BackupLockException] if the file is damaged, cut short, or not made for [key].
     * The file itself stays open: it belongs to the caller.
     */
    suspend fun <T> open(key: BackupKey, read: suspend (InputStream) -> T): T = try {
        openWhole(key, read)
    } finally {
        zip.close()
    }

    private suspend fun <T> openWhole(key: BackupKey, read: suspend (InputStream) -> T): T {
        DecryptedStream(key, zip).use { plain ->
            val result = try {
                read(plain)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A reader stumbling over a cut-off end is the file's fault, not its own.
                plain.failure?.let { throw it }
                throw e
            }
            val rest = ByteArray(BUFFER)
            while (plain.read(rest) >= 0) {
                // only to reach the end
            }
            damagedUnless { zip.nextEntry == null }
            return result
        }
    }

    companion object {
        const val PASSWORD = "key-password.age"
        const val RECOVERY_CODE = "key-recovery-code.age"
        const val DATA = "backup.zip.age"
        private const val BUFFER = 64 * 1024
    }
}

/**
 * One app's encrypted backups: the same in both apps but for the first member, which anyone can read
 * and which says whose file it is.
 *
 * @param name lowercase with dashes, such as `lattice-encrypted-backup`: names the first member, and
 *   opens its first line, before the format's number. **Never change an app's: its older files would no longer open.**
 * @param readMe what the file is, and how to open it with nothing but age. The rest of the first member.
 */
class LockedBackupFormat(private val name: String, private val readMe: String) {
    init {
        require(NAME.matches(name))
    }

    /** The name of the one member that isn't encrypted. */
    val marker = "$name.txt"

    /** Whether [input] starts as an encrypted backup does. Leaves it where it was; it must support `mark`. */
    fun isLocked(input: InputStream): Boolean {
        require(input.markSupported())
        input.mark(ENTRY_HEADER + marker.length)
        val head = ByteArray(ENTRY_HEADER + marker.length)
        var n = 0
        while (n < head.size) {
            val r = input.read(head, n, head.size - n)
            if (r < 0) break
            n += r
        }
        input.reset()
        return n == head.size && head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte() &&
            String(head, ENTRY_HEADER, marker.length, Charsets.US_ASCII) == marker
    }

    /**
     * Reads up to the encrypted data. Throws [BackupLockException] for a file that is not whole
     * or not in order, and with [BackupLockProblem.NEWER_VERSION] for one a later version made.
     */
    fun read(input: InputStream): LockedBackup {
        val zip = ZipInputStream(KeptOpenInput(input))
        val firstLine = small(zip, marker).decodeToString().lineSequence().first().trim().split(' ')
        val version = firstLine.getOrNull(1)?.toIntOrNull()
        damagedUnless { firstLine.first() == name && firstLine.size == 2 && version != null && version > 0 }
        if (version != VERSION) throw BackupLockException(BackupLockProblem.NEWER_VERSION, version = version)
        val password = small(zip, LockedBackup.PASSWORD)
        val recoveryCode = small(zip, LockedBackup.RECOVERY_CODE)
        entry(zip, LockedBackup.DATA)
        return LockedBackup(password, recoveryCode, zip)
    }

    /**
     * A stream that encrypts what is written to it for [locks]' public half, into an encrypted
     * backup on [out]. Closing it finishes the file and closes [out]; a file not closed can't be opened.
     */
    fun write(out: OutputStream, locks: BackupLocks): OutputStream {
        val zip = ZipOutputStream(out)
        // Encrypted data does not get smaller: level 0 only wraps it.
        zip.setLevel(0)
        val readable = "$name $VERSION\n\n$readMe\n".toByteArray()
        for ((member, bytes) in listOf(marker to readable, LockedBackup.PASSWORD to locks.password, LockedBackup.RECOVERY_CODE to locks.recoveryCode)) {
            zip.putNextEntry(ZipEntry(member))
            zip.write(bytes)
            zip.closeEntry()
        }
        zip.putNextEntry(ZipEntry(LockedBackup.DATA))
        val age = Age.encryptStream(listOf(MlKem768X25519Recipient.decode(locks.publicHalf)), KeptOpen(zip))
        return object : OutputStream() {
            private var closed = false

            override fun write(b: Int) = age.write(b)

            override fun write(b: ByteArray, off: Int, len: Int) = age.write(b, off, len)

            override fun close() {
                if (closed) return
                closed = true
                zip.use {
                    age.close()
                    zip.closeEntry()
                }
            }
        }
    }

    private companion object {
        const val VERSION = 1
        const val SMALL = 64 * 1024
        val NAME = Regex("[a-z]+(-[a-z]+)*")

        /** A zip entry's header before its name. */
        const val ENTRY_HEADER = 30

        private fun entry(zip: ZipInputStream, name: String) = damagedUnless {
            val entry = zip.nextEntry
            entry != null && !entry.isDirectory && entry.name == name
        }

        private fun small(zip: ZipInputStream, name: String): ByteArray {
            entry(zip, name)
            var bytes = ByteArray(0)
            damagedUnless {
                bytes = ByteArray(SMALL + 1)
                var n = 0
                while (n < bytes.size) {
                    val r = zip.read(bytes, n, bytes.size - n)
                    if (r < 0) break
                    n += r
                }
                bytes = bytes.copyOf(n)
                n <= SMALL
            }
            return bytes
        }
    }
}

/** Runs [check]; false, or an error that is the zip's own, is a damaged file. Any other error passes through. */
private fun damagedUnless(check: () -> Boolean) {
    val whole = try {
        check()
    } catch (e: ZipException) {
        throw BackupLock.damaged(e)
    } catch (e: EOFException) {
        throw BackupLock.damaged(e)
    } catch (e: IllegalArgumentException) {
        // ZipInputStream's answer to a malformed entry name.
        throw BackupLock.damaged(e)
    }
    if (!whole) throw BackupLock.damaged()
}

/** Passes everything on but [close], for a library that closes what it is given. */
private class KeptOpen(out: OutputStream) : FilterOutputStream(out) {
    override fun write(b: ByteArray, off: Int, len: Int) = out.write(b, off, len)

    override fun close() = Unit
}

/** The same for a stream that is read. */
private class KeptOpenInput(input: InputStream) : FilterInputStream(input) {
    override fun close() = Unit
}

/**
 * [locked] decrypted with [key], to be read as it comes. The library only writes decrypted data out,
 * so it runs on its own thread and hands it over through a pipe. After the last byte, or if anything
 * was wrong, [read] throws the reason instead of reporting an end: a cut-off file is never taken for a whole one.
 */
private class DecryptedStream(key: BackupKey, locked: InputStream) : InputStream() {
    private val pipe = PipedInputStream(PIPE)

    /** Why it stopped early. Set before the pipe is closed, so a reader that sees the end sees this too. */
    @Volatile var failure: Exception? = null
        private set

    private val worker = PipedOutputStream(pipe).let { out ->
        thread(isDaemon = true, name = "backup-unlock") {
            try {
                Age.decryptStream(listOf(key.identity), KeptOpenInput(locked), Prompt(out))
            } catch (e: Exception) {
                failure = if (e is IOException && e !is ZipException && e !is EOFException) e else BackupLock.damaged(e)
            } finally {
                out.close()
            }
        }
    }

    override fun read(): Int = pipe.read().also { if (it < 0) endOrThrow() }

    override fun read(b: ByteArray, off: Int, len: Int): Int = pipe.read(b, off, len).also { if (it < 0) endOrThrow() }

    private fun endOrThrow() {
        failure?.let { throw it }
    }

    /**
     * Stops the worker if it is still going and waits for it, so nothing reads the file after this. A read
     * of the file that is under way is waited for, as when an ordinary backup is read.
     */
    override fun close() {
        pipe.close()
        worker.join()
    }

    /** A pipe wakes its reader only when full or flushed: without the flush the reader sleeps for up to a second. */
    private class Prompt(out: OutputStream) : FilterOutputStream(out) {
        override fun write(b: ByteArray, off: Int, len: Int) {
            out.write(b, off, len)
            out.flush()
        }

        // The library closes this before a failure could be noted; the worker closes the pipe itself.
        override fun close() = Unit
    }

    private companion object {
        const val PIPE = 256 * 1024
    }
}
