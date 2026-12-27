package com.fidluc.moneymanager.core.data.portability

import android.os.Build
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cryptographic and streaming I/O utilities for AES-256-GCM database backups.
 */
internal object BackupCryptoHelper {

    // 4-byte Magic Identifier for MoneyManager Encrypted database archives ("MMEN")
    private val ENCRYPTED_MAGIC = byteArrayOf(0x4D, 0x4D, 0x45, 0x4E)
    private const val ENCRYPTION_VERSION_SHA256: Byte = 1
    private const val ENCRYPTION_VERSION_SHA1_LEGACY: Byte = 2
    private const val PBKDF2_ITERATIONS_SHA256 = 100_000
    private const val PBKDF2_ITERATIONS_SHA1_LEGACY = 310_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_LENGTH_BYTES = 16
    private const val GCM_IV_LENGTH_BYTES = 12
    private const val GCM_TAG_LENGTH_BITS = 128
    const val BUFFER_SIZE = 64 * 1024 // 64 KB streaming buffer
    private val secureRandom = SecureRandom()

    fun encryptStream(
        sourceStream: InputStream,
        destStream: OutputStream,
        password: String,
        totalBytes: Long = 0L,
        onProgress: ((Float) -> Unit)? = null
    ) {
        val salt = ByteArray(SALT_LENGTH_BYTES).apply { secureRandom.nextBytes(this) }
        val iv = ByteArray(GCM_IV_LENGTH_BYTES).apply { secureRandom.nextBytes(this) }
        val encryptionVersion = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ENCRYPTION_VERSION_SHA256
        } else {
            ENCRYPTION_VERSION_SHA1_LEGACY
        }
        val key = deriveKey(password, salt, encryptionVersion)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val gcmSpec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
        cipher.init(Cipher.ENCRYPT_MODE, key, gcmSpec)

        // Write container header: MMEN (4 bytes) + version (1 byte) + salt (16 bytes) + iv (12 bytes)
        destStream.write(ENCRYPTED_MAGIC)
        destStream.write(byteArrayOf(encryptionVersion))
        destStream.write(salt)
        destStream.write(iv)

        val buffer = ByteArray(BUFFER_SIZE)
        val outBuffer = ByteArray(cipher.getOutputSize(BUFFER_SIZE))
        var read: Int
        var totalCopied = 0L

