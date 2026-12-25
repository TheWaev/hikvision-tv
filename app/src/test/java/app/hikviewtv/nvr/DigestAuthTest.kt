package app.hikviewtv.nvr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DigestAuthTest {

    @Test
    fun parsesStandardHikvisionDigestChallenge() {
        val header = """Digest qop="auth", realm="DS-7608NI-K2", nonce="4e5f6a7b8c9d", stale="FALSE", opaque="abc123""""
        val parsed = DigestAuth.parseDigestChallenge(header)
        assertNotNull(parsed)
        assertEquals("DS-7608NI-K2", parsed!!.realm)
        assertEquals("4e5f6a7b8c9d", parsed.nonce)
        assertEquals("auth", parsed.qop)
        assertEquals("abc123", parsed.opaque)
        assertEquals("MD5", parsed.algorithm)
        assertEquals(false, parsed.stale)
    }

    @Test
    fun rejectsNonDigestHeader() {
        assertNull(DigestAuth.parseDigestChallenge("Basic realm=\"Hikvision\""))
    }

    @Test
    fun buildsValidMd5DigestResponsePerRfc2617() {
        // Known RFC 2617 vector
        val challenge = DigestChallenge(
            realm = "testrealm@host.com",
            nonce = "dcd98b7102dd2f0e8b11d0f600bfb0c093",
            qop = "auth",
            opaque = "5ccc069c403ebaf9f0171e9517f40e41",
            algorithm = "MD5",
            stale = false
        )
        val auth = DigestAuth.buildAuthorizationHeader(
            challenge = challenge,
            username = "Mufasa",
            password = "Circle Of Life",
            method = "GET",
            uri = "/dir/index.html",
            nonceCount = 1,
            clientNonce = "0a4f113b"
        )
        assertTrue(auth.startsWith("Digest "))
        assertTrue(auth.contains("""response="6629fae49393a05397450978507c4ef1""""))
        assertTrue(auth.contains("qop=auth"))
        assertTrue(auth.contains("nc=00000001"))
        assertTrue(auth.contains("""opaque="5ccc069c403ebaf9f0171e9517f40e41""""))
    }

    @Test
    fun supportsSha256Algorithm() {
        val challenge = DigestChallenge(
            realm = "NVR",
            nonce = "nonce123",
            qop = "auth",
            opaque = null,
            algorithm = "SHA-256",
            stale = false
        )
        val auth = DigestAuth.buildAuthorizationHeader(
            challenge = challenge,
            username = "admin",
            password = "secret",
            method = "GET",
            uri = "/ISAPI/System/deviceInfo",
            nonceCount = 1,
            clientNonce = "deadbeef"
        )
        assertTrue(auth.contains("algorithm=SHA-256"))
        val responseHex = Regex("""response="([0-9a-f]+)"""").find(auth)?.groupValues?.get(1)
        assertNotNull(responseHex)
        assertEquals(64, responseHex!!.length)
    }
}
