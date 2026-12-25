package app.hikviewtv.nvr

import android.content.Context
import android.net.wifi.WifiManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.net.URI
import java.util.UUID

/**
 * Discovers Hikvision NVRs and ONVIF cameras/NVRs on the local network using:
 *  1. Hikvision SADP multicast UDP (239.255.255.250:37020)
 *  2. ONVIF WS-Discovery multicast UDP (239.255.255.250:3702)
 */
object LanDiscovery {

    private const val SADP_MULTICAST = "239.255.255.250"
    private const val SADP_PORT = 37020
    private const val ONVIF_MULTICAST = "239.255.255.250"
    private const val ONVIF_PORT = 3702

    suspend fun discover(
        context: Context,
        timeoutMs: Long = 3_000L
    ): List<DiscoveredNvr> = withContext(Dispatchers.IO) {
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val multicastLock = runCatching {
            wifiManager?.createMulticastLock("hikview_discovery")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }.getOrNull()

        try {
            val results = LinkedHashMap<String, DiscoveredNvr>()
            coroutineScope {
                val sadpJob = async { probeSadp(timeoutMs) }
                val onvifJob = async { probeOnvif(timeoutMs) }

                // Prefer SADP results since they carry exact Hikvision model + HTTP port
                for (device in sadpJob.await()) {
                    results[device.ip] = device
                }
                for (device in onvifJob.await()) {
                    results.putIfAbsent(device.ip, device)
                }
            }
            results.values.toList()
        } finally {
            runCatching {
                if (multicastLock?.isHeld == true) multicastLock.release()
            }
        }
    }

    private fun probeSadp(timeoutMs: Long): List<DiscoveredNvr> {
        val found = LinkedHashMap<String, DiscoveredNvr>()
        val probeXml = """<?xml version="1.0" encoding="utf-8"?><Probe><Uuid>${UUID.randomUUID().toString().uppercase()}</Uuid><Types>inquiry</Types></Probe>"""
        val payload = probeXml.toByteArray(Charsets.UTF_8)

        runCatching {
            DatagramSocket().use { socket ->
                socket.broadcast = true
                socket.soTimeout = 400

                val multicastAddr = InetAddress.getByName(SADP_MULTICAST)
                socket.send(DatagramPacket(payload, payload.size, multicastAddr, SADP_PORT))
                runCatching {
                    val broadcastAddr = InetAddress.getByName("255.255.255.255")
                    socket.send(DatagramPacket(payload, payload.size, broadcastAddr, SADP_PORT))
                }

                val deadline = System.currentTimeMillis() + timeoutMs
                val buf = ByteArray(8192)
                while (System.currentTimeMillis() < deadline) {
                    try {
                        val packet = DatagramPacket(buf, buf.size)
                        socket.receive(packet)
                        val responseXml = String(packet.data, 0, packet.length, Charsets.UTF_8)
                        val senderIp = packet.address?.hostAddress.orEmpty()
                        parseSadpResponse(responseXml, senderIp)?.let { device ->
                            found[device.ip] = device
                        }
                    } catch (_: SocketTimeoutException) {
                        // Keep listening until deadline
                    }
                }
            }
        }
        return found.values.toList()
    }

