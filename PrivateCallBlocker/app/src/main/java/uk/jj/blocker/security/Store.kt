// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.KeyStore
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Seals the data key with a key that never leaves this phone's security chip. */
interface DeviceSeal {
    fun seal(data: ByteArray): ByteArray
    fun open(sealed: ByteArray): ByteArray
    fun forget()
}

/**
 * A key held in the phone's secure hardware. The faster of the two kinds is used, because a ringing call can't wait.
 *
 * It is deliberately NOT marked "only while unlocked": calls arrive while the phone is locked, and on Android 12 to 14 a
 * key marked that way is deleted for good if the owner removes their screen lock.
 */
class ChipSeal(private val alias: String) : DeviceSeal {
    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun key(create: Boolean): SecretKey {
        (store().getKey(alias, null) as? SecretKey)?.let { return it }
        check(create) { "The security chip's key is missing." }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256)
            .setRandomizedEncryptionRequired(true).build()
        g.init(spec); return g.generateKey()
    }

    override fun seal(data: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key(true)) }
        require(c.iv.size == 12); return c.iv + c.doFinal(data)
    }
    override fun open(sealed: ByteArray): ByteArray {
        require(sealed.size > 28) { "The saved key is damaged." }
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(false), GCMParameterSpec(128, sealed, 0, 12)) }
        return c.doFinal(sealed, 12, sealed.size - 12)
    }
    override fun forget() { runCatching { store().deleteEntry(alias) } }
}

/** Writes a file so that it is either fully replaced or left as it was. */
internal fun atomicWrite(target: File, bytes: ByteArray) {
    target.parentFile?.mkdirs()
    val part = File(target.parentFile, "${target.name}-${UUID.randomUUID()}.partial")
    try {
        FileOutputStream(part).use { it.write(bytes); it.fd.sync() }
        Files.move(part.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    } finally { part.delete() }
}

/**
 * One encrypted file holding everything the app knows. AES-256-GCM under a random data key, which is itself
 * sealed by the security chip, so the files are useless if copied off this phone.
 */
class SecureFile(private val dir: File, private val seal: DeviceSeal) {
    class Unreadable(cause: Throwable) : Exception("The saved list can't be read on this phone.", cause)

    private val random = SecureRandom()
    private val keyFile get() = File(dir, "data.key")
    private val dataFile get() = File(dir, "data.bin")
    private var key: ByteArray? = null

    private fun dataKey(create: Boolean): ByteArray = key ?: run {
        if (keyFile.exists()) seal.open(keyFile.readBytes()).also { require(it.size == 32) }
        else { check(create && !dataFile.exists()) { "The key file is missing." }; ByteArray(32).also { random.nextBytes(it); atomicWrite(keyFile, seal.seal(it)) } }
    }.also { key = it }

    /** Null when nothing has been saved yet. Never treats a damaged file as an empty one. */
    @Synchronized fun read(): ByteArray? {
        if (Files.notExists(dataFile.toPath())) return null
        try {
            val k = dataKey(false); val b = dataFile.readBytes(); require(b.size >= 28)
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, SecretKeySpec(k, "AES"), GCMParameterSpec(128, b, 0, 12)); updateAAD(AAD) }
            return c.doFinal(b, 12, b.size - 12)
        } catch (e: Exception) { throw Unreadable(e) }
    }

    @Synchronized fun write(data: ByteArray) {
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, SecretKeySpec(dataKey(true), "AES"), GCMParameterSpec(128, iv)); updateAAD(AAD) }
        atomicWrite(dataFile, iv + c.doFinal(data))
    }

    /** Destroys the key first, so even a file that can't be deleted can never be opened again. */
    @Synchronized fun erase() { seal.forget(); key?.fill(0); key = null; keyFile.delete(); dataFile.delete() }

    private companion object { val AAD = "call-blocker-data-v1".toByteArray() }
}
