package com.ryuisaka.appletvremote.protocol

import java.math.BigInteger

/**
 * HomeKit Accessory Protocol (HAP) SRP-6a client (3072-bit RFC 5054 group + SHA-512).
 */
class HapSrpClient {

    companion object {
        const val GROUP_BYTES = 384
        private const val USERNAME = "Pair-Setup"

        // RFC 5054 3072-bit safe prime
        private val N_HEX = (
            "FFFFFFFFFFFFFFFFC90FDAA22168C234C4C6628B80DC1CD129024E08" +
            "8A67CC74020BBEA63B139B22514A08798E3404DDEF9519B3CD3A431B" +
            "302B0A6DF25F14374FE1356D6D51C245E485B576625E7EC6F44C42E9" +
            "A637ED6B0BFF5CB6F406B7EDEE386BFB5A899FA5AE9F24117C4B1FE6" +
            "49286651ECE45B3DC2007CB8A163BF0598DA48361C55D39A69163FA8" +
            "FD24CF5F83655D23DCA3AD961C62F356208552BB9ED529077096966D" +
            "670C354E4ABC9804F1746C08CA18217C32905E462E36CE3BE39E772C" +
            "180E86039B2783A2EC07A28FB5C55DF06F4C52C9DE2BCBF695581718" +
            "3995497CEA956AE515D2261898FA051015728E5A8AAAC42DAD33170D" +
            "04507A33A85521ABDF1CBA64ECFB850458DBEF0A8AEA71575D060C7D" +
            "B3970F85A6E1E4C7ABF5AE8CDB0933D71E8C94E04A25619DCEE3D226" +
            "1AD2EE6BF12FFA06D98A0864D87602733EC86A64521F2B18177B200C" +
            "BBE117577A615D6C770988C0BAD946E208E24FA074E5AB3143DB5BFC" +
            "E0FD108E4B82D120A93AD2CAFFFFFFFFFFFFFFFF"
        )

        val N = BigInteger(N_HEX, 16)
        val G = BigInteger.valueOf(5L)

        fun toPaddedBytes(num: BigInteger, length: Int = GROUP_BYTES): ByteArray {
            val raw = toMinimalUnsignedBytes(num)
            if (raw.size == length) return raw
            if (raw.size > length) return raw.copyOfRange(raw.size - length, raw.size)
            val padded = ByteArray(length)
            System.arraycopy(raw, 0, padded, length - raw.size, raw.size)
            return padded
        }

        fun toMinimalUnsignedBytes(num: BigInteger): ByteArray {
            if (num == BigInteger.ZERO) return byteArrayOf(0)
            val bytes = num.toByteArray()
            return if (bytes.size > 1 && bytes[0].toInt() == 0) {
                bytes.copyOfRange(1, bytes.size)
            } else {
                bytes
            }
        }
    }

    private val privateA: BigInteger
    val publicABytes: ByteArray
    private val publicA: BigInteger

    private var saltBytes: ByteArray = ByteArray(0)
    private var serverPublicBBytes: ByteArray = ByteArray(0)
    private var serverPublicB: BigInteger = BigInteger.ZERO
    var sessionKeyK: ByteArray = ByteArray(0)
        private set

    init {
        // Choose private 'a' so that public 'A' has MSB != 0 (384 bytes minimal and padded alike)
        var candidatePriv: BigInteger
        var candidatePub: BigInteger
        var candidateBytes: ByteArray
        do {
            candidatePriv = BigInteger(1, HapCrypto.randomBytes(32))
            candidatePub = G.modPow(candidatePriv, N)
            candidateBytes = toMinimalUnsignedBytes(candidatePub)
        } while (candidateBytes.size != GROUP_BYTES)

        privateA = candidatePriv
        publicA = candidatePub
        publicABytes = candidateBytes
    }

    fun setServerChallenge(salt: ByteArray, serverBBytes: ByteArray) {
        val bInt = BigInteger(1, serverBBytes)
        if (bInt.mod(N) == BigInteger.ZERO) {
            throw IllegalArgumentException("Invalid SRP server public key B")
        }
        saltBytes = salt
        serverPublicBBytes = serverBBytes
        serverPublicB = bInt
    }

    fun computeClientProof(pin: String): ByteArray {
        val nPadded = toPaddedBytes(N, GROUP_BYTES)
        val gPadded = toPaddedBytes(G, GROUP_BYTES)
        val gMinimal = toMinimalUnsignedBytes(G) // 0x05

        // k = H(N | PAD(g))
        val k = BigInteger(1, HapCrypto.sha512(nPadded, gPadded))

        // u = H(PAD(A) | PAD(B))
        val u = BigInteger(1, HapCrypto.sha512(toPaddedBytes(publicA, GROUP_BYTES), toPaddedBytes(serverPublicB, GROUP_BYTES)))

        // x = H(s | H(I | ":" | P))
        val userPassHash = HapCrypto.sha512("$USERNAME:${pin.trim()}".toByteArray(Charsets.UTF_8))
        val x = BigInteger(1, HapCrypto.sha512(saltBytes, userPassHash))

        // S = (B - k * g^x) ^ (a + u * x) mod N
        val gx = G.modPow(x, N)
        val kv = k.multiply(gx).mod(N)
        val base = serverPublicB.subtract(kv).mod(N)
        val exp = privateA.add(u.multiply(x))
        val premasterS = base.modPow(exp, N)

        // K = H(PAD(S)) — note: retry fallback with minimal S is not needed when S has 384 bytes,
        // and Apple CoreCrypto pads S to group byte width (384).
        val sBytes = toPaddedBytes(premasterS, GROUP_BYTES)
        sessionKeyK = HapCrypto.sha512(sBytes)

        // M1 = H( (H(N) xor H(g)) | H(I) | s | A | B | K )
        val hN = HapCrypto.sha512(nPadded)
        val hG = HapCrypto.sha512(gMinimal)
        val hNxorG = ByteArray(64) { i -> (hN[i].toInt() xor hG[i].toInt()).toByte() }
        val hUser = HapCrypto.sha512(USERNAME.toByteArray(Charsets.UTF_8))

        return HapCrypto.sha512(
            hNxorG,
            hUser,
            saltBytes,
            publicABytes,
            serverPublicBBytes,
            sessionKeyK
        )
    }

    fun verifyServerProof(clientProofM1: ByteArray, serverProofM2: ByteArray): Boolean {
        val expected = HapCrypto.sha512(publicABytes, clientProofM1, sessionKeyK)
        return expected.contentEquals(serverProofM2)
    }
}
