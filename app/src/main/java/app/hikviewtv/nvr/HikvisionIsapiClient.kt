package app.hikviewtv.nvr

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.w3c.dom.Document
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager
import javax.xml.parsers.DocumentBuilderFactory

enum class RtspProbeStatus {
    OK,
    DIGEST_ONLY_WARNING,
    AUTH_REJECTED,
    PORT_CLOSED
}

sealed class ConnectionTestResult {
    data class Success(
        val deviceInfo: DeviceInfo,
        val channelCount: Int,
        val rtspReachable: Boolean = true,
        val rtspStatus: RtspProbeStatus = if (rtspReachable) RtspProbeStatus.OK else RtspProbeStatus.PORT_CLOSED
    ) : ConnectionTestResult()
    data class Failure(val userMessage: String) : ConnectionTestResult()
}

class HikvisionIsapiClient {

    private fun buildClient(profile: NvrProfile): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .authenticator(HikvisionAuthenticator(profile.username, profile.password))

        if (profile.useHttps) {
            // Hikvision NVRs commonly use self-signed HTTPS certificates on local networks.
            val trustManager = object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
                override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            }
            val sslContext = SSLContext.getInstance("TLS")
            sslContext.init(null, arrayOf<TrustManager>(trustManager), SecureRandom())
            builder.sslSocketFactory(sslContext.socketFactory, trustManager)
            builder.hostnameVerifier { _, _ -> true }
        }

        return builder.build()
    }

    suspend fun testConnection(profile: NvrProfile): ConnectionTestResult = withContext(Dispatchers.IO) {
        if (profile.host.isBlank()) {
            return@withContext ConnectionTestResult.Failure("Please enter the NVR IP address or hostname.")
        }
        try {
            val client = buildClient(profile)
            val request = Request.Builder()
                .url("${profile.baseHttpUrl}/ISAPI/System/deviceInfo")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                when (response.code) {
                    in 200..299 -> {
                        val xml = response.body.string()
                        val info = parseDeviceInfo(xml)
                        val channels = discoverChannelsInternal(client, profile)
                        val probeChannel = channels.firstOrNull()
                        val streamId = probeChannel?.subStreamId ?: 102
                        val rtspStatus = probeRtsp(profile, streamId)
                        ConnectionTestResult.Success(
                            deviceInfo = info,
                            channelCount = channels.size,
                            rtspReachable = rtspStatus != RtspProbeStatus.PORT_CLOSED,
                            rtspStatus = rtspStatus
                        )
                    }
                    401 -> ConnectionTestResult.Failure("Wrong username or password (HTTP 401).")
                    403 -> ConnectionTestResult.Failure("Access denied by NVR (HTTP 403). Check user permissions.")
                    404 -> ConnectionTestResult.Failure("Device answered, but Hikvision ISAPI was not found on port ${profile.httpPort}.")
                    else -> ConnectionTestResult.Failure("NVR returned HTTP ${response.code}.")
                }
            }
        } catch (e: Exception) {
            ConnectionTestResult.Failure(friendlyNetworkError(e, profile))
        }
    }

    suspend fun fetchDeviceInfo(profile: NvrProfile): DeviceInfo? = withContext(Dispatchers.IO) {
        if (profile.host.isBlank()) return@withContext null
        try {
            val client = buildClient(profile)
            val request = Request.Builder()
                .url("${profile.baseHttpUrl}/ISAPI/System/deviceInfo")
                .get()
                .build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) parseDeviceInfo(response.body.string()) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun discoverChannels(profile: NvrProfile): List<CameraChannel> = withContext(Dispatchers.IO) {
        if (profile.host.isBlank()) return@withContext emptyList()
        val client = buildClient(profile)
        discoverChannelsInternal(client, profile)
    }

    private fun discoverChannelsInternal(client: OkHttpClient, profile: NvrProfile): List<CameraChannel> {
        val byId = LinkedHashMap<Int, CameraChannel>()

        // 1. Digital/IP proxy channels (primary source on Hikvision NVRs)
        val proxyXml = fetchXmlOrNull(client, "${profile.baseHttpUrl}/ISAPI/ContentMgmt/InputProxy/channels")
        if (proxyXml != null) {
            parseInputProxyChannels(proxyXml).forEach { byId[it.id] = it }
        }

        // 2. Proxy online status (some NVRs report live online status separately)
        val proxyStatusXml = fetchXmlOrNull(client, "${profile.baseHttpUrl}/ISAPI/ContentMgmt/InputProxy/channels/status")
        if (proxyStatusXml != null) {
            val statuses = parseInputProxyStatuses(proxyStatusXml)
            statuses.forEach { (id, online) ->
                val existing = byId[id]
                if (existing != null) {
                    byId[id] = existing.copy(online = online)
                } else {
                    byId[id] = CameraChannel(id = id, name = "Camera $id", online = online)
                }
            }
        }

        // 3. Analog / hybrid video inputs (for DVRs or hybrid NVRs)
        val videoInputXml = fetchXmlOrNull(client, "${profile.baseHttpUrl}/ISAPI/System/Video/inputs/channels")
        if (videoInputXml != null) {
            parseVideoInputChannels(videoInputXml).forEach { ch ->
                byId.putIfAbsent(ch.id, ch)
            }
        }

        // 4. Streaming channels (confirms exact main/sub stream IDs if non-standard)
        val streamingXml = fetchXmlOrNull(client, "${profile.baseHttpUrl}/ISAPI/Streaming/channels")
        if (streamingXml != null) {
            val streamsByChannel = parseStreamingChannels(streamingXml)
            streamsByChannel.forEach { (channelId, pair) ->
                val existing = byId[channelId]
                if (existing != null) {
                    byId[channelId] = existing.copy(
                        mainStreamId = pair.first,
                        subStreamId = pair.second
                    )
                } else if (byId.isEmpty()) {
                    byId[channelId] = CameraChannel(
                        id = channelId,
                        name = "Camera $channelId",
                        online = true,
                        mainStreamId = pair.first,
                        subStreamId = pair.second
                    )
                }
            }
        }

        if (byId.isNotEmpty()) {
            return byId.values.sortedBy { it.id }
        }

        // Graceful fallback when ISAPI channel listing is restricted on the NVR account
        val count = profile.fallbackChannelCount.coerceIn(1, 32)
        return (1..count).map { id ->
            CameraChannel(id = id, name = "Camera $id", online = true)
        }
    }

    suspend fun searchRecordings(
        profile: NvrProfile,
        channel: CameraChannel,
        date: LocalDate
    ): Result<List<RecordingClip>> = withContext(Dispatchers.IO) {
        try {
            val client = buildClient(profile)
            val startInstant = date.atStartOfDay(ZoneOffset.UTC).toInstant()
            val endInstant = date.plusDays(1).atStartOfDay(ZoneOffset.UTC).minusSeconds(1).toInstant()
            val formatter = DateTimeFormatter.ISO_INSTANT
            val startIso = formatter.format(startInstant)
            val endIso = formatter.format(endInstant)

            val trackId = channel.mainStreamId
            val searchId = UUID.randomUUID().toString().uppercase()
            val bodyXml = """
                <?xml version="1.0" encoding="utf-8"?>
                <CMSearchDescription>
                    <searchID>$searchId</searchID>
                    <trackList>
                        <trackID>$trackId</trackID>
                    </trackList>
                    <timeSpanList>
                        <timeSpan>
                            <startTime>$startIso</startTime>
                            <endTime>$endIso</endTime>
                        </timeSpan>
                    </timeSpanList>
                    <maxResults>100</maxResults>
                    <searchResultPostion>0</searchResultPostion>
                    <metadataList>
                        <metadataDescriptor>//recordType.meta.std-cgi.com</metadataDescriptor>
                    </metadataList>
                </CMSearchDescription>
            """.trimIndent()

            val request = Request.Builder()
                .url("${profile.baseHttpUrl}/ISAPI/ContentMgmt/search")
                .post(bodyXml.toRequestBody("application/xml; charset=utf-8".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val msg = when (response.code) {
                        401 -> "Wrong username or password."
                        403 -> "This NVR account does not have playback search permission."
                        else -> "NVR search returned HTTP ${response.code}."
                    }
                    return@withContext Result.failure(IllegalStateException(msg))
                }
                val xml = response.body.string()
                val clips = parseRecordingSearchResult(xml, channel.id, trackId)
                    .map { clip ->
                        clip.copy(playbackUri = rewritePlaybackUri(clip.playbackUri, profile))
                    }
                    .sortedByDescending { it.startEpochMs }
                Result.success(clips)
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException(friendlyNetworkError(e, profile), e))
        }
    }

    suspend fun ptzContinuous(
        profile: NvrProfile,
        channelId: Int,
        pan: Int,
        tilt: Int,
        zoom: Int
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val client = buildClient(profile)
            val bodyXml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <PTZData>
                    <pan>${pan.coerceIn(-100, 100)}</pan>
                    <tilt>${tilt.coerceIn(-100, 100)}</tilt>
                    <zoom>${zoom.coerceIn(-100, 100)}</zoom>
                </PTZData>
            """.trimIndent()

            val request = Request.Builder()
                .url("${profile.baseHttpUrl}/ISAPI/PTZCtrl/channels/$channelId/continuous")
                .put(bodyXml.toRequestBody("application/xml; charset=utf-8".toMediaType()))
                .build()

            client.newCall(request).execute().use { it.isSuccessful }
        } catch (_: Exception) {
            false
        }
    }

    private fun probeRtsp(profile: NvrProfile, streamId: Int, timeoutMs: Int = 2_000): RtspProbeStatus {
        val host = profile.host.trim()
        val port = profile.rtspPort
        return runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                socket.soTimeout = timeoutMs

                val rtspUri = "rtsp://$host:$port/Streaming/Channels/$streamId"
                val out = socket.getOutputStream()
                val reader = socket.getInputStream().bufferedReader(Charsets.ISO_8859_1)

                fun sendDescribe(cseq: Int, authHeader: String? = null): Pair<Int, List<String>>? {
                    val req = buildString {
                        append("DESCRIBE $rtspUri RTSP/1.0\r\n")
                        append("CSeq: $cseq\r\n")
                        append("User-Agent: HikViewTV\r\n")
                        append("Accept: application/sdp\r\n")
                        if (!authHeader.isNullOrBlank()) {
                            append("Authorization: $authHeader\r\n")
                        }
                        append("\r\n")
                    }
                    out.write(req.toByteArray(Charsets.ISO_8859_1))
                    out.flush()

                    val statusLine = reader.readLine() ?: return null
                    val code = parseRtspStatusCode(statusLine) ?: return null
                    val wwwAuthHeaders = mutableListOf<String>()
                    var contentLength = 0
                    while (true) {
                        val line = reader.readLine() ?: break
                        if (line.isEmpty()) break
                        if (line.startsWith("WWW-Authenticate:", ignoreCase = true)) {
                            wwwAuthHeaders += line.substringAfter(':').trim()
                        } else if (line.startsWith("Content-Length:", ignoreCase = true)) {
                            contentLength = line.substringAfter(':').trim().toIntOrNull() ?: 0
                        }
                    }
                    if (contentLength > 0) {
                        val skipBuf = CharArray(contentLength.coerceAtMost(8192))
                        var remaining = contentLength
                        while (remaining > 0) {
                            val read = reader.read(skipBuf, 0, remaining.coerceAtMost(skipBuf.size))
                            if (read <= 0) break
                            remaining -= read
                        }
                    }
                    return code to wwwAuthHeaders
                }

                val first = sendDescribe(cseq = 1) ?: return@runCatching RtspProbeStatus.OK
                val (code1, authHeaders1) = first
                when (code1) {
                    in 200..299 -> RtspProbeStatus.OK
                    401 -> {
                        val hasDigest = authHeaders1.any { it.startsWith("Digest ", ignoreCase = true) }
                        val hasBasic = authHeaders1.any { it.startsWith("Basic", ignoreCase = true) }
                        val digestHeader = authHeaders1.firstOrNull { it.startsWith("Digest ", ignoreCase = true) }

                        val authHeader = when {
                            digestHeader != null -> {
                                val challenge = DigestAuth.parseDigestChallenge(digestHeader)
                                challenge?.let {
                                    DigestAuth.buildAuthorizationHeader(
                                        challenge = it,
                                        username = profile.username,
                                        password = profile.password,
                                        method = "DESCRIBE",
                                        uri = rtspUri
                                    )
                                }
                            }
                            hasBasic -> okhttp3.Credentials.basic(profile.username, profile.password, Charsets.UTF_8)
                            else -> null
                        } ?: return@runCatching RtspProbeStatus.AUTH_REJECTED

                        val second = sendDescribe(cseq = 2, authHeader = authHeader)
                            ?: return@runCatching if (hasDigest && !hasBasic) RtspProbeStatus.DIGEST_ONLY_WARNING else RtspProbeStatus.OK
                        val (code2, _) = second
                        when {
                            code2 in 200..299 && hasDigest && !hasBasic -> RtspProbeStatus.DIGEST_ONLY_WARNING
                            code2 in 200..299 -> RtspProbeStatus.OK
                            code2 == 401 -> RtspProbeStatus.AUTH_REJECTED
                            else -> RtspProbeStatus.OK
                        }
                    }
                    else -> RtspProbeStatus.OK
                }
            }
        }.getOrElse { RtspProbeStatus.PORT_CLOSED }
    }

    private fun fetchXmlOrNull(client: OkHttpClient, url: String): String? {
        return try {
            val request = Request.Builder().url(url).get().build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) response.body.string() else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun friendlyNetworkError(e: Exception, profile: NvrProfile): String {
        val msg = e.message.orEmpty()
        return when {
            msg.contains("ECONNREFUSED", ignoreCase = true) ->
                "Connection refused by ${profile.host}:${profile.httpPort}. Check the HTTP port."
            msg.contains("EHOSTUNREACH", ignoreCase = true) || msg.contains("ENETUNREACH", ignoreCase = true) ->
                "Cannot reach ${profile.host}. Make sure the TV is on the same network as the NVR."
            msg.contains("timeout", ignoreCase = true) || msg.contains("timed out", ignoreCase = true) ->
                "Timed out connecting to ${profile.host}:${profile.httpPort}. Check the IP address."
            msg.contains("UnknownHost", ignoreCase = true) ->
                "Could not find host '${profile.host}'. Check the spelling."
            else -> "Could not connect to NVR: ${e.localizedMessage ?: e.javaClass.simpleName}"
        }
    }

    companion object {

        internal fun parseRtspStatusCode(statusLine: String): Int? {
            val parts = statusLine.trim().split(Regex("\\s+"))
            if (parts.size < 2 || !parts[0].startsWith("RTSP/", ignoreCase = true)) return null
            return parts[1].toIntOrNull()
        }

        fun buildLiveRtspUrl(profile: NvrProfile, channel: CameraChannel, subStream: Boolean): String {
            val streamId = if (subStream) channel.subStreamId else channel.mainStreamId
            val credentials = buildRtspUserInfo(profile.username, profile.password)
            return "rtsp://$credentials${profile.host.trim()}:${profile.rtspPort}/Streaming/Channels/$streamId"
        }

        fun rewritePlaybackUri(rawUri: String, profile: NvrProfile): String {
            val trimmed = rawUri.trim()
            if (trimmed.isEmpty()) return ""
            val credentials = buildRtspUserInfo(profile.username, profile.password)
            return try {
                val parsed = URI(trimmed)
                val pathAndQuery = buildString {
                    append(parsed.rawPath.orEmpty().ifEmpty { "/" })
                    if (!parsed.rawQuery.isNullOrEmpty()) {
                        append("?")
                        append(parsed.rawQuery)
                    }
                }
                "rtsp://$credentials${profile.host.trim()}:${profile.rtspPort}$pathAndQuery"
            } catch (_: Exception) {
                trimmed
            }
        }

        fun buildRtspUserInfo(username: String, password: String): String {
            if (username.isEmpty()) return ""
            val encUser = percentEncodeUserInfo(username)
            val encPass = percentEncodeUserInfo(password)
            return "$encUser:$encPass@"
        }

        internal fun percentEncodeUserInfo(value: String): String {
            val sb = StringBuilder()
            for (b in value.toByteArray(Charsets.UTF_8)) {
                val c = b.toInt() and 0xFF
                val isUnreserved = (c in 'a'.code..'z'.code) ||
                    (c in 'A'.code..'Z'.code) ||
                    (c in '0'.code..'9'.code) ||
                    c == '-'.code || c == '.'.code || c == '_'.code || c == '~'.code
                if (isUnreserved) {
                    sb.append(c.toChar())
                } else {
                    sb.append("%%%02X".format(c))
                }
            }
            return sb.toString()
        }

        fun parseDeviceInfo(xml: String): DeviceInfo {
            val doc = parseXml(xml) ?: return DeviceInfo("Hikvision NVR", "Unknown model", "", "")
            return DeviceInfo(
                deviceName = firstTagText(doc, "deviceName").ifBlank { "Hikvision NVR" },
                model = firstTagText(doc, "model").ifBlank { "Hikvision NVR" },
                serialNumber = firstTagText(doc, "serialNumber"),
                firmwareVersion = firstTagText(doc, "firmwareVersion")
            )
        }

        fun parseInputProxyChannels(xml: String): List<CameraChannel> {
            val doc = parseXml(xml) ?: return emptyList()
            val nodes = doc.getElementsByTagName("InputProxyChannel")
            val channels = mutableListOf<CameraChannel>()
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as? Element ?: continue
                val id = childTagText(el, "id").toIntOrNull() ?: continue
                val name = childTagText(el, "name").ifBlank { "Camera $id" }
                val enabled = childTagText(el, "enabled")
                val online = !enabled.equals("false", ignoreCase = true)
                channels += CameraChannel(
                    id = id,
                    name = name,
                    online = online,
                    mainStreamId = id * 100 + 1,
                    subStreamId = id * 100 + 2
                )
            }
            return channels.sortedBy { it.id }
        }

        fun parseInputProxyStatuses(xml: String): Map<Int, Boolean> {
            val doc = parseXml(xml) ?: return emptyMap()
            val nodes = doc.getElementsByTagName("InputProxyChannelStatus")
            val result = LinkedHashMap<Int, Boolean>()
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as? Element ?: continue
                val id = childTagText(el, "id").toIntOrNull() ?: continue
                val onlineText = childTagText(el, "online")
                if (onlineText.isNotBlank()) {
                    result[id] = onlineText.equals("true", ignoreCase = true)
                }
            }
            return result
        }

        fun parseVideoInputChannels(xml: String): List<CameraChannel> {
            val doc = parseXml(xml) ?: return emptyList()
            val nodes = doc.getElementsByTagName("VideoInputChannel")
            val channels = mutableListOf<CameraChannel>()
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as? Element ?: continue
                val id = childTagText(el, "id").toIntOrNull() ?: continue
                val name = childTagText(el, "name").ifBlank { "Camera $id" }
                channels += CameraChannel(
                    id = id,
                    name = name,
                    online = true,
                    mainStreamId = id * 100 + 1,
                    subStreamId = id * 100 + 2
                )
            }
            return channels.sortedBy { it.id }
        }

        fun parseStreamingChannels(xml: String): Map<Int, Pair<Int, Int>> {
            val doc = parseXml(xml) ?: return emptyMap()
            val nodes = doc.getElementsByTagName("StreamingChannel")
            val mainByCh = LinkedHashMap<Int, Int>()
            val subByCh = LinkedHashMap<Int, Int>()
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as? Element ?: continue
                val streamId = childTagText(el, "id").toIntOrNull() ?: continue
                if (streamId < 101) continue
                val channelId = streamId / 100
                val streamNum = streamId % 100
                if (streamNum == 1) mainByCh[channelId] = streamId
                if (streamNum == 2) subByCh[channelId] = streamId
            }
            val result = LinkedHashMap<Int, Pair<Int, Int>>()
            val allChannels = (mainByCh.keys + subByCh.keys).sorted()
            for (ch in allChannels) {
                val mainId = mainByCh[ch] ?: (ch * 100 + 1)
                // Always keep the standard Hikvision LQ sub-stream (ch*100 + 2) for grid/PiP
                // even when /ISAPI/Streaming/channels omits sub-stream entries.
                val subId = subByCh[ch] ?: (ch * 100 + 2)
                result[ch] = mainId to subId
            }
            return result
        }

        fun parseRecordingSearchResult(xml: String, channelId: Int, fallbackTrackId: Int): List<RecordingClip> {
            val doc = parseXml(xml) ?: return emptyList()
            val nodes = doc.getElementsByTagName("searchMatchItem")
            val clips = mutableListOf<RecordingClip>()
            for (i in 0 until nodes.length) {
                val el = nodes.item(i) as? Element ?: continue
                val trackId = firstDescendantText(el, "trackID").toIntOrNull() ?: fallbackTrackId
                val startIso = firstDescendantText(el, "startTime")
                val endIso = firstDescendantText(el, "endTime")
                val uri = firstDescendantText(el, "playbackURI")
                if (startIso.isBlank() || uri.isBlank()) continue
                val startMs = parseIsoToEpochMs(startIso)
                val endMs = parseIsoToEpochMs(endIso).takeIf { it >= startMs } ?: startMs
                clips += RecordingClip(
                    trackId = trackId,
                    channelId = channelId,
                    startTimeIso = startIso,
                    endTimeIso = endIso,
                    startEpochMs = startMs,
                    endEpochMs = endMs,
                    playbackUri = uri
                )
            }
            return clips
        }

        internal fun parseIsoToEpochMs(iso: String): Long {
            return try {
                Instant.parse(iso.trim()).toEpochMilli()
            } catch (_: Exception) {
                try {
                    // Some Hikvision firmwares omit trailing Z
                    Instant.parse(iso.trim() + "Z").toEpochMilli()
                } catch (_: Exception) {
                    0L
                }
            }
        }

        private fun parseXml(xml: String): Document? {
            if (xml.isBlank()) return null
            return try {
                val factory = DocumentBuilderFactory.newInstance().apply {
                    isNamespaceAware = false
                    runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
                    runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
                    runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
                }
                factory.newDocumentBuilder().parse(InputSource(StringReader(xml.trim())))
            } catch (_: Exception) {
                null
            }
        }

        private fun firstTagText(doc: Document, tagName: String): String {
            val list = doc.getElementsByTagName(tagName)
            if (list.length == 0) return ""
            return list.item(0)?.textContent?.trim().orEmpty()
        }

        private fun childTagText(parent: Element, tagName: String): String {
            var node = parent.firstChild
            while (node != null) {
                if (node is Element && node.tagName.equals(tagName, ignoreCase = true)) {
                    return node.textContent?.trim().orEmpty()
                }
                node = node.nextSibling
            }
            return firstDescendantText(parent, tagName)
        }

        private fun firstDescendantText(parent: Element, tagName: String): String {
            val list = parent.getElementsByTagName(tagName)
            if (list.length == 0) return ""
            return list.item(0)?.textContent?.trim().orEmpty()
        }
    }
}
