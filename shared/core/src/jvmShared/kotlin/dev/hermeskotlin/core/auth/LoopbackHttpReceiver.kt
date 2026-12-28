package dev.hermeskotlin.core.auth

import io.ktor.http.parseQueryString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException

/**
 * A one-request HTTP listener on 127.0.0.1 for the browser sign-in. The gateway only accepts a loopback IP
 * literal as the redirect (RFC 8252 §7.3). On Android the browser is answered with a redirect to [returnUri], a
 * link only this app opens, so it closes the browser tab and brings Luna back. The desktop has no such link
 * (null): the tab just says it's done.
 */
class LoopbackHttpReceiver(private val returnUri: String?) : LoopbackReceiver {

    override suspend fun start(): LoopbackListener = withContext(Dispatchers.IO) {
        Listener(ServerSocket(0, BACKLOG, InetAddress.getByName(LOOPBACK)), returnUri)
    }

    private class Listener(private val server: ServerSocket, private val returnUri: String?) : LoopbackListener {

        override val redirectUri = "http://$LOOPBACK:${server.localPort}$PATH"

        override suspend fun awaitCallback(): Map<String, String> = withContext(Dispatchers.IO) {
            // A short accept timeout, so a cancelled wait (the user gave up) stops listening promptly.
            server.soTimeout = ACCEPT_TIMEOUT_MS
            var query: Map<String, String>? = null
            while (query == null) {
                ensureActive()
                val socket = try {
                    server.accept()
                } catch (_: SocketTimeoutException) {
                    continue
                }
                // A connection the browser drops halfway (a preconnect) isn't the callback; keep listening.
                query = try {
                    socket.use(::answer)
                } catch (_: IOException) {
                    null
                }
            }
            query
        }

        /** The callback's query, or null for anything else the browser asks for (a favicon). */
        private fun answer(socket: Socket): Map<String, String>? {
            socket.soTimeout = READ_TIMEOUT_MS
            val reader = socket.getInputStream().bufferedReader(Charsets.ISO_8859_1)
            val requestLine = try {
                reader.readLine()
            } catch (_: SocketTimeoutException) {
                null
            } ?: return null
            // The headers say nothing the callback needs; read past them so the browser sees a whole exchange.
            while (reader.readLine()?.isNotEmpty() == true) Unit
            val target = requestLine.split(' ').getOrNull(1).orEmpty()
            val out = socket.getOutputStream()
            if (!requestLine.startsWith("GET ") || target.substringBefore('?') != PATH) {
                out.write("HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".toByteArray())
                out.flush()
                return null
            }
            val next = if (returnUri != null) "<a href=\"$returnUri\">Go back to Luna</a>" else "You can close this tab."
            val body = "$PAGE<p>$next</p>"
            val bytes = body.toByteArray()
            val status = if (returnUri != null) "302 Found\r\nLocation: $returnUri" else "200 OK"
            out.write(
                ("HTTP/1.1 $status\r\nContent-Type: text/html; charset=utf-8\r\n" +
                    "Content-Length: ${bytes.size}\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n").toByteArray(),
            )
            out.write(bytes)
            out.flush()
            val parameters = parseQueryString(target.substringAfter('?', ""))
            return parameters.names().associateWith { parameters[it].orEmpty() }
        }

        override fun close() = server.close()
    }

    private companion object {
        const val LOOPBACK = "127.0.0.1"

        /** The page the browser is left on: Luna's own mark over the one line that matters, dark or light as the system is. */
        const val PAGE = "<!doctype html><html lang=en><meta charset=utf-8><meta name=viewport content=\"width=device-width\"><title>Luna</title><style>" +
            ":root{color-scheme:light dark;--g:#f7f6f2;--i:#1b1c20}@media(prefers-color-scheme:dark){:root{--g:#000;--i:#f5ead3}}" +
            "body{margin:0;min-height:100vh;box-sizing:border-box;padding:32px;display:grid;place-content:center;justify-items:center;text-align:center;gap:26px;background:var(--g);color:var(--i);" +
            "font:500 32px/1.2 Newsreader,'Iowan Old Style',Georgia,serif;letter-spacing:-.015em}" +
            "p{margin:0}a{color:inherit;text-decoration-thickness:1px;text-underline-offset:.18em}svg{width:72px;fill:currentColor}</style>" +
            "<svg viewBox=\"2 2 44 44\" aria-hidden=true><path opacity=.55 d=\"M43.5,24A19.5,19.5 0 1 1 4.5,24A19.5,19.5 0 1 1 43.5,24ZM41.2,24A17.2,17.2 0 1 0 6.8,24A17.2,17.2 0 1 0 41.2,24Z\"/>" +
            "<path d=\"M14.845,41.217A19.5,19.5 0 0 1 33.155,6.783A5.46,19.5 28 0 0 14.845,41.217Z\"/></svg>"

        const val PATH = "/callback"
        const val BACKLOG = 4
        const val ACCEPT_TIMEOUT_MS = 500
        /** Short: a browser's idle preconnect would otherwise hold the callback up behind it. */
        const val READ_TIMEOUT_MS = 2_000
    }
}
