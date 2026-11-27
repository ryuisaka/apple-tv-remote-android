package com.ryuisaka.appletvremote.protocol

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID

/**
 * Encoder and decoder for Apple's CoreUtils OPACK binary serialization format,
 * used by the Apple TV Companion Link protocol.
 */
object Opack {

    private object EndMarker

    fun pack(value: Any?): ByteArray {
        val out = ByteArrayOutputStream()
        packInto(value, out)
        return out.toByteArray()
    }

    private fun packInto(value: Any?, out: ByteArrayOutputStream) {
        when (value) {
            null -> out.write(0x03)
            is Boolean -> out.write(if (value) 0x01 else 0x02)
            is UUID -> {
                out.write(0x05)
                val buf = ByteBuffer.allocate(16).order(ByteOrder.BIG_ENDIAN)
                buf.putLong(value.mostSignificantBits)
                buf.putLong(value.leastSignificantBits)
                out.write(buf.array())
            }
            is Byte -> packLong(value.toLong(), out)
            is Short -> packLong(value.toLong(), out)
            is Int -> packLong(value.toLong(), out)
            is Long -> packLong(value, out)
            is UInt -> packULong(value.toULong(), out)
            is ULong -> packULong(value, out)
            is Float -> {
                out.write(0x35)
                val buf = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(value)
                out.write(buf.array())
            }
            is Double -> {
                out.write(0x36)
                val buf = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).putDouble(value)
                out.write(buf.array())
            }
            is String -> {
                val bytes = value.toByteArray(Charsets.UTF_8)
                val len = bytes.size
                when {
                    len <= 32 -> out.write(0x40 + len)
                    len <= 0xFF -> {
                        out.write(0x61)
                        out.write(len)
                    }
                    len <= 0xFFFF -> {
                        out.write(0x62)
                        writeLe(out, len.toLong(), 2)
                    }
                    len <= 0xFFFFFF -> {
                        out.write(0x63)
                        writeLe(out, len.toLong(), 3)
                    }
                    else -> {
                        out.write(0x64)
                        writeLe(out, len.toLong(), 4)
                    }
                }
                out.write(bytes)
            }
            is ByteArray -> {
                val len = value.size
                when {
                    len <= 32 -> out.write(0x70 + len)
                    len <= 0xFF -> {
                        out.write(0x91)
                        out.write(len)
                    }
                    len <= 0xFFFF -> {
                        out.write(0x92)
                        writeLe(out, len.toLong(), 2)
                    }
                    len <= 0xFFFFFF -> {
                        out.write(0x93)
                        writeLe(out, len.toLong(), 3)
                    }
                    else -> {
                        out.write(0x94)
                        writeLe(out, len.toLong(), 4)
                    }
                }
                out.write(value)
            }
            is List<*> -> {
                if (value.size <= 14) {
                    out.write(0xD0 + value.size)
                    for (item in value) {
                        packInto(item, out)
                    }
                } else {
                    out.write(0xDF)
                    for (item in value) {
                        packInto(item, out)
                    }
                    out.write(0x03)
                }
            }
            is Map<*, *> -> {
                if (value.size <= 14) {
                    out.write(0xE0 + value.size)
                    for ((k, v) in value) {
                        packInto(k, out)
                        packInto(v, out)
                    }
                } else {
                    out.write(0xEF)
                    for ((k, v) in value) {
                        packInto(k, out)
                        packInto(v, out)
                    }
                    out.write(0x03)
                }
            }
            else -> throw IllegalArgumentException("Unsupported OPACK type: ${value::class.java}")
        }
    }

    private fun packLong(v: Long, out: ByteArrayOutputStream) {
        if (v < 0) {
            out.write(0x33)
            writeLe(out, v, 8)
        } else {
            packULong(v.toULong(), out)
        }
    }

    private fun packULong(v: ULong, out: ByteArrayOutputStream) {
        when {
            v <= 39uL -> out.write(0x08 + v.toInt())
            v <= 0xFFuL -> {
                out.write(0x30)
                out.write(v.toInt())
            }
            v <= 0xFFFFuL -> {
                out.write(0x31)
                writeLe(out, v.toLong(), 2)
            }
            v <= 0xFFFFFFFFuL -> {
                out.write(0x32)
                writeLe(out, v.toLong(), 4)
            }
            else -> {
                out.write(0x33)
                writeLe(out, v.toLong(), 8)
            }
        }
    }

    private fun writeLe(out: ByteArrayOutputStream, v: Long, count: Int) {
        for (i in 0 until count) {
            out.write(((v ushr (i * 8)) and 0xFFL).toInt())
        }
    }

    fun unpack(data: ByteArray): Any? {
        if (data.isEmpty()) return null
        val objectList = ArrayList<Any?>()
        val (result, _) = unpackAt(data, 0, objectList, allowEndMarker = false)
        return result
    }

    private fun unpackAt(
        data: ByteArray,
        offset: Int,
        objectList: MutableList<Any?>,
        allowEndMarker: Boolean
    ): Pair<Any?, Int> {
        if (offset >= data.size) {
            throw IllegalArgumentException("Unexpected end of OPACK data at offset $offset")
        }
        val tag = data[offset].toInt() and 0xFF
        var pos = offset + 1

        return when {
            tag == 0x01 -> true to pos
            tag == 0x02 -> false to pos
            tag == 0x03 -> (if (allowEndMarker) EndMarker else null) to pos
            tag == 0x04 -> null to pos
            tag == 0x05 -> {
                val buf = ByteBuffer.wrap(data, pos, 16).order(ByteOrder.BIG_ENDIAN)
                val uuid = UUID(buf.long, buf.long)
                objectList.add(uuid)
                uuid to (pos + 16)
            }
            tag == 0x06 -> {
                val raw = ByteBuffer.wrap(data, pos, 8).order(ByteOrder.LITTLE_ENDIAN).double
                objectList.add(raw)
                raw to (pos + 8)
            }
            tag == 0x07 -> -1L to pos
            tag in 0x08..0x2F -> (tag - 0x08).toLong() to pos
            tag in 0x30..0x33 -> {
                val byteLen = 1 shl (tag - 0x30)
                val v = readLeUnsignedOrSigned(data, pos, byteLen)
                objectList.add(v)
                v to (pos + byteLen)
            }
            tag == 0x35 -> {
                val v = ByteBuffer.wrap(data, pos, 4).order(ByteOrder.LITTLE_ENDIAN).float
                objectList.add(v)
                v to (pos + 4)
            }
            tag == 0x36 -> {
                val v = ByteBuffer.wrap(data, pos, 8).order(ByteOrder.LITTLE_ENDIAN).double
                objectList.add(v)
                v to (pos + 8)
            }
            tag in 0x40..0x60 -> {
                val len = tag - 0x40
                val str = String(data, pos, len, Charsets.UTF_8)
                if (len > 0) objectList.add(str)
                str to (pos + len)
            }
            tag in 0x61..0x64 -> {
                val lenBytes = tag - 0x60
                val len = readLeInt(data, pos, lenBytes)
                pos += lenBytes
                val str = String(data, pos, len, Charsets.UTF_8)
                objectList.add(str)
                str to (pos + len)
            }
            tag == 0x65 -> {
                // Null-terminated UTF-8 C-string
                var end = pos
                while (end < data.size && data[end].toInt() != 0) end++
                val str = String(data, pos, end - pos, Charsets.UTF_8)
                if (str.isNotEmpty()) objectList.add(str)
                str to (if (end < data.size) end + 1 else end)
            }
            tag in 0x70..0x90 -> {
                val len = tag - 0x70
                val bytes = data.copyOfRange(pos, pos + len)
                if (len > 0) objectList.add(bytes)
                bytes to (pos + len)
            }
            tag in 0x91..0x94 -> {
                val lenBytes = tag - 0x90
                val len = readLeInt(data, pos, lenBytes)
                pos += lenBytes
                val bytes = data.copyOfRange(pos, pos + len)
                objectList.add(bytes)
                bytes to (pos + len)
            }
            tag == 0x9F -> {
                // Endless byte chunks terminated by 0x03
                val out = ByteArrayOutputStream()
                while (true) {
                    val (chunk, nextPos) = unpackAt(data, pos, objectList, allowEndMarker = true)
                    pos = nextPos
                    if (chunk === EndMarker) break
                    if (chunk is ByteArray) out.write(chunk)
                }
                out.toByteArray() to pos
            }
            tag in 0xA0..0xC0 -> {
                val idx = tag - 0xA0
                val ref = objectList.getOrNull(idx)
                ref to pos
            }
            tag in 0xC1..0xC4 -> {
                val idxBytes = tag - 0xC0
                val idx = readLeInt(data, pos, idxBytes)
                val ref = objectList.getOrNull(idx)
                ref to (pos + idxBytes)
            }
            tag in 0xD0..0xDE -> {
                val count = tag - 0xD0
                val list = ArrayList<Any?>(count)
                repeat(count) {
                    val (item, nextPos) = unpackAt(data, pos, objectList, allowEndMarker = false)
                    list.add(item)
                    pos = nextPos
                }
                list to pos
            }
            tag == 0xDF -> {
                val list = ArrayList<Any?>()
                while (pos < data.size) {
                    val (item, nextPos) = unpackAt(data, pos, objectList, allowEndMarker = true)
                    pos = nextPos
                    if (item === EndMarker) break
                    list.add(item)
                }
                list to pos
            }
            tag in 0xE0..0xEE -> {
                val count = tag - 0xE0
                val map = LinkedHashMap<Any?, Any?>(count)
                repeat(count) {
                    val (k, kPos) = unpackAt(data, pos, objectList, allowEndMarker = false)
                    val (v, vPos) = unpackAt(data, kPos, objectList, allowEndMarker = false)
                    map[k] = v
                    pos = vPos
                }
                map to pos
            }
            tag == 0xEF -> {
                val map = LinkedHashMap<Any?, Any?>()
                while (pos < data.size) {
                    val (k, kPos) = unpackAt(data, pos, objectList, allowEndMarker = true)
                    if (k === EndMarker) {
                        pos = kPos
                        break
                    }
                    val (v, vPos) = unpackAt(data, kPos, objectList, allowEndMarker = false)
                    map[k] = v
                    pos = vPos
                }
                map to pos
            }
            else -> throw IllegalArgumentException("Unsupported OPACK tag: 0x${tag.toString(16)} at offset $offset")
        }
    }

    private fun readLeInt(data: ByteArray, offset: Int, count: Int): Int {
        var result = 0
        for (i in 0 until count) {
            result = result or ((data[offset + i].toInt() and 0xFF) shl (i * 8))
        }
        return result
    }

    private fun readLeUnsignedOrSigned(data: ByteArray, offset: Int, count: Int): Long {
        var result = 0L
        for (i in 0 until count) {
            result = result or ((data[offset + i].toLong() and 0xFFL) shl (i * 8))
        }
        return result
    }
}
