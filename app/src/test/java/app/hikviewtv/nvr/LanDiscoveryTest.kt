package app.hikviewtv.nvr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class LanDiscoveryTest {

    @Test
    fun parsesSadpProbeMatchXml() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <ProbeMatch>
                <Uuid>12345</Uuid>
                <Types>inquiry</Types>
                <DeviceDescription>DS-7608NI-K2</DeviceDescription>
                <DeviceSN>DS-7608NI-K20820220101</DeviceSN>
                <IPv4Address>192.168.1.64</IPv4Address>
                <HttpPort>8080</HttpPort>
            </ProbeMatch>
        """.trimIndent()

        val device = LanDiscovery.parseSadpResponse(xml, fallbackIp = "192.168.1.99")
        assertNotNull(device)
        assertEquals("192.168.1.64", device!!.ip)
        assertEquals(8080, device.httpPort)
        assertEquals("DS-7608NI-K2", device.model)
        assertEquals("Hikvision SADP", device.source)
    }

    @Test
    fun parsesOnvifProbeMatchSoap() {
        val soap = """
            <env:Envelope xmlns:env="http://www.w3.org/2003/05/soap-envelope" xmlns:d="http://schemas.xmlsoap.org/ws/2005/04/discovery">
              <env:Body>
                <d:ProbeMatches>
                  <d:ProbeMatch>
                    <d:Scopes>onvif://www.onvif.org/hardware/DS-7616NI onvif://www.onvif.org/name/Hikvision%20NVR</d:Scopes>
                    <d:XAddrs>http://192.168.1.70:80/onvif/device_service</d:XAddrs>
                  </d:ProbeMatch>
                </d:ProbeMatches>
              </env:Body>
            </env:Envelope>
        """.trimIndent()

        val device = LanDiscovery.parseOnvifResponse(soap, fallbackIp = "192.168.1.70")
        assertNotNull(device)
        assertEquals("192.168.1.70", device!!.ip)
        assertEquals(80, device.httpPort)
        assertEquals("Hikvision NVR", device.deviceName)
        assertEquals("DS-7616NI", device.model)
        assertEquals("ONVIF", device.source)
    }
}
