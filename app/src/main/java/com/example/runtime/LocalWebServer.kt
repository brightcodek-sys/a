package com.example.runtime

import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class ServerRequestLog(
  val id: Long,
  val method: String,
  val path: String,
  val statusCode: Int,
  val bytesSent: Int,
  val timestamp: Long = System.currentTimeMillis(),
)

data class LocalHostState(
  val isRunning: Boolean = false,
  val port: Int = 8080,
  val url: String = "http://127.0.0.1:8080/",
  val requestLogs: List<ServerRequestLog> = emptyList(),
  val errorMessage: String? = null,
)

class LocalWebServer(private val workspaceRoot: File) {

  private val _state = MutableStateFlow(LocalHostState())
  val state: StateFlow<LocalHostState> = _state.asStateFlow()

  private var serverSocket: ServerSocket? = null
  private val executor = Executors.newCachedThreadPool()
  private var acceptThread: Thread? = null
  private var logSeq = 1L

  fun start(preferredPort: Int = _state.value.port) {
    stop()
    if (!workspaceRoot.exists()) workspaceRoot.mkdirs()

    val candidatePorts = listOf(preferredPort, 8080, 3000, 5173, 8000, 0).distinct()
    var bound: ServerSocket? = null
    for (p in candidatePorts) {
      bound = runCatching {
        ServerSocket(p, 32, InetAddress.getByName("127.0.0.1"))
      }.getOrNull()
      if (bound != null) break
    }

    if (bound == null) {
      _state.update { it.copy(isRunning = false, errorMessage = "Unable to bind loopback HTTP port.") }
      return
    }

    val actualPort = bound.localPort
    serverSocket = bound
    _state.update {
      it.copy(
        isRunning = true,
        port = actualPort,
        url = "http://127.0.0.1:$actualPort/",
        errorMessage = null,
      )
    }

    acceptThread = Thread {
      while (!bound.isClosed) {
        try {
          val client = bound.accept()
          executor.execute { handleClient(client) }
        } catch (_: Exception) {
          break
        }
      }
    }.apply {
      isDaemon = true
      name = "LintCraft-LocalHttpServer"
      start()
    }
  }

  fun stop() {
    runCatching { serverSocket?.close() }
    serverSocket = null
    acceptThread = null
    _state.update { it.copy(isRunning = false) }
  }

  fun clearLogs() {
    _state.update { it.copy(requestLogs = emptyList()) }
  }

  private fun handleClient(socket: Socket) {
    socket.use { client ->
      val reader = BufferedReader(InputStreamReader(client.getInputStream()))
      val requestLine = reader.readLine() ?: return
      // Drain headers
      while (true) {
        val header = reader.readLine() ?: break
        if (header.isEmpty()) break
      }

      val parts = requestLine.split(" ")
      val method = parts.getOrNull(0) ?: "GET"
      val rawTarget = parts.getOrNull(1) ?: "/"
      val cleanPath = URLDecoder.decode(rawTarget.substringBefore('?'), "UTF-8")
      val relPath = cleanPath.trimStart('/')

      val rootCanonical = workspaceRoot.canonicalPath
      val requestedFile = if (relPath.isEmpty()) {
        File(workspaceRoot, "index.html")
      } else {
        File(workspaceRoot, relPath)
      }

      val (status, contentType, bodyBytes) = if (!requestedFile.canonicalPath.startsWith(rootCanonical)) {
        Triple(403, "text/plain; charset=utf-8", "403 Forbidden".toByteArray())
      } else if (requestedFile.exists() && requestedFile.isFile) {
        val bytes = requestedFile.readBytes()
        Triple(200, mimeTypeFor(requestedFile.name), bytes)
      } else if (relPath.isEmpty() || (requestedFile.exists() && requestedFile.isDirectory)) {
        val listingHtml = buildDirectoryListingHtml(if (requestedFile.isDirectory) requestedFile else workspaceRoot, cleanPath)
        Triple(200, "text/html; charset=utf-8", listingHtml.toByteArray())
      } else {
        val notFound = "<h1>404 Not Found</h1><p>No file at <code>$cleanPath</code> in workspace.</p>"
        Triple(404, "text/html; charset=utf-8", notFound.toByteArray())
      }

      val statusText = when (status) {
        200 -> "OK"
        403 -> "Forbidden"
        else -> "Not Found"
      }

      val responseHeaders = buildString {
        append("HTTP/1.1 $status $statusText\r\n")
        append("Content-Type: $contentType\r\n")
        append("Content-Length: ${bodyBytes.size}\r\n")
        append("Cache-Control: no-store\r\n")
        append("Access-Control-Allow-Origin: *\r\n")
        append("Connection: close\r\n\r\n")
      }

      val out = client.getOutputStream()
      out.write(responseHeaders.toByteArray(Charsets.UTF_8))
      if (method != "HEAD") {
        out.write(bodyBytes)
      }
      out.flush()

      val log = ServerRequestLog(
        id = logSeq++,
        method = method,
        path = cleanPath,
        statusCode = status,
        bytesSent = bodyBytes.size,
      )
      _state.update { cur ->
        cur.copy(requestLogs = (cur.requestLogs + log).takeLast(50))
      }
    }
  }

  private fun buildDirectoryListingHtml(dir: File, requestPath: String): String {
    val entries = dir.listFiles()?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() })) ?: emptyList()
    val items = entries.joinToString("\n") { f ->
      val rel = f.relativeTo(workspaceRoot).invariantSeparatorsPath
      val suffix = if (f.isDirectory) "/" else ""
      """<li><a href="/$rel$suffix">${f.name}$suffix</a></li>"""
    }
    return """<!DOCTYPE html><html><head><meta charset="UTF-8"><title>Index of $requestPath</title>
      <style>body{font-family:system-ui,sans-serif;background:#0d1117;color:#e6edf3;padding:20px;}
      a{color:#58a6ff;text-decoration:none;}li{margin:6px 0;}</style></head>
      <body><h2>LintCraft Localhost • $requestPath</h2><ul>$items</ul></body></html>"""
  }

  private fun mimeTypeFor(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
    "html", "htm" -> "text/html; charset=utf-8"
    "css" -> "text/css; charset=utf-8"
    "js", "mjs" -> "application/javascript; charset=utf-8"
    "json" -> "application/json; charset=utf-8"
    "svg" -> "image/svg+xml"
    "png" -> "image/png"
    "jpg", "jpeg" -> "image/jpeg"
    else -> "text/plain; charset=utf-8"
  }
}