    private fun probeOnvif(timeoutMs: Long): List<DiscoveredNvr> {
        val found = LinkedHashMap<String, DiscoveredNvr>()
        val msgId = "uuid:${UUID.randomUUID()}"
        val probeSoap = """<?xml version="1.0" encoding="UTF-8"?>
<e:Envelope xmlns:e="http://www.w3.org/2003/05/soap-envelope"
            xmlns:w="http://schemas.xmlsoap.org/ws/2004/08/addressing"
            xmlns:d="http://schemas.xmlsoap.org/ws/2005/04/discovery"
            xmlns:dn="http://www.onvif.org/ver10/network/wsdl">
  <e:Header>
    <w:MessageID>$msgId</w:MessageID>
    <w:To e:mustUnderstand="true">urn:schemas-xmlsoap-org:ws:2005:04:discovery</w:To>
    <w:Action a:mustUnderstand="true" xmlns:a="http://schemas.xmlsoap.org/ws/2004/08/addressing">http://schemas.xmlsoap.org/ws/2005/04/discovery/Probe</w:Action>
  </e:Header>
  <e:Body>
    <d:Probe>
      <d:Types>dn:NetworkVideoTransmitter</d:Types>
    </d:Probe>
  </e:Body>
</e:Envelope>"""
        val payload = probeSoap.toByteArray(Charsets.UTF_8)

        runCatching {
            DatagramSocket().use { socket ->
                socket.soTimeout = 400
                val multicastAddr = InetAddress.getByName(ONVIF_MULTICAST)
                socket.send(DatagramPacket(payload, payload.size, multicastAddr, ONVIF_PORT))

                val deadline = System.currentTimeMillis() + timeoutMs
                val buf = ByteArray(16384)
                while (System.currentTimeMillis() < deadline) {
                    try {
                        val packet = DatagramPacket(buf, buf.size)
                        socket.receive(packet)
                        val responseXml = String(packet.data, 0, packet.length, Charsets.UTF_8)
                        val senderIp = packet.address?.hostAddress.orEmpty()
                        parseOnvifResponse(responseXml, senderIp)?.let { device ->
                            found[device.ip] = device
                        }
                    } catch (_: SocketTimeoutException) {
                        // Keep listening until deadline
                    }
                }
            }
        }
        return found.values.toList()
    }

    internal fun parseSadpResponse(xml: String, fallbackIp: String): DiscoveredNvr? {
        if (!xml.contains("ProbeMatch", ignoreCase = true)) return null
        val ip = extractXmlTag(xml, "IPv4Address").ifBlank { fallbackIp }
        if (ip.isBlank()) return null
        val httpPort = extractXmlTag(xml, "HttpPort").toIntOrNull() ?: 80
        val model = extractXmlTag(xml, "DeviceDescription").ifBlank { "Hikvision NVR" }
        val serial = extractXmlTag(xml, "DeviceSN")
        return DiscoveredNvr(
            ip = ip,
            httpPort = httpPort,
            model = model,
            deviceName = model,
            serialNumber = serial,
            source = "Hikvision SADP"
        )
    }

    internal fun parseOnvifResponse(xml: String, fallbackIp: String): DiscoveredNvr? {
        if (!xml.contains("ProbeMatch", ignoreCase = true)) return null
        val xaddrs = extractXmlTag(xml, "XAddrs")
        var ip = fallbackIp
        var port = 80
        val firstUrl = xaddrs.split(Regex("\\s+")).firstOrNull { it.startsWith("http", ignoreCase = true) }
        if (firstUrl != null) {
            runCatching {
                val uri = URI(firstUrl)
                if (!uri.host.isNullOrBlank()) ip = uri.host
                if (uri.port > 0) port = uri.port
            }
        }
        if (ip.isBlank()) return null

        val scopes = extractXmlTag(xml, "Scopes")
        val nameFromScope = Regex("onvif://www\\.onvif\\.org/name/([^\\s]+)")
            .find(scopes)?.groupValues?.getOrNull(1)
            ?.replace("%20", " ")
            .orEmpty()
        val hardwareFromScope = Regex("onvif://www\\.onvif\\.org/hardware/([^\\s]+)")
            .find(scopes)?.groupValues?.getOrNull(1)
            ?.replace("%20", " ")
            .orEmpty()

        return DiscoveredNvr(
            ip = ip,
            httpPort = port,
            model = hardwareFromScope.ifBlank { "ONVIF NVR / Camera" },
            deviceName = nameFromScope.ifBlank { hardwareFromScope.ifBlank { "Network Recorder" } },
            source = "ONVIF"
        )
    }

    private fun extractXmlTag(xml: String, localName: String): String {
        val regex = Regex("<(?:[a-zA-Z0-9_-]+:)?$localName[^>]*>([^<]*)</(?:[a-zA-Z0-9_-]+:)?$localName>", RegexOption.IGNORE_CASE)
        return regex.find(xml)?.groupValues?.getOrNull(1)?.trim().orEmpty()
    }
}
