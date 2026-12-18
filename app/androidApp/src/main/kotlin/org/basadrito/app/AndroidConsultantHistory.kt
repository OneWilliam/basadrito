package org.basadrito.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.basadrito.app.feature.tools.ConsultantHistoryStore

internal fun consultantAccountKey(accountId: String): String =
    MessageDigest.getInstance("SHA-256").digest(accountId.encodeToByteArray())
        .joinToString("") { "%02x".format(it.toInt() and 255) }

internal class AndroidConsultantHistory(context: Context) : ConsultantHistoryStore {
    private val directory = context.applicationContext.noBackupFilesDir

    private fun accountFile(accountId: String) =
        AtomicFile(File(directory, "consultant-history-${consultantAccountKey(accountId)}.bin"))

    private fun key(create: Boolean): SecretKey? {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        if (!create) return null
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
        }.generateKey()
    }

    override suspend fun read(accountId: String): String? = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val file = accountFile(accountId)
            val bytes = try {
                check(file.baseFile.length() <= LIMIT)
                file.readFully()
            } catch (notFound: java.io.FileNotFoundException) {
                if (file.baseFile.exists()) throw notFound
                return@synchronized null
            }
            check(bytes.size in 29..LIMIT && bytes[0] == VERSION)
            val cipher = Cipher.getInstance(TRANSFORMATION).apply {
                init(Cipher.DECRYPT_MODE, checkNotNull(key(create = false)), GCMParameterSpec(128, bytes.copyOfRange(1, 13)))
                updateAAD(accountId.encodeToByteArray())
            }
            val text = cipher.doFinal(bytes, 13, bytes.size - 13)
            try { text.decodeToString() } finally { text.fill(0) }
        }
    }

    fun delete(accountId: String) = synchronized(lock) {
        val file = accountFile(accountId)
        file.delete()
        check(!file.baseFile.exists())
    }

    override suspend fun write(accountId: String, json: String): Unit = withContext(Dispatchers.IO) {
        synchronized(lock) {
            if (json == "[]") {
                delete(accountId)
                return@synchronized
            }
            val file = accountFile(accountId)
            val cipher = Cipher.getInstance(TRANSFORMATION).apply {
                init(Cipher.ENCRYPT_MODE, checkNotNull(key(create = true)))
                updateAAD(accountId.encodeToByteArray())
            }
            val text = json.encodeToByteArray()
            val bytes = try { byteArrayOf(VERSION) + cipher.iv + cipher.doFinal(text) } finally { text.fill(0) }
            require(cipher.iv.size == 12 && bytes.size <= LIMIT)
            val output = file.startWrite()
            try {
                output.write(bytes)
                file.finishWrite(output)
            } catch (error: Exception) {
                file.failWrite(output)
                throw error
            }
        }
    }

    private companion object {
        val lock = Any()
        const val ALIAS = "org.basadrito.consultor-history.v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val LIMIT = 4 * 1024 * 1024
        const val VERSION: Byte = 1
    }
}
