package com.example.data.mcp

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Modular Model Context Protocol (MCP) client supporting HTTP JSON-RPC 2.0
 * and Server-Sent Events (SSE) MCP server transports.
 */
class McpClient {
    companion object {
        private const val TAG = "McpClient"
        private const val PROTOCOL_VERSION = "2024-11-05"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }

    private val requestIdSeq = AtomicInteger(1)

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(10, TimeUnit.SECONDS)
            .build()
    }

    suspend fun testAndDiscoverTools(server: McpServerConfig): McpHandshakeResult =
        withContext(Dispatchers.IO) {
            val url = server.endpointUrl.trim()
            if (url.isBlank()) {
                return@withContext McpHandshakeResult(
                    reachable = false,
                    tools = emptyList(),
                    detailMessage = "کوئی بیرونی MCP URL درج نہیں — مقامی انڈیکس فعال ہے"
                )
            }

            runCatching {
                val initParams = JSONObject().apply {
                    put("protocolVersion", PROTOCOL_VERSION)
                    put("capabilities", JSONObject())
                    put(
                        "clientInfo",
                        JSONObject().apply {
                            put("name", "AlBaheth-Android-MCP")
                            put("version", "1.0.0")
                        }
                    )
                }
                sendJsonRpc(server, "initialize", initParams)

                val listResp = sendJsonRpc(server, "tools/list", JSONObject())
                val toolsJson = listResp.optJSONObject("result")?.optJSONArray("tools")
                    ?: JSONArray()
                val toolNames = mutableListOf<String>()
                for (i in 0 until toolsJson.length()) {
                    val name = toolsJson.optJSONObject(i)?.optString("name").orEmpty()
                    if (name.isNotBlank()) toolNames.add(name)
                }

                McpHandshakeResult(
                    reachable = true,
                    tools = toolNames,
                    detailMessage = if (toolNames.isNotEmpty()) {
                        "متصل (${toolNames.size} ٹولز دستیاب)"
                    } else {
                        "MCP سرور متصل ہے"
                    }
                )
            }.getOrElse { err ->
                Log.w(TAG, "MCP handshake failed for ${server.nameUrdu}: ${err.message}")
                McpHandshakeResult(
                    reachable = false,
                    tools = emptyList(),
                    detailMessage = "منقطع: ${err.localizedMessage ?: "رابطہ ناکام"}"
                )
            }
        }

    suspend fun callTool(
        server: McpServerConfig,
        toolName: String,
        arguments: JSONObject
    ): Result<String> = withContext(Dispatchers.IO) {
        val url = server.endpointUrl.trim()
        if (url.isBlank()) {
            return@withContext Result.failure(IllegalStateException("MCP endpoint URL is empty"))
        }

        runCatching {
            val params = JSONObject().apply {
                put("name", toolName)
                put("arguments", arguments)
            }
            val rpcResponse = sendJsonRpc(server, "tools/call", params)
            if (rpcResponse.has("error")) {
                val errObj = rpcResponse.getJSONObject("error")
                throw IllegalStateException(
                    "MCP Error ${errObj.optInt("code")}: ${errObj.optString("message")}"
                )
            }
            val resultObj = rpcResponse.optJSONObject("result") ?: JSONObject()
            val contentArray = resultObj.optJSONArray("content")
            if (contentArray != null && contentArray.length() > 0) {
                val combined = buildString {
                    for (i in 0 until contentArray.length()) {
                        val item = contentArray.optJSONObject(i) ?: continue
                        val text = item.optString("text")
                        if (text.isNotBlank()) {
                            if (isNotEmpty()) append("\n")
                            append(text)
                        }
                    }
                }
                if (combined.isNotBlank()) return@runCatching combined
            }
            resultObj.toString()
        }
    }

    private fun sendJsonRpc(
        server: McpServerConfig,
        method: String,
        params: JSONObject
    ): JSONObject {
        val rpcBody = JSONObject().apply {
            put("jsonrpc", "2.0")
            put("id", requestIdSeq.getAndIncrement())
            put("method", method)
            put("params", params)
        }

        val builder = Request.Builder()
            .url(server.endpointUrl.trim())
            .header("Content-Type", "application/json")
            .header("Accept", "application/json, text/event-stream")
            .post(rpcBody.toString().toRequestBody(JSON_MEDIA_TYPE))

        val key = server.apiKey.trim()
        if (key.isNotEmpty()) {
            val headerName = server.authHeaderName.trim().ifEmpty { "Authorization" }
            val headerVal = if (headerName.equals("Authorization", ignoreCase = true) &&
                !key.startsWith("Bearer ", ignoreCase = true)
            ) {
                "Bearer $key"
            } else {
                key
            }
            builder.header(headerName, headerVal)
        }

        client.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code}: ${response.message}")
            }
            val contentType = response.header("Content-Type").orEmpty().lowercase()
            val body = response.body ?: throw IllegalStateException("Empty MCP response")

            if (contentType.contains("text/event-stream")) {
                return parseSseJsonRpc(body.byteStream())
            }
            val raw = body.string()
            if (raw.startsWith("data:") || raw.startsWith("event:")) {
                return parseSseText(raw)
            }
            return JSONObject(raw)
        }
    }

    private fun parseSseJsonRpc(stream: java.io.InputStream): JSONObject {
        val reader = BufferedReader(InputStreamReader(stream))
        val dataBuffer = StringBuilder()
        var lastJson: JSONObject? = null
        reader.useLines { lines ->
            for (line in lines) {
                if (line.startsWith("data:")) {
                    val chunk = line.removePrefix("data:").trim()
                    if (chunk == "[DONE]") break
                    dataBuffer.append(chunk)
                } else if (line.isBlank() && dataBuffer.isNotEmpty()) {
                    val parsed = runCatching { JSONObject(dataBuffer.toString()) }.getOrNull()
                    if (parsed != null) {
                        lastJson = parsed
                        if (parsed.has("result") || parsed.has("error")) break
                    }
                    dataBuffer.clear()
                }
            }
        }
        if (lastJson == null && dataBuffer.isNotEmpty()) {
            lastJson = runCatching { JSONObject(dataBuffer.toString()) }.getOrNull()
        }
        return lastJson ?: throw IllegalStateException("SSE stream contained no JSON-RPC payload")
    }

    private fun parseSseText(raw: String): JSONObject {
        val dataLines = raw.lines()
            .filter { it.startsWith("data:") }
            .joinToString("\n") { it.removePrefix("data:").trim() }
        return JSONObject(dataLines)
    }
}
