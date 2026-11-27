package com.ryuisaka.appletvremote.protocol

import java.io.ByteArrayOutputStream

/**
 * HomeKit Accessory Protocol (HAP) TLV8 encoder and decoder.
 * Handles >255-byte fragmentation and defragmentation automatically (required for 384-byte SRP keys).
 */
object Tlv8 {
    const val TAG_METHOD = 0x00
    const val TAG_IDENTIFIER = 0x01
    const val TAG_SALT = 0x02
    const val TAG_PUBLIC_KEY = 0x03
    const val TAG_PROOF = 0x04
    const val TAG_ENCRYPTED_DATA = 0x05
    const val TAG_STATE = 0x06
    const val TAG_ERROR = 0x07
    const val TAG_RETRY_DELAY = 0x08
    const val TAG_CERTIFICATE = 0x09
    const val TAG_SIGNATURE = 0x0A
    const val TAG_PERMISSIONS = 0x0B
    const val TAG_FLAGS = 0x13

    fun encode(vararg items: Pair<Int, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        for ((tag, value) in items) {
            if (value.isEmpty()) {
                out.write(tag and 0xFF)
                out.write(0)
            } else {
                var offset = 0
                while (offset < value.size) {
                    val chunkLen = minOf(255, value.size - offset)
                    out.write(tag and 0xFF)
                    out.write(chunkLen)
                    out.write(value, offset, chunkLen)
                    offset += chunkLen
                }
            }
        }
        return out.toByteArray()
    }

    fun decode(data: ByteArray): Map<Int, ByteArray> {
        val result = LinkedHashMap<Int, ByteArrayOutputStream>()
        var pos = 0
        var lastTag = -1
        while (pos + 2 <= data.size) {
            val tag = data[pos].toInt() and 0xFF
            val len = data[pos + 1].toInt() and 0xFF
            pos += 2
            if (pos + len > data.size) {
                throw IllegalArgumentException("Malformed TLV8: length $len exceeds remaining bytes")
            }
            val stream = if (tag == lastTag && result.containsKey(tag)) {
                result[tag]!!
            } else {
                ByteArrayOutputStream().also { result[tag] = it }
            }
            stream.write(data, pos, len)
            pos += len
            lastTag = tag
        }
        return result.mapValues { it.value.toByteArray() }
    }

    fun errorMessage(code: Int): String = when (code) {
        0x01 -> "알 수 없는 오류 (0x01)"
        0x02 -> "PIN 인증에 실패했습니다. 화면의 4자리 번호를 다시 확인해 주세요."
        0x03 -> "시도 횟수 제한 대기 중입니다 (잠시 후 다시 시도해 주세요)."
        0x04 -> "알 수 없는 피어 (0x04)"
        0x05 -> "최대 페어링 기기 수를 초과했습니다."
        0x06 -> "최대 인증 시도 횟수를 초과했습니다."
        0x07 -> "현재 사용할 수 없는 상태입니다."
        0x08 -> "Apple TV가 다른 페어링 작업을 처리 중입니다."
        else -> "페어링 오류 코드: 0x${code.toString(16)}"
    }
}
