package com.example.data.mcp

import com.example.data.model.LibrarySource

enum class McpConnectionState(val urduLabel: String) {
    CONNECTED("متصل"),
    LOCAL_INDEX("مقامی MCP انڈیکس"),
    DISCONNECTED("منقطع"),
    DISABLED("غیر فعال")
}

data class McpServerConfig(
    val id: String,
    val nameUrdu: String,
    val source: LibrarySource,
    val endpointUrl: String,
    val apiKey: String = "",
    val authHeaderName: String = "Authorization",
    val isEnabled: Boolean = true,
    val isPrimaryDefault: Boolean = false,
    val isCustom: Boolean = false,
    val connectionState: McpConnectionState = McpConnectionState.LOCAL_INDEX,
    val lastStatusDetail: String = "تیار",
    val discoveredTools: List<String> = emptyList()
)

data class McpToolCallResult(
    val toolName: String,
    val serverName: String,
    val isRemote: Boolean,
    val success: Boolean,
    val payloadJson: String,
    val matchedCount: Int
)

data class McpHandshakeResult(
    val reachable: Boolean,
    val tools: List<String>,
    val detailMessage: String
)
