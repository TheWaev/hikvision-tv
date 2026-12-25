package app.hikviewtv.setup

import app.hikviewtv.nvr.DiscoveredNvr
import app.hikviewtv.nvr.NvrProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder

/**
 * Tiny temporary HTTP server that runs ONLY while the TV's Setup screen is open.
 * Lets you scan a QR code with your phone on the same Wi-Fi and enter the Hikvision NVR
 * IP address, ports, username, and password without wrestling with an on-screen TV keyboard.
 */
class PhoneSetupServer(
    private val port: Int = DEFAULT_PORT,
    private val currentProfileProvider: () -> NvrProfile,
    private val discoveredProvider: () -> List<DiscoveredNvr>,
    private val onProfileSubmitted: (NvrProfile) -> Unit
) {
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    fun start(scope: CoroutineScope): Boolean {
        stop()
        return runCatching {
            val ss = ServerSocket(port)
            serverSocket = ss
            acceptJob = scope.launch(Dispatchers.IO) {
                while (isActive && !ss.isClosed) {
                    val client = runCatching { ss.accept() }.getOrNull() ?: break
                    launch(Dispatchers.IO) {
                        handleClient(client)
                    }
                }
            }
            true
        }.getOrDefault(false)
    }

    fun stop() {
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            s.soTimeout = 5000
            val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.UTF_8))
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            val method = parts.getOrNull(0)?.uppercase() ?: return
            val path = parts.getOrNull(1) ?: "/"

            var contentLength = 0
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
                if (line.startsWith("Content-Length:", ignoreCase = true)) {
                    contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
                }
            }

            if (method == "POST" && path.startsWith("/save")) {
                val bodyChars = CharArray(contentLength.coerceIn(0, 16_384))
                var read = 0
                while (read < bodyChars.size) {
                    val r = reader.read(bodyChars, read, bodyChars.size - read)
                    if (r == -1) break
                    read += r
                }
                val form = parseFormUrlEncoded(String(bodyChars, 0, read))
                val existing = currentProfileProvider()
                val updated = existing.copy(
                    name = form["name"]?.trim().takeUnless { it.isNullOrBlank() } ?: "Hikvision NVR",
                    host = form["host"]?.trim().orEmpty(),
                    httpPort = form["httpPort"]?.toIntOrNull()?.coerceIn(1, 65535) ?: 80,
                    rtspPort = form["rtspPort"]?.toIntOrNull()?.coerceIn(1, 65535) ?: 554,
                    useHttps = form["useHttps"] == "on",
                    username = form["username"]?.trim().takeUnless { it.isNullOrBlank() } ?: "admin",
                    password = form["password"].orEmpty(),
                    fallbackChannelCount = form["channels"]?.toIntOrNull()?.coerceIn(1, 32) ?: 4,
                    useTcpTransport = form["useTcp"] != "off"
                )
                onProfileSubmitted(updated)
                sendHtml(s, buildSavedPage(updated))
            } else {
                sendHtml(s, buildFormPage(currentProfileProvider(), discoveredProvider()))
            }
        }
    }

    private fun parseFormUrlEncoded(body: String): Map<String, String> {
        if (body.isBlank()) return emptyMap()
        return body.split("&").mapNotNull { pair ->
            val idx = pair.indexOf('=')
            if (idx < 0) return@mapNotNull null
            val key = URLDecoder.decode(pair.substring(0, idx), "UTF-8")
            val value = URLDecoder.decode(pair.substring(idx + 1), "UTF-8")
            key to value
        }.toMap()
    }

    private fun sendHtml(socket: Socket, html: String) {
        val bytes = html.toByteArray(Charsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: text/html; charset=utf-8\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Connection: close\r\n\r\n")
        }
        val out = socket.getOutputStream()
        out.write(headers.toByteArray(Charsets.UTF_8))
        out.write(bytes)
        out.flush()
    }

    private fun esc(text: String): String = text
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")

    private fun buildFormPage(profile: NvrProfile, discovered: List<DiscoveredNvr>): String {
        val discoveredHtml = if (discovered.isEmpty()) {
            ""
        } else {
            val buttons = discovered.joinToString("\n") { d ->
                """<button type="button" class="chip" onclick="fillNvr('${esc(d.ip)}', ${d.httpPort}, '${esc(d.displayTitle)}')">
                    <strong>${esc(d.displayTitle)}</strong><br/><span>${esc(d.ip)}:${d.httpPort} (${esc(d.source)})</span>
                </button>"""
            }
            """<div class="card"><h3>Found on your network</h3><div class="chips">$buttons</div></div>"""
        }

        return """<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width, initial-scale=1"/>
<title>HikView TV Setup</title>
<style>
  body { font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; background:#F4F5F7; color:#14181F; margin:0; padding:18px; }
  .wrap { max-width:480px; margin:0 auto; }
  h1 { font-size:22px; margin:0 0 6px; color:#D71820; }
  p { color:#525866; font-size:14px; margin:0 0 18px; }
  .card { background:#FFFFFF; border:1px solid #D5DCE6; border-radius:14px; padding:16px; margin-bottom:16px; box-shadow:0 1px 3px rgba(15,23,42,0.06); }
  h3 { margin:0 0 10px; font-size:15px; color:#14181F; }
  label { display:block; font-size:13px; color:#525866; font-weight:600; margin:12px 0 4px; }
  input[type=text], input[type=password], input[type=number] {
    width:100%; box-sizing:border-box; padding:11px 12px; border-radius:10px;
    border:1px solid #C8D1DE; background:#F8FAFC; color:#14181F; font-size:16px;
  }
  .row { display:grid; grid-template-columns:1fr 1fr; gap:10px; }
  .check { display:flex; align-items:center; gap:10px; margin-top:14px; font-size:14px; color:#14181F; font-weight:500; }
  .btn { width:100%; margin-top:18px; padding:14px; border:none; border-radius:10px;
    background:#D71820; color:#FFFFFF; font-weight:700; font-size:16px; cursor:pointer; }
  .chips { display:flex; flex-direction:column; gap:8px; }
  .chip { text-align:left; background:#FDECEC; border:1px solid #D71820; color:#14181F;
    border-radius:10px; padding:10px 12px; cursor:pointer; font-size:14px; }
  .chip span { color:#525866; font-size:12px; }
</style>
<script>
  function fillNvr(ip, port, title) {
    document.getElementById('host').value = ip;
    document.getElementById('httpPort').value = port;
    if (title) document.getElementById('name').value = title;
  }
</script>
</head>
<body>
<div class="wrap">
  <h1>HikView TV Setup</h1>
  <p>Enter your Hikvision NVR details below to send them straight to the TV.</p>
  $discoveredHtml
  <form class="card" method="POST" action="/save">
    <label for="name">NVR Name</label>
    <input id="name" name="name" type="text" value="${esc(profile.name)}" placeholder="e.g. House NVR"/>

    <label for="host">NVR IP Address or Hostname</label>
    <input id="host" name="host" type="text" required value="${esc(profile.host)}" placeholder="e.g. 192.168.1.64"/>

    <div class="row">
      <div>
        <label for="httpPort">HTTP Port</label>
        <input id="httpPort" name="httpPort" type="number" value="${profile.httpPort}"/>
      </div>
      <div>
        <label for="rtspPort">RTSP Port</label>
        <input id="rtspPort" name="rtspPort" type="number" value="${profile.rtspPort}"/>
      </div>
    </div>

    <label for="username">Username</label>
    <input id="username" name="username" type="text" value="${esc(profile.username)}" autocomplete="username"/>

    <label for="password">Password</label>
    <input id="password" name="password" type="password" value="${esc(profile.password)}" autocomplete="current-password"/>

    <label for="channels">Fallback Camera Count (if auto-list is restricted)</label>
    <input id="channels" name="channels" type="number" min="1" max="32" value="${profile.fallbackChannelCount}"/>

    <label class="check">
      <input type="checkbox" name="useHttps" ${if (profile.useHttps) "checked" else ""}/> Use HTTPS for NVR login
    </label>

    <button class="btn" type="submit">Send to TV &amp; Connect</button>
  </form>
</div>
</body>
</html>"""
    }

    private fun buildSavedPage(profile: NvrProfile): String = """<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width, initial-scale=1"/>
<title>Sent to TV</title>
<style>
  body { font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; background:#F4F5F7; color:#14181F; margin:0; padding:32px 18px; text-align:center; }
  .box { max-width:420px; margin:40px auto; background:#FFFFFF; border:1.5px solid #15803D; border-radius:16px; padding:24px; box-shadow:0 2px 8px rgba(15,23,42,0.08); }
  h1 { color:#15803D; margin:0 0 10px; font-size:22px; }
  p { color:#525866; font-size:15px; line-height:1.5; }
  a { display:inline-block; margin-top:16px; color:#D71820; text-decoration:none; font-weight:700; }
</style>
</head>
<body>
<div class="box">
  <h1>Sent to TV</h1>
  <p>Connecting to <strong>${esc(profile.host)}</strong> as <strong>${esc(profile.username)}</strong>. Look at your TV screen now.</p>
  <a href="/">Edit details again</a>
</div>
</body>
</html>"""

    companion object {
        const val DEFAULT_PORT = 8765
    }
}
