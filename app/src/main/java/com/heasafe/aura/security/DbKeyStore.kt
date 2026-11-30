package com.heasafe.aura.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 数据库静态加密密钥管理：随机 passphrase 由 Android Keystore 的 AES-GCM 密钥包裹后落盘，
 * passphrase 本身不以明文存储；Keystore 密钥不可导出，提升本地数据静态安全。
 */
object DbKeyStore {
    private const val ALIAS = "aura-db-key"
    private const val FILE = "db.pass"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey?.let { return it }
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        kg.init(
            KeyGenParameterSpec.Builder(
                ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return kg.generateKey()
    }

    fun passphrase(context: Context): ByteArray = synchronized(this) {
        val f = File(context.filesDir, FILE)
        val k = key()
        if (f.exists()) {
            try {
                val blob = f.readBytes()
                val iv = blob.copyOfRange(0, 12)
                val ct = blob.copyOfRange(12, blob.size)
                return Cipher.getInstance("AES/GCM/NoPadding").apply {
                    init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, iv))
                }.doFinal(ct)
            } catch (_: Exception) {
                // 密钥文件损坏或 Keystore 密钥失效：旧库已永久不可解。
                // 若此时换新密钥而不动旧库，SQLCipher 永远打不开（每次启动崩）。
                // 站点可重新添加、日志非关键，删库重建是唯一可用的恢复路径。
                deleteEncryptedDatabases(context)
            }
        }
        return regenerate(f, k)
    }

    private fun deleteEncryptedDatabases(context: Context) {
        val dbDir = context.getDatabasePath("x").parentFile ?: return
        listOf("aura_enc.db", "aura_logs_enc.db").forEach { name ->
            listOf("", "-wal", "-shm", "-journal").forEach { suffix ->
                File(dbDir, name + suffix).delete()
            }
        }
    }

    private fun regenerate(f: File, k: SecretKey): ByteArray {
        val pass = SecureRandom().generateSeed(32)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, k) }
        val ct = c.doFinal(pass)
        // 原子写：先写临时文件再替换，中断不会留下半截密钥文件
        val tmp = File(f.parentFile, "$FILE.tmp")
        tmp.writeBytes(c.iv + ct)
        if (!tmp.renameTo(f)) tmp.delete()
        return pass
    }
}
