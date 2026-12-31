// SPDX-License-Identifier: GPL-3.0-only
// Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.

package uk.jj.blocker.security

import java.io.IOException
import java.nio.ByteBuffer
import java.nio.CharBuffer
import java.security.SecureRandom
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Locks data with a password: Argon2id, then AES-256-GCM. Used for backup files.
 * Layout: salt 16 | memory, passes, lanes 12 | nonce 12 | sealed data.
 */
object PasswordBox {
    class Wrong : IllegalArgumentException("Wrong password")
    class NoMemory : IOException("Not enough free memory")

    /** 64 MB and 3 passes, or 32 MB and 4 passes on a phone short of memory. */
    internal var choices = listOf(Argon2.Params(65536, 3, 1), Argon2.Params(32768, 4, 1))
    private val random = SecureRandom()

    private fun key(password: CharArray, salt: ByteArray, p: Argon2.Params): SecretKeySpec {
        val bb = Charsets.UTF_8.encode(CharBuffer.wrap(password)); val pw = ByteArray(bb.remaining()).also { bb.get(it) }
        val k = try { Argon2.hash(pw, salt, p, 32) } catch (_: OutOfMemoryError) { throw NoMemory() } finally { pw.fill(0); if (bb.hasArray()) bb.array().fill(0) }
        return try { SecretKeySpec(k, "AES") } finally { k.fill(0) }
    }
    fun seal(data: ByteArray, password: CharArray, purpose: String): ByteArray {
        val salt = ByteArray(16).also { random.nextBytes(it) }
        for (p in choices) {
            val k = try { key(password, salt, p) } catch (_: NoMemory) { System.gc(); continue }
            val head = salt + ByteBuffer.allocate(12).putInt(p.memoryKb).putInt(p.iterations).putInt(p.parallelism).array(); val iv = ByteArray(12).also { random.nextBytes(it) }
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, k, GCMParameterSpec(128, iv)); updateAAD(purpose.toByteArray()); updateAAD(head) }
            return head + iv + c.doFinal(data)
        }
        throw NoMemory()
    }
    fun open(box: ByteArray, password: CharArray, purpose: String): ByteArray {
        require(box.size > 56) { "Damaged" }; val head = box.copyOfRange(0, 28); val b = ByteBuffer.wrap(head, 16, 12); val m = b.int; val t = b.int; val l = b.int
        require(m in 8192..262_144 && t in 1..10 && l in 1..4) { "Unsupported settings" }
        val k = key(password, head.copyOfRange(0, 16), Argon2.Params(m, t, l))
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, box, 28, 12)); updateAAD(purpose.toByteArray()); updateAAD(head) }
        return try { c.doFinal(box, 40, box.size - 40) } catch (_: AEADBadTagException) { throw Wrong() }
    }
}

/** A rough guide to how hard a password is to guess, from 0 (too weak to use) to 3 (strong). */
object Strength {
    const val MIN = 8
    private val common = setOf("password", "passw0rd", "12345678", "123456789", "1234567890", "qwerty", "qwertyuiop", "letmein", "iloveyou", "welcome", "football", "liverpool", "arsenal", "chelsea", "sunshine", "princess", "superman", "whatever", "callblocker", "samsung", "android")
    private val rows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm", "01234567890", "abcdefghijklmnopqrstuvwxyz")
    fun of(pw: String): Int {
        if (pw.length < MIN) return 0; val low = pw.lowercase()
        var pool = 0; if (pw.any { it.isLowerCase() }) pool += 26; if (pw.any { it.isUpperCase() }) pool += 26; if (pw.any { it.isDigit() }) pool += 10; if (pw.any { !it.isLetterOrDigit() }) pool += 33
        var bits = pw.length * (Math.log(pool.coerceAtLeast(10).toDouble()) / Math.log(2.0)); val kinds = low.toSet().size
        if (kinds <= 2) bits = 5.0 else if (kinds < pw.length / 2) bits *= 0.6
        for (r in rows) for (n in 4..r.length) for (i in 0..r.length - n) { val run = r.substring(i, i + n); if (run in low || run.reversed() in low) bits -= n * 2.5 }
        if (low in common || low.filter { it.isLetter() } in common) bits = minOf(bits, 14.0) else for (w in common) if (w in low) bits -= w.length * 3.0
        // Whole words are far easier to guess than their length suggests, so each one counts for about 14 bits.
        val words = low.split(Regex("[^\\p{L}]+")).filter { it.length > 2 }; val vowels = low.count { it in "aeiouy" }.toDouble() / low.count { it.isLetter() }.coerceAtLeast(1)
        if (low.all { it.isLetter() || it in " -_.," } && vowels in 0.2..0.65) bits = minOf(bits, if (words.size > 1) words.size * 14.5 else maxOf(28.0, pw.length / 6 * 14.5))
        if (Regex("(19|20)\\d\\d").containsMatchIn(low)) bits -= 6
        return when { bits < 26 -> 0; bits < 40 -> 1; bits < 56 -> 2; else -> 3 }
    }
}
