package com.marsa.httpserver

import android.content.Context
import android.net.Uri
import io.ktor.http.ContentDisposition
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.PartData
import io.ktor.http.content.forEachPart
import io.ktor.http.content.streamProvider
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.call
import io.ktor.server.cio.CIO
import io.ktor.server.engine.ApplicationEngine
import io.ktor.server.engine.embeddedServer
import io.ktor.server.request.receiveMultipart
import io.ktor.server.request.receiveText
import io.ktor.server.response.header
import io.ktor.server.response.respondOutputStream
import io.ktor.server.response.respondText
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import org.json.JSONArray
import org.json.JSONObject

class MarsaHttpServer(
    private val context: Context,
    private val rootUri: Uri,
    private val port: Int,
    private val token: String
) {
    private var engine: ApplicationEngine? = null
    private val storage = SafStorageManager(context, rootUri)

    private fun isAuthorized(call: ApplicationCall): Boolean {
        val queryToken = call.request.queryParameters["token"]
        val headerToken = call.request.headers["X-Access-Token"]
        return queryToken == token || headerToken == token
    }

    private fun serveAsset(call: ApplicationCall, assetPath: String, contentType: ContentType): String? {
        return try {
            context.assets.open("web/$assetPath").bufferedReader().use { it.readText() }
        } catch (_: Exception) {
            null
        }
    }

    fun start() {
        engine = embeddedServer(CIO, port = port, host = "0.0.0.0") {
            routing {
                get("/") {
                    val html = serveAsset(call, "index.html", ContentType.Text.Html)
                    if (html != null) {
                        call.respondText(html, ContentType.Text.Html)
                    } else {
                        call.respondText("UI not found", status = HttpStatusCode.NotFound)
                    }
                }

                get("/style.css") {
                    val css = serveAsset(call, "style.css", ContentType.Text.CSS)
                    if (css != null) call.respondText(css, ContentType.Text.CSS)
                    else call.respondText("", status = HttpStatusCode.NotFound)
                }

                get("/app.js") {
                    val js = serveAsset(call, "app.js", ContentType.Application.JavaScript)
                    if (js != null) call.respondText(js, ContentType.Application.JavaScript)
                    else call.respondText("", status = HttpStatusCode.NotFound)
                }

                get("/api/files") {
                    if (!isAuthorized(call)) {
                        call.respondText("""{"error":"Unauthorized"}""", ContentType.Application.Json, HttpStatusCode.Unauthorized)
                        return@get
                    }
                    val path = call.request.queryParameters["path"] ?: ""
                    val entries = storage.listFiles(path)
                    val arr = JSONArray()
                    entries.forEach {
                        arr.put(
                            JSONObject().apply {
                                put("name", it.name)
                                put("isDirectory", it.isDirectory)
                                put("size", it.size)
                                put("lastModified", it.lastModified)
                                put("mimeType", it.mimeType)
                                put("path", it.path)
                            }
                        )
                    }
                    call.respondText(JSONObject().put("items", arr).toString(), ContentType.Application.Json)
                }

                get("/api/file") {
                    if (!isAuthorized(call)) {
                        call.respondText("Unauthorized", status = HttpStatusCode.Unauthorized)
                        return@get
                    }
                    val path = call.request.queryParameters["path"] ?: run {
                        call.respondText("Missing path", status = HttpStatusCode.BadRequest)
                        return@get
                    }
                    val download = call.request.queryParameters["download"] == "1"
                    val opened = storage.openInputStream(path) ?: run {
                        call.respondText("File not found", status = HttpStatusCode.NotFound)
                        return@get
                    }

                    val (doc, stream) = opened
                    val fileLength = doc.length()
                    val mime = doc.type ?: "application/octet-stream"
                    val contentType = try { ContentType.parse(mime) } catch (_: Exception) { ContentType.Application.OctetStream }

                    if (download) {
                        call.response.header(
                            HttpHeaders.ContentDisposition,
                            ContentDisposition.Attachment.withParameter(ContentDisposition.Parameters.FileName, doc.name ?: "file").toString()
                        )
                    }

                    call.response.header(HttpHeaders.AcceptRanges, "bytes")
                    val rangeHeader = call.request.headers[HttpHeaders.Range]

                    if (rangeHeader != null && rangeHeader.startsWith("bytes=") && fileLength > 0) {
                        val rangeSpec = rangeHeader.removePrefix("bytes=").split("-")
                        val start = rangeSpec.getOrNull(0)?.toLongOrNull() ?: 0L
                        val end = rangeSpec.getOrNull(1)?.toLongOrNull()?.coerceAtMost(fileLength - 1) ?: (fileLength - 1)
                        val contentLength = (end - start) + 1

                        call.response.header(HttpHeaders.ContentRange, "bytes $start-$end/$fileLength")
                        call.response.header(HttpHeaders.ContentLength, contentLength.toString())

                        stream.use { input ->
                            call.respondOutputStream(contentType, HttpStatusCode.PartialContent) {
                                var skipped = 0L
                                while (skipped < start) {
                                    val s = input.skip(start - skipped)
                                    if (s <= 0) break
                                    skipped += s
                                }
                                val buffer = ByteArray(64 * 1024)
                                var remaining = contentLength
                                while (remaining > 0) {
                                    val read = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                                    if (read == -1) break
                                    write(buffer, 0, read)
                                    remaining -= read
                                }
                            }
                        }
                    } else {
                        if (fileLength > 0) {
                            call.response.header(HttpHeaders.ContentLength, fileLength.toString())
                        }
                        stream.use { input ->
                            call.respondOutputStream(contentType, HttpStatusCode.OK) {
                                input.copyTo(this, bufferSize = 64 * 1024)
                            }
                        }
                    }
                }

                post("/api/upload") {
                    if (!isAuthorized(call)) {
                        call.respondText("Unauthorized", status = HttpStatusCode.Unauthorized)
                        return@post
                    }
                    val targetPath = call.request.queryParameters["path"] ?: ""
                    val multipart = call.receiveMultipart()
                    var uploadedCount = 0
                    multipart.forEachPart { part ->
                        if (part is PartData.FileItem) {
                            val name = part.originalFileName ?: "upload_${System.currentTimeMillis()}"
                            val mime = part.contentType?.toString() ?: "application/octet-stream"
                            part.streamProvider().use { input ->
                                if (storage.saveUploadedFile(targetPath, name, mime, input)) {
                                    uploadedCount++
                                }
                            }
                        }
                        part.dispose()
                    }
                    call.respondText("""{"uploaded":$uploadedCount}""", ContentType.Application.Json)
                }

                post("/api/mkdir") {
                    if (!isAuthorized(call)) {
                        call.respondText("Unauthorized", status = HttpStatusCode.Unauthorized)
                        return@post
                    }
                    val json = JSONObject(call.receiveText())
                    val ok = storage.createFolder(json.optString("path", ""), json.optString("name", ""))
                    call.respondText("""{"ok":$ok}""", ContentType.Application.Json)
                }

                post("/api/rename") {
                    if (!isAuthorized(call)) {
                        call.respondText("Unauthorized", status = HttpStatusCode.Unauthorized)
                        return@post
                    }
                    val json = JSONObject(call.receiveText())
                    val ok = storage.rename(json.optString("path", ""), json.optString("newName", ""))
                    call.respondText("""{"ok":$ok}""", ContentType.Application.Json)
                }

                post("/api/delete") {
                    if (!isAuthorized(call)) {
                        call.respondText("Unauthorized", status = HttpStatusCode.Unauthorized)
                        return@post
                    }
                    val json = JSONObject(call.receiveText())
                    val ok = storage.delete(json.optString("path", ""))
                    call.respondText("""{"ok":$ok}""", ContentType.Application.Json)
                }
            }
        }
        engine?.start(wait = false)
    }

    fun stop() {
        engine?.stop(500, 1000)
        engine = null
    }
}