package com.lineflash.pro.adb

import android.content.Context
import android.util.Base64
import java.io.File
import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PrivateKey
import java.security.Signature
import java.security.interfaces.RSAPrivateCrtKey
import java.security.interfaces.RSAPublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.RSAPublicKeySpec
import java.security.spec.X509EncodedKeySpec

class AdbKey(context: Context) {
    private val keyDir = File(context.filesDir, "adb").apply { mkdirs() }
    private val privFile = File(keyDir, "adbkey")
    private val pubFile = File(keyDir, "adbkey.pub")
    private var keyPair: KeyPair? = null

    val publicKey: ByteArray
        get() {
            ensureKey()
            return pubFile.readBytes()
        }

    val privateKey: PrivateKey
        get() {
            ensureKey()
            return checkNotNull(keyPair).private
        }

    @Synchronized
    private fun ensureKey() {
        if (keyPair != null) return
        if (privFile.exists()) {
            val private = KeyFactory.getInstance("RSA").generatePrivate(
                PKCS8EncodedKeySpec(privFile.readBytes()),
            )
            val public = (private as? RSAPrivateCrtKey)?.let { crt ->
                KeyFactory.getInstance("RSA").generatePublic(
                    RSAPublicKeySpec(crt.modulus, crt.publicExponent),
                )
            } ?: loadLegacyPublicKey()
            keyPair = KeyPair(public, private)
            pubFile.writeBytes(formatPubKey(public))
            return
        }

        val generator = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }
        val pair = generator.generateKeyPair()
        keyPair = pair
        privFile.writeBytes(pair.private.encoded)
        pubFile.writeBytes(formatPubKey(pair.public))
    }

    private fun loadLegacyPublicKey(): java.security.PublicKey {
        val encoded = pubFile.readText().substringBefore(' ')
        return KeyFactory.getInstance("RSA").generatePublic(
            X509EncodedKeySpec(Base64.decode(encoded, Base64.DEFAULT)),
        )
    }

    private fun formatPubKey(publicKey: java.security.PublicKey): ByteArray {
        val rsa = publicKey as? RSAPublicKey
            ?: throw IllegalArgumentException("ADB requires an RSA key")
        val modulus = rsa.modulus
        val words = modulus.bitLength().let { (it + 31) / 32 }.coerceAtLeast(1)
        val modulusBytes = littleEndianWords(modulus, words)
        val twoTo32 = BigInteger.ONE.shiftLeft(32)
        val lowWord = modulus.and(twoTo32.subtract(BigInteger.ONE))
        val n0inv = lowWord.modInverse(twoTo32).negate().and(twoTo32.subtract(BigInteger.ONE))
        val rr = BigInteger.ONE.shiftLeft(words * 64).mod(modulus)
        val rrBytes = littleEndianWords(rr, words)
        val exponent = rsa.publicExponent.toLong()

        val encoded = ByteBuffer.allocate(20 + words * 8).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(words)
            .putInt(n0inv.toInt())
            .put(modulusBytes)
            .put(rrBytes)
            .putInt(exponent.toInt())
            .array()
        return (Base64.encodeToString(encoded, Base64.NO_WRAP) + " LineFlashPro@android\n")
            .toByteArray(Charsets.UTF_8)
    }

    private fun littleEndianWords(value: BigInteger, words: Int): ByteArray {
        val result = ByteArray(words * 4)
        var remaining = value
        val mask = BigInteger.ONE.shiftLeft(32).subtract(BigInteger.ONE)
        for (index in 0 until words) {
            val word = remaining.and(mask).toInt()
            ByteBuffer.wrap(result, index * 4, 4).order(ByteOrder.LITTLE_ENDIAN).putInt(word)
            remaining = remaining.shiftRight(32)
        }
        return result
    }

    fun signToken(token: ByteArray): ByteArray {
        ensureKey()
        return Signature.getInstance("SHA1withRSA").run {
            initSign(privateKey)
            update(token)
            sign()
        }
    }
}
