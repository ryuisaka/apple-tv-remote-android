package com.ryuisaka.appletvremote.protocol

import org.bouncycastle.crypto.digests.SHA512Digest
import org.bouncycastle.crypto.generators.HKDFBytesGenerator
import org.bouncycastle.crypto.modes.ChaCha20Poly1305
import org.bouncycastle.crypto.params.AEADParameters
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.params.HKDFParameters
import org.bouncycastle.crypto.params.KeyParameter
import org.bouncycastle.crypto.params.X25519PrivateKeyParameters
import org.bouncycastle.crypto.params.X25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Self-contained cryptographic primitives via BouncyCastle 1.77 so pairing and transport
 * encryption work identically across all Android API levels (API 26 through API 36).
 */
object HapCrypto {
    private val secureRandom = SecureRandom()

    fun randomBytes(size: Int): ByteArray = ByteArray(size).also { secureRandom.nextBytes(it) }

    fun sha512(vararg parts: ByteArray): ByteArray {
        val md = MessageDigest.getInstance("SHA-512")
        for (p in parts) md.update(p)
        return md.digest()
    }

    fun hkdfSha512(ikm: ByteArray, salt: String, info: String, length: Int = 32): ByteArray {
        val hkdf = HKDFBytesGenerator(SHA512Digest())
        val saltBytes = if (salt.isEmpty()) null else salt.toByteArray(Charsets.UTF_8)
        val infoBytes = info.toByteArray(Charsets.UTF_8)
        hkdf.init(HKDFParameters(ikm, saltBytes, infoBytes))
        val out = ByteArray(length)
        hkdf.generateBytes(out, 0, length)
        return out
    }

    fun hapLabelNonce(label8Bytes: String): ByteArray {
        val labelBytes = label8Bytes.toByteArray(Charsets.UTF_8)
        require(labelBytes.size == 8) { "HAP nonce label must be 8 bytes" }
        val nonce = ByteArray(12)
        System.arraycopy(labelBytes, 0, nonce, 4, 8)
        return nonce
    }

    fun counterNonceLe(seq: Long): ByteArray {
        val nonce = ByteArray(12)
        ByteBuffer.wrap(nonce, 0, 8).order(ByteOrder.LITTLE_ENDIAN).putLong(seq)
        return nonce
    }

    fun chacha20Poly1305Encrypt(
        key: ByteArray,
        nonce12: ByteArray,
        plaintext: ByteArray,
        aad: ByteArray = ByteArray(0)
    ): ByteArray {
        val cipher = ChaCha20Poly1305()
        val params = AEADParameters(KeyParameter(key), 128, nonce12, aad)
        cipher.init(true, params)
        val out = ByteArray(cipher.getOutputSize(plaintext.size))
        val len = cipher.processBytes(plaintext, 0, plaintext.size, out, 0)
        cipher.doFinal(out, len)
        return out
    }

    fun chacha20Poly1305Decrypt(
        key: ByteArray,
        nonce12: ByteArray,
        ciphertextWithTag: ByteArray,
        aad: ByteArray = ByteArray(0)
    ): ByteArray {
        val cipher = ChaCha20Poly1305()
        val params = AEADParameters(KeyParameter(key), 128, nonce12, aad)
        cipher.init(false, params)
        val out = ByteArray(cipher.getOutputSize(ciphertextWithTag.size))
        val len = cipher.processBytes(ciphertextWithTag, 0, ciphertextWithTag.size, out, 0)
        cipher.doFinal(out, len)
        return out
    }

    fun generateEd25519KeyPair(): Pair<ByteArray, ByteArray> {
        val priv = Ed25519PrivateKeyParameters(secureRandom)
        val pub = priv.generatePublicKey()
        return priv.encoded to pub.encoded
    }

    fun ed25519Sign(privateKey32: ByteArray, message: ByteArray): ByteArray {
        val signer = Ed25519Signer()
        signer.init(true, Ed25519PrivateKeyParameters(privateKey32, 0))
        signer.update(message, 0, message.size)
        return signer.generateSignature()
    }

    fun ed25519Verify(publicKey32: ByteArray, message: ByteArray, signature64: ByteArray): Boolean {
        return try {
            val signer = Ed25519Signer()
            signer.init(false, Ed25519PublicKeyParameters(publicKey32, 0))
            signer.update(message, 0, message.size)
            signer.verifySignature(signature64)
        } catch (_: Exception) {
            false
        }
    }

    fun generateX25519KeyPair(): Pair<ByteArray, ByteArray> {
        val priv = X25519PrivateKeyParameters(secureRandom)
        val pub = priv.generatePublicKey()
        return priv.encoded to pub.encoded
    }

    fun x25519SharedSecret(privateKey32: ByteArray, peerPublicKey32: ByteArray): ByteArray {
        val priv = X25519PrivateKeyParameters(privateKey32, 0)
        val pub = X25519PublicKeyParameters(peerPublicKey32, 0)
        val secret = ByteArray(32)
        priv.generateSecret(pub, secret, 0)
        return secret
    }
}
