package app.hikviewtv.nvr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HikvisionIsapiClientTest {

    @Test
    fun parsesDeviceInfoXml() {
        val xml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <DeviceInfo xmlns="http://www.hikvision.com/ver20/XMLSchema">
                <deviceName>InLaws NVR</deviceName>
                <model>DS-7608NI-I2/8P</model>
                <serialNumber>DS-7608NI-I220240101AAWR123456789</serialNumber>
                <firmwareVersion>V4.61.025</firmwareVersion>
            </DeviceInfo>
        """.trimIndent()

        val info = HikvisionIsapiClient.parseDeviceInfo(xml)
        assertEquals("InLaws NVR", info.deviceName)
        assertEquals("DS-7608NI-I2/8P", info.model)
        assertEquals("V4.61.025", info.firmwareVersion)
    }

    @Test
    fun parsesInputProxyChannelsAndStatuses() {
        val channelsXml = """
            <InputProxyChannelList xmlns="http://www.hikvision.com/ver20/XMLSchema">
                <InputProxyChannel>
                    <id>2</id>
                    <name>Back Garden</name>
                </InputProxyChannel>
                <InputProxyChannel>
                    <id>1</id>
                    <name>Front Driveway</name>
                </InputProxyChannel>
            </InputProxyChannelList>
        """.trimIndent()

        val statusXml = """
            <InputProxyChannelStatusList>
                <InputProxyChannelStatus><id>1</id><online>true</online></InputProxyChannelStatus>
                <InputProxyChannelStatus><id>2</id><online>false</online></InputProxyChannelStatus>
            </InputProxyChannelStatusList>
        """.trimIndent()

        val channels = HikvisionIsapiClient.parseInputProxyChannels(channelsXml)
        assertEquals(2, channels.size)
        assertEquals(1, channels[0].id)
        assertEquals("Front Driveway", channels[0].name)
        assertEquals(101, channels[0].mainStreamId)
        assertEquals(102, channels[0].subStreamId)

        val statuses = HikvisionIsapiClient.parseInputProxyStatuses(statusXml)
        assertTrue(statuses[1] == true)
        assertFalse(statuses[2] == true)
    }

    @Test
    fun encodesSpecialCharactersInRtspPassword() {
        val profile = NvrProfile(
            host = "192.168.1.64",
            rtspPort = 554,
            username = "admin",
            password = "P@ss:w/rd#1!"
        )
        val ch = CameraChannel(id = 3, name = "Side Gate")
        val mainUrl = HikvisionIsapiClient.buildLiveRtspUrl(profile, ch, subStream = false)
        val subUrl = HikvisionIsapiClient.buildLiveRtspUrl(profile, ch, subStream = true)

        assertEquals(
            "rtsp://admin:P%40ss%3Aw%2Frd%231%21@192.168.1.64:554/Streaming/Channels/301",
            mainUrl
        )
        assertEquals(
            "rtsp://admin:P%40ss%3Aw%2Frd%231%21@192.168.1.64:554/Streaming/Channels/302",
            subUrl
        )
    }

    @Test
    fun parsesRecordingsAndRewritesPlaybackUri() {
        val xml = """
            <CMSearchResult xmlns="http://www.hikvision.com/ver20/XMLSchema">
                <matchList>
                    <searchMatchItem>
                        <trackID>101</trackID>
                        <timeSpan>
                            <startTime>2026-12-25T08:00:00Z</startTime>
                            <endTime>2026-12-25T08:15:30Z</endTime>
                        </timeSpan>
                        <mediaSegmentDescriptor>
                            <playbackURI>rtsp://192.168.1.64/Streaming/tracks/101/?starttime=20261225T080000Z&amp;endtime=20261225T081530Z&amp;name=ch01_0001</playbackURI>
                        </mediaSegmentDescriptor>
                    </searchMatchItem>
                </matchList>
            </CMSearchResult>
        """.trimIndent()

        val clips = HikvisionIsapiClient.parseRecordingSearchResult(xml, channelId = 1, fallbackTrackId = 101)
        assertEquals(1, clips.size)
        assertEquals(930L, clips[0].durationSeconds)

        val profile = NvrProfile(host = "10.0.0.50", rtspPort = 1554, username = "tvuser", password = "my@pass")
        val rewritten = HikvisionIsapiClient.rewritePlaybackUri(clips[0].playbackUri, profile)
        assertEquals(
            "rtsp://tvuser:my%40pass@10.0.0.50:1554/Streaming/tracks/101/?starttime=20261225T080000Z&endtime=20261225T081530Z&name=ch01_0001",
            rewritten
        )
    }

    @Test
    fun keepsSubStreamIdWhenIsapiStreamingChannelsOnlyListsMainStreams() {
        val xml = """
            <StreamingChannelList xmlns="http://www.hikvision.com/ver20/XMLSchema">
                <StreamingChannel><id>101</id></StreamingChannel>
                <StreamingChannel><id>201</id></StreamingChannel>
            </StreamingChannelList>
        """.trimIndent()

        val map = HikvisionIsapiClient.parseStreamingChannels(xml)
        assertEquals(101 to 102, map[1])
        assertEquals(201 to 202, map[2])
    }

    @Test
    fun parsesRtspStatusCodes() {
        assertEquals(200, HikvisionIsapiClient.parseRtspStatusCode("RTSP/1.0 200 OK"))
        assertEquals(401, HikvisionIsapiClient.parseRtspStatusCode("RTSP/1.0 401 Unauthorized"))
        assertEquals(404, HikvisionIsapiClient.parseRtspStatusCode("RTSP/1.0 404 Stream Not Found"))
        assertEquals(null, HikvisionIsapiClient.parseRtspStatusCode("HTTP/1.1 200 OK"))
    }
}