        while (sourceStream.read(buffer).also { read = it } != -1) {
            val outLen = cipher.update(buffer, 0, read, outBuffer, 0)
            if (outLen > 0) {
                destStream.write(outBuffer, 0, outLen)
            }
            totalCopied += read
            if (totalBytes > 0 && onProgress != null) {
                onProgress((totalCopied.toFloat() / totalBytes).coerceIn(0f, 1f))
            }
        }
        val finalBlock = cipher.doFinal()
        if (finalBlock != null && finalBlock.isNotEmpty()) {
            destStream.write(finalBlock)
        }
        destStream.flush()
    }

    /**
     * Streams an AES-256-GCM encrypted backup into [outputStream].
     *
     * Security contract: GCM authenticates the payload only when `cipher.doFinal()` runs at EOF,
     * so unauthenticated plaintext chunks are written during streaming. Callers MUST write to a
     * temporary file and invoke [secureWipeAndDelete] on any thrown exception.
     */
    fun decryptStream(
        inputStream: InputStream,
        outputStream: OutputStream,
        password: String,
        totalBytes: Long = 0L,
        onProgress: ((Float) -> Unit)? = null
    ) {
        val magic = ByteArray(4)
        if (readFully(inputStream, magic) != 4 || !magic.contentEquals(ENCRYPTED_MAGIC)) {
            throw IllegalArgumentException("Not an encrypted Money Manager backup (missing MMEN signature).")
        }

        val version = inputStream.read()
        if (version != ENCRYPTION_VERSION_SHA256.toInt() &&
            version != ENCRYPTION_VERSION_SHA1_LEGACY.toInt()
        ) {
            throw IllegalArgumentException("Unsupported encrypted backup version: $version")
        }

        val salt = ByteArray(SALT_LENGTH_BYTES)
        if (readFully(inputStream, salt) != SALT_LENGTH_BYTES) {
            throw IllegalArgumentException("Corrupted backup: salt is truncated.")
        }

        val iv = ByteArray(GCM_IV_LENGTH_BYTES)
        if (readFully(inputStream, iv) != GCM_IV_LENGTH_BYTES) {
            throw IllegalArgumentException("Corrupted backup: IV is truncated.")
        }

        val key = deriveKey(password, salt, version.toByte())
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val gcmSpec = GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv)
        cipher.init(Cipher.DECRYPT_MODE, key, gcmSpec)

        val buffer = ByteArray(BUFFER_SIZE)
        val outBuffer = ByteArray(cipher.getOutputSize(BUFFER_SIZE))
        var read: Int
        var totalCopied = 0L

        try {
            while (inputStream.read(buffer).also { read = it } != -1) {
                val outLen = cipher.update(buffer, 0, read, outBuffer, 0)
                if (outLen > 0) {
                    outputStream.write(outBuffer, 0, outLen)
                    totalCopied += outLen
                }
                if (totalBytes > 0 && onProgress != null) {
                    onProgress((totalCopied.toFloat() / totalBytes).coerceIn(0f, 1f))
                }
            }
            val finalBytes = cipher.doFinal()
            if (finalBytes != null && finalBytes.isNotEmpty()) {
                outputStream.write(finalBytes)
            }
            outputStream.flush()
        } catch (e: Exception) {
            throw IllegalArgumentException(
                "Decryption failed. Incorrect password or damaged file.",
                e
            )
        }
    }

    private fun deriveKey(password: String, salt: ByteArray, version: Byte): SecretKeySpec {
        val (algorithm, iterations) = when (version) {
            ENCRYPTION_VERSION_SHA256 -> {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                    throw IllegalArgumentException(
                        "This backup requires Android 8.0+ (PBKDF2WithHmacSHA256) to decrypt."
                    )
                }
                "PBKDF2WithHmacSHA256" to PBKDF2_ITERATIONS_SHA256
            }

            ENCRYPTION_VERSION_SHA1_LEGACY -> {
                "PBKDF2WithHmacSHA1" to PBKDF2_ITERATIONS_SHA1_LEGACY
            }

            else -> throw IllegalArgumentException("Unsupported encrypted backup version: $version")
        }
        val factory = SecretKeyFactory.getInstance(algorithm)
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, KEY_LENGTH_BITS)
        return try {
            val secretKey = factory.generateSecret(spec)
            SecretKeySpec(secretKey.encoded, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    private fun readFully(inputStream: InputStream, buffer: ByteArray): Int {
        var offset = 0
        while (offset < buffer.size) {
            val read = inputStream.read(buffer, offset, buffer.size - offset)
            if (read == -1) break
            offset += read
        }
        return offset
    }

    fun copyStreamBounded(
        inputStream: InputStream,
        destFile: File,
        maxBytes: Long = 100L * 1024L * 1024L
    ): Long {
        var totalBytes = 0L
        try {
            FileOutputStream(destFile).use { out ->
                val buffer = ByteArray(BUFFER_SIZE)
                var read: Int
                while (inputStream.read(buffer).also { read = it } != -1) {
                    totalBytes += read
                    if (totalBytes > maxBytes) {
                        throw IllegalArgumentException(
                            "Backup file exceeds the ${maxBytes / (1024L * 1024L)} MB safety limit."
                        )
                    }
                    out.write(buffer, 0, read)
                }
                out.flush()
            }
            return totalBytes
        } catch (e: Exception) {
            secureWipeAndDelete(destFile)
            throw e
        }
    }

    fun copyStream(
        sourceStream: InputStream,
        destStream: OutputStream,
        totalBytes: Long = 0L,
        onProgress: ((Float) -> Unit)? = null
    ) {
        val buffer = ByteArray(BUFFER_SIZE)
        var read: Int
        var totalCopied = 0L

        while (sourceStream.read(buffer).also { read = it } != -1) {
            destStream.write(buffer, 0, read)
            totalCopied += read
            if (totalBytes > 0 && onProgress != null) {
                onProgress((totalCopied.toFloat() / totalBytes).coerceIn(0f, 1f))
            }
        }
        destStream.flush()
    }

    fun isStreamEncrypted(inputStream: InputStream): Boolean {
        return try {
            val magic = ByteArray(4)
            readFully(inputStream, magic) == 4 && magic.contentEquals(ENCRYPTED_MAGIC)
        } catch (_: Exception) {
            false
        }
    }

    fun isEncryptedArchive(file: File): Boolean {
        return !(!file.exists() || file.length() < 33) && try {
            FileInputStream(file).use { isStreamEncrypted(it) }
        } catch (_: Exception) {
            false
        }
    }

    fun secureWipeAndDelete(file: File) {
        try {
            if (file.exists() && file.isFile) {
                val length = file.length()
                if (length > 0) {
                    RandomAccessFile(file, "rw").use { raf ->
                        val zeroBuffer = ByteArray(65536)
                        var written = 0L
                        while (written < length) {
                            val toWrite = minOf(zeroBuffer.size.toLong(), length - written).toInt()
                            raf.write(zeroBuffer, 0, toWrite)
                            written += toWrite
                        }
                        raf.fd.sync()
                    }
                }
                file.delete()
            }
        } catch (_: Exception) {
            file.delete()
        }
    }
}
