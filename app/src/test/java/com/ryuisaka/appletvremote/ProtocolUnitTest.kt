package com.ryuisaka.appletvremote

import com.ryuisaka.appletvremote.protocol.HapCrypto
import com.ryuisaka.appletvremote.protocol.HapSrpClient
import com.ryuisaka.appletvremote.protocol.Opack
import com.ryuisaka.appletvremote.protocol.Tlv8
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class ProtocolUnitTest {

    @Test
    fun opackRoundTrip_primitivesContainersAndKoreanStrings() {
        val sampleUuid = UUID.randomUUID()
        val payload = mapOf(
            "_i" to "_launchApp",
            "_t" to 2L,
            "_x" to 64820L,
            "flagTrue" to true,
            "flagFalse" to false,
            "floatVal" to 1000.0f,
            "koreanName" to "SK브로드밴드 B tv 실시간",
            "uuid" to sampleUuid,
            "binary" to ByteArray(45) { it.toByte() },
            "_c" to mapOf(
                "_bundleID" to "com.netflix.Netflix",
                "nestedList" to listOf(0L, 39L, 40L, 300L, 70000L, -5L)
            )
        )

        val encoded = Opack.pack(payload)
        val decoded = Opack.unpack(encoded) as Map<*, *>

        assertEquals("_launchApp", decoded["_i"])
        assertEquals(2L, decoded["_t"])
        assertEquals(64820L, decoded["_x"])
        assertEquals(true, decoded["flagTrue"])
        assertEquals(false, decoded["flagFalse"])
        assertEquals(1000.0f, decoded["floatVal"])
        assertEquals("SK브로드밴드 B tv 실시간", decoded["koreanName"])
        assertEquals(sampleUuid, decoded["uuid"])
        assertArrayEquals(ByteArray(45) { it.toByte() }, decoded["binary"] as ByteArray)

        val inner = decoded["_c"] as Map<*, *>
        assertEquals("com.netflix.Netflix", inner["_bundleID"])
        assertEquals(listOf(0L, 39L, 40L, 300L, 70000L, -5L), inner["nestedList"])
    }

    @Test
    fun opackUnpack_handlesPointerBackReferencesAndEndlessDict() {
        // Build an endless dictionary (>14 entries) and verify round-trip
        val bigMap = LinkedHashMap<String, String>()
        for (i in 1..20) {
            bigMap["com.example.app$i"] = "앱 $i"
        }
        val packed = Opack.pack(bigMap)
        assertEquals(0xEF, packed[0].toInt() and 0xFF)
        assertEquals(0x03, packed.last().toInt() and 0xFF)

        val unpacked = Opack.unpack(packed) as Map<*, *>
        assertEquals(20, unpacked.size)
        assertEquals("앱 20", unpacked["com.example.app20"])

        // Hand-craft OPACK array with 2 identical strings using pointer 0xA0:
        // 0xD2 (2-item list), 0x45 "hello", 0xA0 (pointer to objectList[0] = "hello")
        val pointerStream = byteArrayOf(
            0xD2.toByte(),
            0x45.toByte(), 'h'.code.toByte(), 'e'.code.toByte(), 'l'.code.toByte(), 'l'.code.toByte(), 'o'.code.toByte(),
            0xA0.toByte()
        )
        val list = Opack.unpack(pointerStream) as List<*>
        assertEquals(listOf("hello", "hello"), list)
    }

    @Test
    fun tlv8_fragmentsAndReassembles384ByteSrpKey() {
        val srpPubKey = ByteArray(384) { (it * 7).toByte() }
        val salt = ByteArray(16) { (it + 1).toByte() }
        val encoded = Tlv8.encode(
            Tlv8.TAG_STATE to byteArrayOf(0x03),
            Tlv8.TAG_SALT to salt,
            Tlv8.TAG_PUBLIC_KEY to srpPubKey
        )
        val decoded = Tlv8.decode(encoded)
        assertArrayEquals(byteArrayOf(0x03), decoded[Tlv8.TAG_STATE])
        assertArrayEquals(salt, decoded[Tlv8.TAG_SALT])
        assertArrayEquals(srpPubKey, decoded[Tlv8.TAG_PUBLIC_KEY])
    }

    @Test
    fun hapCrypto_x25519Ed25519AndChaCha20Poly1305WithAad() {
        val (alicePriv, alicePub) = HapCrypto.generateX25519KeyPair()
        val (bobPriv, bobPub) = HapCrypto.generateX25519KeyPair()
        val s1 = HapCrypto.x25519SharedSecret(alicePriv, bobPub)
        val s2 = HapCrypto.x25519SharedSecret(bobPriv, alicePub)
        assertArrayEquals(s1, s2)

        val (signPriv, signPub) = HapCrypto.generateEd25519KeyPair()
        val msg = "AppleTV-Companion-Verify".toByteArray()
        val sig = HapCrypto.ed25519Sign(signPriv, msg)
        assertTrue(HapCrypto.ed25519Verify(signPub, msg, sig))

        val key = HapCrypto.hkdfSha512(s1, "", "ClientEncrypt-main", 32)
        val header = byteArrayOf(0x08, 0x00, 0x00, 0x1F)
        val nonce = HapCrypto.counterNonceLe(0L)
        val plain = Opack.pack(mapOf("_i" to "_hidC"))
        val cipher = HapCrypto.chacha20Poly1305Encrypt(key, nonce, plain, header)
        assertEquals(plain.size + 16, cipher.size)
        val decrypted = HapCrypto.chacha20Poly1305Decrypt(key, nonce, cipher, header)
        assertArrayEquals(plain, decrypted)
    }

    @Test
    fun hapSrp_generates384BytePublicKeyAndProof() {
        val client = HapSrpClient()
        assertEquals(384, client.publicABytes.size)

        // Simulate valid non-zero server B (g^b mod N)
        val serverFakePub = HapSrpClient.toPaddedBytes(
            HapSrpClient.G.modPow(java.math.BigInteger.valueOf(123456789L), HapSrpClient.N)
        )
        val salt = ByteArray(16) { (it + 3).toByte() }
        client.setServerChallenge(salt, serverFakePub)
        val proof = client.computeClientProof("1234")
        assertEquals(64, proof.size)
        assertEquals(64, client.sessionKeyK.size)
    }
}
