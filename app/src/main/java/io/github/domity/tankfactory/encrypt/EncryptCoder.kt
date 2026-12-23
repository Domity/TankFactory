package io.github.domity.tankfactory.encrypt

import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

fun ByteArray?.wipe(): ByteArray? {
    this?.fill(0)
    return null
}

fun CharArray?.wipe(): CharArray? {
    this?.fill('\u0000')
    return null
}

object EncryptCoder {
    private const val SALT_SIZE = 16
    private const val HEADER_SIZE = 44
    private const val ALPHABET =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789!@#%^&*()-_=+[]{}|;:,.<>?/~"
    private val random = SecureRandom()

    init {
        System.loadLibrary("tankfactory")
    }

    private external fun process(
        data: ByteArray,
        offset: Int,
        header: ByteArray,
        key: ByteArray,
        encrypt: Boolean,
    ): Boolean

    private fun deriveKey(password: CharArray, header: ByteArray): ByteArray {
        val spec = PBEKeySpec(password, header.copyOf(SALT_SIZE), 600000, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
            .also { spec.clearPassword() }
    }

    fun generatePassword() = CharArray(20) { ALPHABET[random.nextInt(ALPHABET.length)] }

    fun encrypt(data: ByteArray, password: CharArray): ByteArray {
        val packet = ByteArray(HEADER_SIZE + data.size)
        ByteArray(28).also(random::nextBytes).copyInto(packet)
        data.copyInto(packet, HEADER_SIZE)
        val key = deriveKey(password, packet)
        process(packet, HEADER_SIZE, packet, key, true)
        key.fill(0)
        return packet
    }

    fun decrypt(packet: ByteArray, password: CharArray): ByteArray? {
        if (packet.size <= HEADER_SIZE) return null
        val data = packet.copyOfRange(HEADER_SIZE, packet.size)
        val key = deriveKey(password, packet)
        val valid = process(data, 0, packet, key, false)
        key.fill(0)
        return if (valid) data else null
    }
}
