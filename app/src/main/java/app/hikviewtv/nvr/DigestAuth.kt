package app.hikviewtv.nvr

import okhttp3.Authenticator
import okhttp3.Credentials
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicInteger

data class DigestChallenge(
    val realm: String,
    val nonce: String,
    val qop: String?,
    val opaque: String?,
    val algorithm: String,
    val stale: Boolean
)

object DigestAuth {
    private val random = SecureRandom()

    fun parseDigestChallenge(headerValue: String): DigestChallenge? {
        val trimmed = headerValue.trim()
        if (!trimmed.startsWith("Digest ", ignoreCase = true)) return null
        val paramsPart = trimmed.substring(7)
        val params = parseKeyValuePairs(paramsPart)
        val realm = params["realm"] ?: return null
        val nonce = params["nonce"] ?: return null
        return DigestChallenge(
            realm = realm,
            nonce = nonce,
            qop = params["qop"],
            opaque = params["opaque"],
            algorithm = params["algorithm"] ?: "MD5",
            stale = params["stale"].equals("true", ignoreCase = true)
        )
    }

    internal fun parseKeyValuePairs(input: String): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        var i = 0
        val n = input.length
        while (i < n) {
            while (i < n && (input[i] == ' ' || input[i] == ',' || input[i] == '\t')) i++
            if (i >= n) break
            val keyStart = i
            while (i < n && input[i] != '=' && input[i] != ',') i++
            val key = input.substring(keyStart, i).trim().lowercase()
            if (i >= n || input[i] != '=') continue
            i++ // skip '='
            while (i < n && input[i] == ' ') i++
            val value = if (i < n && input[i] == '"') {
                i++ // skip opening quote
                val sb = StringBuilder()
                while (i < n && input[i] != '"') {
                    if (input[i] == '\\' && i + 1 < n) {
                        i++
                    }
                    sb.append(input[i])
                    i++
                }
                if (i < n && input[i] == '"') i++
                sb.toString()
            } else {
                val valStart = i
                while (i < n && input[i] != ',') i++
                input.substring(valStart, i).trim()
            }
            if (key.isNotEmpty()) {
                result[key] = value
            }
        }
        return result
    }

    fun buildAuthorizationHeader(
        challenge: DigestChallenge,
        username: String,
        password: String,
        method: String,
        uri: String,
        nonceCount: Int = 1,
        clientNonce: String = generateCnonce()
    ): String {
        val normalizedAlgo = challenge.algorithm.uppercase()
        val digestName = when {
            normalizedAlgo.startsWith("SHA-256") -> "SHA-256"
            normalizedAlgo.startsWith("SHA-512") -> "SHA-512"
            else -> "MD5"
        }

        val ha1Base = hash(digestName, "$username:${challenge.realm}:$password")
        val ha1 = if (normalizedAlgo.endsWith("-SESS")) {
            hash(digestName, "$ha1Base:${challenge.nonce}:$clientNonce")
        } else {
            ha1Base
        }
        val ha2 = hash(digestName, "${method.uppercase()}:$uri")

        val qopOptions = challenge.qop
            ?.split(",")
            ?.map { it.trim().lowercase() }
            ?: emptyList()
        val selectedQop = when {
            "auth" in qopOptions -> "auth"
            else -> null
        }

        val ncHex = nonceCount.toString(16).padStart(8, '0')
        val responseDigest = if (selectedQop != null) {
            hash(digestName, "$ha1:${challenge.nonce}:$ncHex:$clientNonce:$selectedQop:$ha2")
        } else {
            hash(digestName, "$ha1:${challenge.nonce}:$ha2")
        }

        val parts = mutableListOf(
            """username="${escapeQuotes(username)}"""",
            """realm="${escapeQuotes(challenge.realm)}"""",
            """nonce="${escapeQuotes(challenge.nonce)}"""",
            """uri="${escapeQuotes(uri)}"""",
            """response="$responseDigest""""
        )

        if (challenge.algorithm.isNotBlank()) {
            parts += "algorithm=${challenge.algorithm}"
        }
        if (selectedQop != null) {
            parts += "qop=$selectedQop"
            parts += "nc=$ncHex"
            parts += """cnonce="$clientNonce""""
        }
        if (!challenge.opaque.isNullOrEmpty()) {
            parts += """opaque="${escapeQuotes(challenge.opaque)}""""
        }

        return "Digest " + parts.joinToString(", ")
    }

    private fun escapeQuotes(value: String): String = value.replace("\\", "\\\\").replace("\"", "\\\"")

    private fun hash(algorithm: String, input: String): String {
        val digest = MessageDigest.getInstance(algorithm).digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun generateCnonce(): String {
        val bytes = ByteArray(16)
        random.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }
}

class HikvisionAuthenticator(
    private val username: String,
    private val password: String
) : Authenticator {
    private val nonceCounter = AtomicInteger(0)

    override fun authenticate(route: Route?, response: Response): Request? {
        val attempts = responseCount(response)
        val headers = response.headers("WWW-Authenticate")
        val digestHeader = headers.firstOrNull { it.trim().startsWith("Digest ", ignoreCase = true) }

        if (digestHeader != null) {
            val challenge = DigestAuth.parseDigestChallenge(digestHeader) ?: return null
            val maxAttempts = if (challenge.stale) 3 else 2
            if (attempts >= maxAttempts) return null

            val uri = buildRequestUri(response.request)
            val authValue = DigestAuth.buildAuthorizationHeader(
                challenge = challenge,
                username = username,
                password = password,
                method = response.request.method,
                uri = uri,
                nonceCount = nonceCounter.incrementAndGet()
            )
            return response.request.newBuilder()
                .header("Authorization", authValue)
                .build()
        }

        val basicHeader = headers.firstOrNull { it.trim().startsWith("Basic", ignoreCase = true) }
        if (basicHeader != null) {
            if (attempts >= 2) return null
            return response.request.newBuilder()
                .header("Authorization", Credentials.basic(username, password, Charsets.UTF_8))
                .build()
        }

        return null
    }

    private fun buildRequestUri(request: Request): String {
        val url = request.url
        val path = url.encodedPath
        val query = url.encodedQuery
        return if (query.isNullOrEmpty()) path else "$path?$query"
    }

    private fun responseCount(response: Response): Int {
        var count = 1
        var prior = response.priorResponse
        while (prior != null) {
            count++
            prior = prior.priorResponse
        }
        return count
    }
}
