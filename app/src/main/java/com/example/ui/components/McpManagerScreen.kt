package com.example.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.data.mcp.McpConnectionState
import com.example.data.mcp.McpServerConfig
import com.example.data.model.BookCategory
import com.example.data.model.LibrarySource
import com.example.ui.theme.RefusalBg
import com.example.ui.theme.RefusalText
import com.example.ui.theme.VerifiedBadgeBg
import com.example.ui.theme.VerifiedBadgeText
import java.util.UUID

@Composable
fun McpConnectionsManagerView(
    servers: List<McpServerConfig>,
    testingServerId: String?,
    alJamiIndexedCount: Int,
    uploadStatusMessage: String?,
    onToggleServer: (McpServerConfig, Boolean) -> Unit,
    onTestServer: (McpServerConfig) -> Unit,
    onSaveServer: (McpServerConfig) -> Unit,
    onDeleteServer: (String) -> Unit,
    onImportFileUri: (android.net.Uri) -> Unit,
    onImportRawText: (String, String, String, BookCategory) -> Unit
) {
    var editingServer by remember { mutableStateOf<McpServerConfig?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showPasteIndexDialog by remember { mutableStateOf(false) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            onImportFileUri(uri)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "MCP لائبریری کنکشنز",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Model Context Protocol (HTTP/SSE) سرورز اور ٹولز کا انتظام",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = { showAddDialog = true },
                modifier = Modifier.testTag("add_mcp_server_button"),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(imageVector = Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("نیا سرور")
            }
        }

        // Standardized MCP Tools Overview Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
            )
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Hub,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "فعال MCP تحقیقی ٹولز (Gemini Tool Use)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
                Text(
                    text = "• search_aljami  • get_aljami_reference  • search_connected_libraries",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        // MCP Servers List
        servers.forEach { server ->
            val isTesting = testingServerId == server.id
            McpServerCard(
                server = server,
                isTesting = isTesting,
                onToggle = { enabled -> onToggleServer(server, enabled) },
                onTest = { onTestServer(server) },
                onEdit = { editingServer = server },
                onDelete = { onDeleteServer(server.id) }
            )
        }

        // Al-Jami' Local Upload & Indexing Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f))
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Storage,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "الجامع (Al-Jami') JSON / ٹیکسٹ انڈیکسر",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "$alJamiIndexedCount نصوص انڈیکس",
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Text(
                    text = "اگر کوئی بیرونی الجامع MCP سرور فعال نہ ہو تو آپ یہاں JSON یا اردو/عربی ٹیکسٹ فائل اپ لوڈ کر کے براہِ راست `search_aljami` ٹول میں شامل کر سکتے ہیں۔",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (!uploadStatusMessage.isNullOrBlank()) {
                    Surface(
                        color = VerifiedBadgeBg,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = uploadStatusMessage,
                            style = MaterialTheme.typography.labelMedium,
                            color = VerifiedBadgeText,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            filePickerLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("upload_aljami_file_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.UploadFile,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("فائل اپ لوڈ", maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = { showPasteIndexDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("paste_aljami_text_button")
                    ) {
                        Text("متن شامل کریں", maxLines = 1)
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        McpServerEditDialog(
            initialServer = null,
            onDismiss = { showAddDialog = false },
            onSave = { newServer ->
                onSaveServer(newServer)
                showAddDialog = false
            }
        )
    }

    editingServer?.let { srv ->
        McpServerEditDialog(
            initialServer = srv,
            onDismiss = { editingServer = null },
            onSave = { updated ->
                onSaveServer(updated)
                editingServer = null
            }
        )
    }

    if (showPasteIndexDialog) {
        AlJamiQuickIndexDialog(
            onDismiss = { showPasteIndexDialog = false },
            onSubmit = { rawText, bookTitle, author, category ->
                onImportRawText(rawText, bookTitle, author, category)
                showPasteIndexDialog = false
            }
        )
    }
}

@Composable
private fun McpServerCard(
    server: McpServerConfig,
    isTesting: Boolean,
    onToggle: (Boolean) -> Unit,
    onTest: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val (badgeBg, badgeFg, badgeIcon) = when (server.connectionState) {
        McpConnectionState.CONNECTED -> Triple(VerifiedBadgeBg, VerifiedBadgeText, Icons.Filled.CheckCircle)
        McpConnectionState.LOCAL_INDEX -> Triple(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
            Icons.Filled.Storage
        )
        McpConnectionState.DISCONNECTED -> Triple(RefusalBg, RefusalText, Icons.Filled.CloudOff)
        McpConnectionState.DISABLED -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Filled.CloudOff
        )
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("mcp_server_card_${server.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = if (server.isPrimaryDefault) 1.5.dp else 1.dp,
            color = if (server.isPrimaryDefault) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)
            }
        )
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = server.nameUrdu,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (server.isPrimaryDefault) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Filled.Star,
                                contentDescription = "بنیادی ڈیفالٹ",
                                tint = Color(0xFFD4AF37),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Text(
                        text = server.endpointUrl.ifBlank { "مقامی کتب خانہ انڈیکس (کوئی بیرونی URL نہیں)" },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = server.isEnabled,
                    onCheckedChange = onToggle
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = badgeBg,
                    shape = RoundedCornerShape(50.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = badgeIcon,
                            contentDescription = null,
                            tint = badgeFg,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "${server.connectionState.urduLabel} • ${server.lastStatusDetail}",
                            style = MaterialTheme.typography.labelMedium,
                            color = badgeFg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onTest,
                    enabled = !isTesting && server.isEnabled,
                    modifier = Modifier.height(40.dp)
                ) {
                    if (isTesting) {
                        CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("ٹیسٹ کریں")
                }

                OutlinedButton(
                    onClick = onEdit,
                    modifier = Modifier.height(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("ترمیم")
                }

                if (server.isCustom) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "حذف کریں",
                            tint = RefusalText
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun McpServerEditDialog(
    initialServer: McpServerConfig?,
    onDismiss: () -> Unit,
    onSave: (McpServerConfig) -> Unit
) {
    var name by remember { mutableStateOf(initialServer?.nameUrdu ?: "") }
    var endpointUrl by remember { mutableStateOf(initialServer?.endpointUrl ?: "") }
    var apiKey by remember { mutableStateOf(initialServer?.apiKey ?: "") }
    var headerName by remember { mutableStateOf(initialServer?.authHeaderName ?: "Authorization") }
    var source by remember { mutableStateOf(initialServer?.source ?: LibrarySource.ARCHIVES) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (initialServer == null) "نیا MCP سرور شامل کریں" else "MCP سرور میں ترمیم کریں",
                    style = MaterialTheme.typography.titleLarge
                )

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("سرور کا نام (اردو یا عربی)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                OutlinedTextField(
                    value = endpointUrl,
                    onValueChange = { endpointUrl = it },
                    label = { Text("MCP HTTP/SSE URL (خالی = مقامی انڈیکس)") },
                    placeholder = { Text("https://mcp.al-jami.example/sse") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                OutlinedTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = { Text("اختیاری API Key / Token") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                OutlinedTextField(
                    value = headerName,
                    onValueChange = { headerName = it },
                    label = { Text("Header نام (مثلاً Authorization یا X-API-Key)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                if (initialServer == null) {
                    Text(
                        text = "لائبریری قسم",
                        style = MaterialTheme.typography.labelLarge
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(
                            LibrarySource.AL_JAMI,
                            LibrarySource.SHAMELA,
                            LibrarySource.TURATH,
                            LibrarySource.AQIDAH_KALAM,
                            LibrarySource.ARCHIVES
                        ).forEach { src ->
                            FilterChip(
                                selected = source == src,
                                onClick = { source = src },
                                label = { Text(src.urduName) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("منسوخ")
                    }
                    Button(
                        onClick = {
                            val cleanName = name.trim().ifBlank { source.urduName }
                            val saved = if (initialServer != null) {
                                initialServer.copy(
                                    nameUrdu = cleanName,
                                    endpointUrl = endpointUrl.trim(),
                                    apiKey = apiKey.trim(),
                                    authHeaderName = headerName.trim().ifBlank { "Authorization" }
                                )
                            } else {
                                McpServerConfig(
                                    id = "mcp_custom_${UUID.randomUUID()}",
                                    nameUrdu = cleanName,
                                    source = source,
                                    endpointUrl = endpointUrl.trim(),
                                    apiKey = apiKey.trim(),
                                    authHeaderName = headerName.trim().ifBlank { "Authorization" },
                                    isEnabled = true,
                                    isPrimaryDefault = false,
                                    isCustom = true,
                                    connectionState = if (endpointUrl.isBlank()) {
                                        McpConnectionState.LOCAL_INDEX
                                    } else {
                                        McpConnectionState.DISCONNECTED
                                    },
                                    lastStatusDetail = if (endpointUrl.isBlank()) "مقامی انڈیکس" else "ٹیسٹ کا منتظر"
                                )
                            }
                            onSave(saved)
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("محفوظ کریں")
                    }
                }
            }
        }
    }
}

@Composable
private fun AlJamiQuickIndexDialog(
    onDismiss: () -> Unit,
    onSubmit: (String, String, String, BookCategory) -> Unit
) {
    var bookTitle by remember { mutableStateOf("") }
    var author by remember { mutableStateOf("") }
    var rawContent by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(BookCategory.FIQH) }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "الجامع میں متن یا JSON انڈیکس کریں",
                    style = MaterialTheme.typography.titleLarge
                )

                OutlinedTextField(
                    value = bookTitle,
                    onValueChange = { bookTitle = it },
                    label = { Text("کتاب کا نام") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                OutlinedTextField(
                    value = author,
                    onValueChange = { author = it },
                    label = { Text("مصنف کا نام") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BookCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.urduName) }
                        )
                    }
                }

                OutlinedTextField(
                    value = rawContent,
                    onValueChange = { rawContent = it },
                    label = { Text("عربی/اردو متن یا JSON پیسٹ کریں") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    maxLines = 6
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("منسوخ")
                    }
                    Button(
                        onClick = {
                            onSubmit(
                                rawContent,
                                bookTitle.trim().ifBlank { "الجامع الکبیر (اپ لوڈ)" },
                                author.trim().ifBlank { "مستند مصنف" },
                                selectedCategory
                            )
                        },
                        enabled = rawContent.isNotBlank(),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("انڈیکس کریں")
                    }
                }
            }
        }
    }
}
