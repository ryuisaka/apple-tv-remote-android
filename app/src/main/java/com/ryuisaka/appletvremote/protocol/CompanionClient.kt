package com.ryuisaka.appletvremote.protocol

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.DataInputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Full Apple TV Companion Link client supporting:
 *  - HAP SRP-6a 4-digit PIN Pair-Setup (M1..M6)
 *  - X25519 + Ed25519 Pair-Verify (M1..M4) + ChaCha20-Poly1305 E_OPACK transport
 *  - Session startup (_systemInfo, _sessionStart, _touchStart, _tiStart)
 *  - HID buttons (_hidC), continuous Touchpad (_hidT), Media Control (_mcc), App Launcher (_launchApp)
 */
class CompanionClient(
    private val host: String,
    private val port: Int
) {
    private var socket: Socket? = null
    private var input: DataInputStream? = null
    private var output: OutputStream? = null

    private var clientEncryptKey: ByteArray? = null
    private var serverDecryptKey: ByteArray? = null
    private var outSeq: Long = 0L
    private var inSeq: Long = 0L

    private val writeMutex = Mutex()
    private val xidCounter = AtomicInteger((1000..30000).random())
    private val pendingRequests = ConcurrentHashMap<Long, CompletableDeferred<Map<*, *>>>()

    private var readerScope: CoroutineScope? = null
    private var readerJob: Job? = null

    private var srpClient: HapSrpClient? = null
    var sessionId: Long = 0L
        private set

    var isConnected: Boolean = false
        private set

    var onDisconnected: ((String?) -> Unit)? = null

    suspend fun openSocket() = withContext(Dispatchers.IO) {
        close()
        val s = Socket()
        s.tcpNoDelay = true
        s.keepAlive = true
        s.connect(InetSocketAddress(host, port), 6000)
        socket = s
        input = DataInputStream(s.getInputStream())
        output = s.getOutputStream()
        outSeq = 0L
        inSeq = 0L
        clientEncryptKey = null
        serverDecryptKey = null
    }

    /**
     * Step 1 of PIN Pairing: Sends Pair-Setup M1 and receives M2 (triggers 4-digit PIN on Apple TV screen).
     */
    suspend fun startPairing() = withContext(Dispatchers.IO) {
        openSocket()
        val srp = HapSrpClient()
        srpClient = srp

        val m1Tlv = Tlv8.encode(
            Tlv8.TAG_METHOD to byteArrayOf(0x00),
            Tlv8.TAG_STATE to byteArrayOf(0x01)
        )
        val m1Payload = Opack.pack(
            mapOf(
                "_pd" to m1Tlv,
                "_pwTy" to 1
            )
        )
        writeRawFrame(CompanionFrameType.PS_START, m1Payload)

        val (frameType, respBytes) = readRawFrame()
        if (frameType != CompanionFrameType.PS_NEXT && frameType != CompanionFrameType.PS_START) {
            throw IllegalStateException("예상치 못한 페어링 응답 프레임: $frameType")
        }
        val respMap = Opack.unpack(respBytes) as? Map<*, *>
            ?: throw IllegalStateException("페어링 응답 OPACK 파싱 실패")
        val pd = respMap["_pd"] as? ByteArray
            ?: throw IllegalStateException("페어링 응답에 _pd 데이터가 없습니다")

        val tlvs = Tlv8.decode(pd)
        tlvs[Tlv8.TAG_ERROR]?.firstOrNull()?.let { err ->
            throw IllegalStateException(Tlv8.errorMessage(err.toInt() and 0xFF))
        }
        val salt = tlvs[Tlv8.TAG_SALT] ?: throw IllegalStateException("SRP Salt 누락")
        val serverB = tlvs[Tlv8.TAG_PUBLIC_KEY] ?: throw IllegalStateException("SRP 서버 공개키 누락")
        srp.setServerChallenge(salt, serverB)
    }

    /**
     * Step 2 of PIN Pairing: Submits the 4-digit PIN (M3..M6) and returns persistent PairingCredentials.
     */
    suspend fun finishPairing(pin: String): PairingCredentials = withContext(Dispatchers.IO) {
        val srp = srpClient ?: throw IllegalStateException("페어링 세션이 시작되지 않았습니다.")
        val clientProofM1 = srp.computeClientProof(pin)

        // Send M3
        val m3Tlv = Tlv8.encode(
            Tlv8.TAG_STATE to byteArrayOf(0x03),
            Tlv8.TAG_PUBLIC_KEY to srp.publicABytes,
            Tlv8.TAG_PROOF to clientProofM1
        )
        writeRawFrame(CompanionFrameType.PS_NEXT, Opack.pack(mapOf("_pd" to m3Tlv)))

        // Read M4
        val (_, m4Bytes) = readRawFrame()
        val m4Map = Opack.unpack(m4Bytes) as? Map<*, *>
            ?: throw IllegalStateException("M4 응답 파싱 실패")
        val m4Tlv = Tlv8.decode(m4Map["_pd"] as? ByteArray ?: ByteArray(0))
        m4Tlv[Tlv8.TAG_ERROR]?.firstOrNull()?.let { err ->
            throw IllegalStateException(Tlv8.errorMessage(err.toInt() and 0xFF))
        }
        val serverProofM2 = m4Tlv[Tlv8.TAG_PROOF]
            ?: throw IllegalStateException("서버 인증 증명(M4 Proof) 누락")
        if (!srp.verifyServerProof(clientProofM1, serverProofM2)) {
            throw IllegalStateException("서버 인증 증명 검증에 실패했습니다.")
        }

        // Prepare M5 (exchange Ed25519 long-term identity)
        val (clientLtsk, clientLtpk) = HapCrypto.generateEd25519KeyPair()
        val clientId = UUID.randomUUID().toString().uppercase()

        val encKey = HapCrypto.hkdfSha512(
            ikm = srp.sessionKeyK,
            salt = "Pair-Setup-Encrypt-Salt",
            info = "Pair-Setup-Encrypt-Info",
            length = 32
        )
        val iOSDeviceX = HapCrypto.hkdfSha512(
            ikm = srp.sessionKeyK,
            salt = "Pair-Setup-Controller-Sign-Salt",
            info = "Pair-Setup-Controller-Sign-Info",
            length = 32
        )
        val clientIdBytes = clientId.toByteArray(Charsets.UTF_8)
        val deviceInfo = iOSDeviceX + clientIdBytes + clientLtpk
        val signature = HapCrypto.ed25519Sign(clientLtsk, deviceInfo)

        val subTlv = Tlv8.encode(
            Tlv8.TAG_IDENTIFIER to clientIdBytes,
            Tlv8.TAG_PUBLIC_KEY to clientLtpk,
            Tlv8.TAG_SIGNATURE to signature
        )
        val encryptedM5 = HapCrypto.chacha20Poly1305Encrypt(
            key = encKey,
            nonce12 = HapCrypto.hapLabelNonce("PS-Msg05"),
            plaintext = subTlv
        )
        val m5Tlv = Tlv8.encode(
            Tlv8.TAG_STATE to byteArrayOf(0x05),
            Tlv8.TAG_ENCRYPTED_DATA to encryptedM5
        )
        writeRawFrame(CompanionFrameType.PS_NEXT, Opack.pack(mapOf("_pd" to m5Tlv)))

        // Read M6
        val (_, m6Bytes) = readRawFrame()
        val m6Map = Opack.unpack(m6Bytes) as? Map<*, *>
            ?: throw IllegalStateException("M6 응답 파싱 실패")
        val m6Tlv = Tlv8.decode(m6Map["_pd"] as? ByteArray ?: ByteArray(0))
        m6Tlv[Tlv8.TAG_ERROR]?.firstOrNull()?.let { err ->
            throw IllegalStateException(Tlv8.errorMessage(err.toInt() and 0xFF))
        }
        val encryptedM6 = m6Tlv[Tlv8.TAG_ENCRYPTED_DATA]
            ?: throw IllegalStateException("M6 암호화 데이터 누락")
        val decryptedM6 = HapCrypto.chacha20Poly1305Decrypt(
            key = encKey,
            nonce12 = HapCrypto.hapLabelNonce("PS-Msg06"),
            ciphertextWithTag = encryptedM6
        )
        val m6SubTlv = Tlv8.decode(decryptedM6)
        val accessoryIdBytes = m6SubTlv[Tlv8.TAG_IDENTIFIER]
            ?: throw IllegalStateException("Apple TV 식별자 누락")
        val accessoryLtpk = m6SubTlv[Tlv8.TAG_PUBLIC_KEY]
            ?: throw IllegalStateException("Apple TV 공개키 누락")
        val accessorySig = m6SubTlv[Tlv8.TAG_SIGNATURE]
            ?: throw IllegalStateException("Apple TV 서명 누락")

        val accessoryX = HapCrypto.hkdfSha512(
            ikm = srp.sessionKeyK,
            salt = "Pair-Setup-Accessory-Sign-Salt",
            info = "Pair-Setup-Accessory-Sign-Info",
            length = 32
        )
        val accessoryInfo = accessoryX + accessoryIdBytes + accessoryLtpk
        if (!HapCrypto.ed25519Verify(accessoryLtpk, accessoryInfo, accessorySig)) {
            throw IllegalStateException("Apple TV 서명 검증 실패")
        }

        close()
        PairingCredentials(
            clientId = clientId,
            clientLtsk = clientLtsk,
            clientLtpk = clientLtpk,
            accessoryId = String(accessoryIdBytes, Charsets.UTF_8),
            accessoryLtpk = accessoryLtpk
        )
    }

    /**
     * Connects using stored PairingCredentials (Pair-Verify M1..M4 + Companion session startup).
     */
    suspend fun connectAndVerify(credentials: PairingCredentials) = withContext(Dispatchers.IO) {
        openSocket()

        val (ephPriv, ephPub) = HapCrypto.generateX25519KeyPair()

        // Pair-Verify M1
        val pvM1Tlv = Tlv8.encode(
            Tlv8.TAG_STATE to byteArrayOf(0x01),
            Tlv8.TAG_PUBLIC_KEY to ephPub
        )
        writeRawFrame(
            CompanionFrameType.PV_START,
            Opack.pack(mapOf("_pd" to pvM1Tlv, "_auTy" to 4))
        )

        // Pair-Verify M2
        val (_, pvM2Bytes) = readRawFrame()
        val pvM2Map = Opack.unpack(pvM2Bytes) as? Map<*, *>
            ?: throw IllegalStateException("Pair-Verify M2 파싱 실패")
        val pvM2Tlv = Tlv8.decode(pvM2Map["_pd"] as? ByteArray ?: ByteArray(0))
        pvM2Tlv[Tlv8.TAG_ERROR]?.firstOrNull()?.let { err ->
            throw IllegalStateException(Tlv8.errorMessage(err.toInt() and 0xFF))
        }
        val serverEphPub = pvM2Tlv[Tlv8.TAG_PUBLIC_KEY]
            ?: throw IllegalStateException("서버 임시 공개키 누락")
        val encryptedM2 = pvM2Tlv[Tlv8.TAG_ENCRYPTED_DATA]
            ?: throw IllegalStateException("Pair-Verify M2 암호화 데이터 누락")

        val sharedSecret = HapCrypto.x25519SharedSecret(ephPriv, serverEphPub)
        val verifyKey = HapCrypto.hkdfSha512(
            ikm = sharedSecret,
            salt = "Pair-Verify-Encrypt-Salt",
            info = "Pair-Verify-Encrypt-Info",
            length = 32
        )

        val decryptedM2 = HapCrypto.chacha20Poly1305Decrypt(
            key = verifyKey,
            nonce12 = HapCrypto.hapLabelNonce("PV-Msg02"),
            ciphertextWithTag = encryptedM2
        )
        val m2Sub = Tlv8.decode(decryptedM2)
        val serverIdBytes = m2Sub[Tlv8.TAG_IDENTIFIER] ?: ByteArray(0)
        val serverSig = m2Sub[Tlv8.TAG_SIGNATURE]
            ?: throw IllegalStateException("Pair-Verify 서버 서명 누락")
        val serverSignedInfo = serverEphPub + serverIdBytes + ephPub
        if (!HapCrypto.ed25519Verify(credentials.accessoryLtpk, serverSignedInfo, serverSig)) {
            throw IllegalStateException("저장된 페어링 키가 일치하지 않습니다. 재페어링해 주세요.")
        }

        // Pair-Verify M3
        val clientIdBytes = credentials.clientId.toByteArray(Charsets.UTF_8)
        val clientSignedInfo = ephPub + clientIdBytes + serverEphPub
        val clientSig = HapCrypto.ed25519Sign(credentials.clientLtsk, clientSignedInfo)
        val m3Sub = Tlv8.encode(
            Tlv8.TAG_IDENTIFIER to clientIdBytes,
            Tlv8.TAG_SIGNATURE to clientSig
        )
        val encryptedM3 = HapCrypto.chacha20Poly1305Encrypt(
            key = verifyKey,
            nonce12 = HapCrypto.hapLabelNonce("PV-Msg03"),
            plaintext = m3Sub
        )
        val pvM3Tlv = Tlv8.encode(
            Tlv8.TAG_STATE to byteArrayOf(0x03),
            Tlv8.TAG_ENCRYPTED_DATA to encryptedM3
        )
        writeRawFrame(CompanionFrameType.PV_NEXT, Opack.pack(mapOf("_pd" to pvM3Tlv)))

        // Pair-Verify M4
        val (_, pvM4Bytes) = readRawFrame()
        val pvM4Map = Opack.unpack(pvM4Bytes) as? Map<*, *>
            ?: throw IllegalStateException("Pair-Verify M4 파싱 실패")
        val pvM4Tlv = Tlv8.decode(pvM4Map["_pd"] as? ByteArray ?: ByteArray(0))
        pvM4Tlv[Tlv8.TAG_ERROR]?.firstOrNull()?.let { err ->
            throw IllegalStateException("페어링 인증이 거부되었습니다 (${Tlv8.errorMessage(err.toInt() and 0xFF)}). 다시 페어링해 주세요.")
        }

        // Derive Companion transport keys
        clientEncryptKey = HapCrypto.hkdfSha512(
            ikm = sharedSecret,
            salt = "",
            info = "ClientEncrypt-main",
            length = 32
        )
        serverDecryptKey = HapCrypto.hkdfSha512(
            ikm = sharedSecret,
            salt = "",
            info = "ServerEncrypt-main",
            length = 32
        )
        outSeq = 0L
        inSeq = 0L
        isConnected = true

        startReaderLoop()
        initializeCompanionSession(credentials.clientId)
    }

    private suspend fun initializeCompanionSession(clientId: String) {
        val compactId = clientId.replace("-", "").take(12).lowercase()
        val pseudoMac = compactId.chunked(2).joinToString(":").uppercase()

        // 1. _systemInfo
        runCatching {
            sendRequest(
                identifier = "_systemInfo",
                content = mapOf(
                    "_bf" to 0,
                    "_cf" to 512,
                    "_clFl" to 128,
                    "_i" to compactId,
                    "_idsID" to clientId,
                    "_pubID" to pseudoMac,
                    "_sf" to 256,
                    "_sv" to "230.1",
                    "model" to "iPhone15,2",
                    "name" to "ATV Remote"
                )
            )
        }

        // 2. _sessionStart for com.apple.tvremoteservices
        val localSid = ((100000..Int.MAX_VALUE).random().toLong()) and 0xFFFFFFFFL
        val sessionResp = runCatching {
            sendRequest(
                identifier = "_sessionStart",
                content = mapOf(
                    "_srvT" to "com.apple.tvremoteservices",
                    "_sid" to localSid
                )
            )
        }.getOrNull()

        val respContent = sessionResp?.get("_c") as? Map<*, *>
        val remoteSid = (respContent?.get("_sid") as? Number)?.toLong() ?: 0L
        sessionId = ((remoteSid and 0xFFFFFFFFL) shl 32) or localSid

        // 3. TVRCSessionStart (required on tvOS 18+ / 26+ before FetchLaunchableApplicationsEvent)
        runCatching {
            sendRequest(
                identifier = "TVRCSessionStart",
                content = mapOf("ProtocolVersionKey" to "1.2"),
                timeoutMs = 3000L
            )
        }

        // 4. _touchStart (initialize 1000x1000 virtual Siri Remote surface)
        runCatching {
            sendEventOrFireAndForget(
                identifier = "_touchStart",
                msgType = 2,
                content = mapOf(
                    "_height" to 1000.0f,
                    "_width" to 1000.0f,
                    "_tFl" to 0
                )
            )
        }

        // 5. _tiStart (enable Remote Text Input bridge)
        runCatching {
            sendEventOrFireAndForget(
                identifier = "_tiStart",
                msgType = 2,
                content = emptyMap<String, Any>()
            )
        }
    }

    suspend fun fetchLaunchableApps(): List<TvAppInfo> {
        var resp = runCatching {
            sendRequest(
                identifier = "FetchLaunchableApplicationsEvent",
                content = emptyMap<String, Any>(),
                timeoutMs = 5000L
            )
        }.getOrNull()

        if (resp == null || hasCompanionError(resp) || resp["_c"] !is Map<*, *>) {
            // Re-negotiate TVRCSessionStart once and retry
            runCatching {
                sendRequest(
                    identifier = "TVRCSessionStart",
                    content = mapOf("ProtocolVersionKey" to "1.2"),
                    timeoutMs = 2500L
                )
            }
            delay(200)
            resp = runCatching {
                sendRequest(
                    identifier = "FetchLaunchableApplicationsEvent",
                    content = emptyMap<String, Any>(),
                    timeoutMs = 5000L
                )
            }.getOrNull()
        }

        val content = resp?.get("_c") as? Map<*, *> ?: return emptyList()
        val apps = ArrayList<TvAppInfo>()
        for ((k, v) in content) {
            val bundleId = k as? String ?: continue
            if (bundleId.startsWith("_")) continue
            val appName = when (v) {
                is String -> v
                is Map<*, *> -> (v["name"] as? String) ?: (v["_n"] as? String) ?: bundleId
                else -> bundleId
            }
            if (bundleId.isNotBlank()) {
                apps.add(
                    TvAppInfo(
                        bundleId = bundleId,
                        name = appName.ifBlank { bundleId },
                        candidateBundleIds = listOf(bundleId)
                    )
                )
            }
        }
        return apps.sortedBy { it.name.lowercase() }
    }

    private fun hasCompanionError(resp: Map<*, *>): Boolean {
        if (resp["_em"] != null) return true
        val ec = (resp["_ec"] as? Number)?.toLong()
        return ec != null && ec != 0L
    }

    suspend fun launchApp(bundleId: String) {
        val resp = sendRequest(
            identifier = "_launchApp",
            content = mapOf("_bundleID" to bundleId),
            timeoutMs = 4000L
        )
        if (hasCompanionError(resp)) {
            val errMsg = resp["_em"] as? String ?: "오류 코드 ${resp["_ec"]}"
            throw IllegalStateException(errMsg)
        }
    }

    /**
     * Tries each candidate bundle ID in order, and falls back to URL schemes (_urlS)
     * if Apple TV returns an _em / _ec error for earlier candidates.
     */
    suspend fun launchAppSmart(
        candidateBundleIds: List<String>,
        urlSchemes: List<String> = emptyList()
    ): String {
        var lastError: String? = null
        for (bundleId in candidateBundleIds.distinct()) {
            if (bundleId.isBlank()) continue
            val resp = try {
                sendRequest(
                    identifier = "_launchApp",
                    content = mapOf("_bundleID" to bundleId),
                    timeoutMs = 3500L
                )
            } catch (e: Exception) {
                lastError = e.message
                continue
            }
            if (!hasCompanionError(resp)) {
                return bundleId
            } else {
                lastError = resp["_em"] as? String ?: "코드 ${resp["_ec"]}"
            }
        }

        for (scheme in urlSchemes.distinct()) {
            if (scheme.isBlank()) continue
            val resp = runCatching {
                sendRequest(
                    identifier = "_launchApp",
                    content = mapOf("_urlS" to scheme),
                    timeoutMs = 3500L
                )
            }.getOrNull()
            if (resp != null && !hasCompanionError(resp)) {
                return scheme
            }
        }

        throw IllegalStateException(
            lastError ?: "Apple TV에 해당 앱이 설치되어 있지 않거나 실행할 수 없습니다."
        )
    }

    suspend fun sendHidClick(command: HidCommand) {
        sendHidButtonState(command, pressed = true)
        delay(35)
        sendHidButtonState(command, pressed = false)
    }

    suspend fun sendHidLongPress(command: HidCommand, holdMs: Long = 750L) {
        sendHidButtonState(command, pressed = true)
        delay(holdMs)
        sendHidButtonState(command, pressed = false)
    }

    suspend fun sendHidButtonState(command: HidCommand, pressed: Boolean) {
        sendEventOrFireAndForget(
            identifier = "_hidC",
            msgType = 2,
            content = mapOf(
                "_hBtS" to if (pressed) 1 else 2,
                "_hidC" to command.code
            )
        )
    }

    /**
     * Continuous Siri Remote trackpad event (_hidT).
     * @param normX normalized X in [0, 1000]
     * @param normY normalized Y in [0, 1000]
     * @param phase 1 = Down, 3 = Move, 4 = Up
     */
    suspend fun sendTouchEvent(normX: Int, normY: Int, phase: Int) {
        val clampedX = normX.coerceIn(0, 1000)
        val clampedY = normY.coerceIn(0, 1000)
        sendEventOrFireAndForget(
            identifier = "_hidT",
            msgType = 1,
            content = mapOf(
                "_cx" to clampedX,
                "_cy" to clampedY,
                "_ns" to System.nanoTime(),
                "_tFg" to 1,
                "_tPh" to phase
            )
        )
    }

    suspend fun sendMediaCommand(command: MediaCommand, extra: Map<String, Any> = emptyMap()) {
        val payload = LinkedHashMap<String, Any>()
        payload["_mcc"] = command.code
        payload.putAll(extra)
        runCatching {
            sendRequest("_mcc", payload, timeoutMs = 2500L)
        }
    }

    suspend fun sendSkipBy(seconds: Double) {
        sendMediaCommand(MediaCommand.SkipBy, mapOf("_skpS" to seconds))
    }

    private suspend fun sendRequest(
        identifier: String,
        content: Map<String, Any>,
        timeoutMs: Long = 4000L
    ): Map<*, *> {
        val xid = xidCounter.incrementAndGet().toLong() and 0xFFFFL
        val deferred = CompletableDeferred<Map<*, *>>()
        pendingRequests[xid] = deferred

        val packet = mapOf(
            "_i" to identifier,
            "_t" to 2,
            "_x" to xid,
            "_c" to content
        )
        try {
            writeEncryptedOpack(packet)
            return withTimeout(timeoutMs) { deferred.await() }
        } finally {
            pendingRequests.remove(xid)
        }
    }

    private suspend fun sendEventOrFireAndForget(
        identifier: String,
        msgType: Int,
        content: Map<String, Any>
    ) {
        val xid = xidCounter.incrementAndGet().toLong() and 0xFFFFL
        val packet = mapOf(
            "_i" to identifier,
            "_t" to msgType,
            "_x" to xid,
            "_c" to content
        )
        writeEncryptedOpack(packet)
    }

    private suspend fun writeEncryptedOpack(packet: Map<String, Any>) = withContext(Dispatchers.IO) {
        writeMutex.withLock {
            val key = clientEncryptKey ?: throw IllegalStateException("세션 암호화 키가 초기화되지 않았습니다.")
            val plaintext = Opack.pack(packet)
            val cipherLen = plaintext.size + 16
            val header = byteArrayOf(
                CompanionFrameType.E_OPACK.toByte(),
                ((cipherLen ushr 16) and 0xFF).toByte(),
                ((cipherLen ushr 8) and 0xFF).toByte(),
                (cipherLen and 0xFF).toByte()
            )
            val nonce = HapCrypto.counterNonceLe(outSeq++)
            val encrypted = HapCrypto.chacha20Poly1305Encrypt(
                key = key,
                nonce12 = nonce,
                plaintext = plaintext,
                aad = header
            )
            val out = output ?: throw IllegalStateException("소켓 출력 스트림이 닫혀 있습니다.")
            out.write(header)
            out.write(encrypted)
            out.flush()
        }
    }

    private fun startReaderLoop() {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        readerScope = scope
        readerJob = scope.launch {
            try {
                while (isActive && isConnected) {
                    val inp = input ?: break
                    val header = ByteArray(4)
                    inp.readFully(header)
                    val frameType = header[0].toInt() and 0xFF
                    val length = ((header[1].toInt() and 0xFF) shl 16) or
                        ((header[2].toInt() and 0xFF) shl 8) or
                        (header[3].toInt() and 0xFF)
                    val body = ByteArray(length)
                    if (length > 0) inp.readFully(body)

                    if (frameType == CompanionFrameType.E_OPACK) {
                        val key = serverDecryptKey ?: continue
                        val nonce = HapCrypto.counterNonceLe(inSeq++)
                        val plain = HapCrypto.chacha20Poly1305Decrypt(
                            key = key,
                            nonce12 = nonce,
                            ciphertextWithTag = body,
                            aad = header
                        )
                        val decoded = runCatching { Opack.unpack(plain) as? Map<*, *> }.getOrNull()
                        if (decoded != null) {
                            val xid = (decoded["_x"] as? Number)?.toLong()
                            if (xid != null) {
                                pendingRequests.remove(xid)?.complete(decoded)
                            }
                        }
                    } else if (frameType == CompanionFrameType.U_OPACK) {
                        val decoded = runCatching { Opack.unpack(body) as? Map<*, *> }.getOrNull()
                        if (decoded != null) {
                            val xid = (decoded["_x"] as? Number)?.toLong()
                            if (xid != null) {
                                pendingRequests.remove(xid)?.complete(decoded)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                if (isConnected) {
                    isConnected = false
                    pendingRequests.values.forEach { it.cancel() }
                    pendingRequests.clear()
                    onDisconnected?.invoke(e.message)
                }
            }
        }
    }

    private fun writeRawFrame(frameType: Int, payload: ByteArray) {
        val out = output ?: throw IllegalStateException("소켓이 열려 있지 않습니다.")
        val len = payload.size
        val header = byteArrayOf(
            (frameType and 0xFF).toByte(),
            ((len ushr 16) and 0xFF).toByte(),
            ((len ushr 8) and 0xFF).toByte(),
            (len and 0xFF).toByte()
        )
        out.write(header)
        out.write(payload)
        out.flush()
    }

    private fun readRawFrame(): Pair<Int, ByteArray> {
        val inp = input ?: throw IllegalStateException("소켓이 열려 있지 않습니다.")
        val header = ByteArray(4)
        inp.readFully(header)
        val frameType = header[0].toInt() and 0xFF
        val len = ((header[1].toInt() and 0xFF) shl 16) or
            ((header[2].toInt() and 0xFF) shl 8) or
            (header[3].toInt() and 0xFF)
        val payload = ByteArray(len)
        if (len > 0) inp.readFully(payload)
        return frameType to payload
    }

    fun close() {
        isConnected = false
        readerJob?.cancel()
        readerScope?.cancel()
        readerJob = null
        readerScope = null
        pendingRequests.values.forEach { it.cancel() }
        pendingRequests.clear()
        runCatching { socket?.close() }
        socket = null
        input = null
        output = null
    }
}
