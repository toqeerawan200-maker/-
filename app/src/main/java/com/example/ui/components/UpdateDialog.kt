package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.data.update.GithubReleaseInfo
import com.example.ui.theme.VerifiedBadgeBg
import com.example.ui.theme.VerifiedBadgeText
import java.io.File

data class UpdateDialogState(
    val isVisible: Boolean = false,
    val isChecking: Boolean = false,
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val repoNotConfigured: Boolean = false,
    val upToDateRelease: GithubReleaseInfo? = null,
    val availableRelease: GithubReleaseInfo? = null,
    val downloadedApkFile: File? = null,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

@Composable
fun UpdateCheckerDialog(
    state: UpdateDialogState,
    currentRepoSlug: String,
    onSaveAndCheckRepo: (String) -> Unit,
    onDownloadAndInstall: (GithubReleaseInfo) -> Unit,
    onInstallDownloadedFile: (File) -> Unit,
    onRetryCheck: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!state.isVisible) return

    val context = LocalContext.current
    var repoInput by remember(currentRepoSlug) { mutableStateOf(currentRepoSlug) }

    AlertDialog(
        onDismissRequest = { if (!state.isDownloading) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Filled.SystemUpdate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text("ایپ اپڈیٹ (GitHub Releases)")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "موجودہ انسٹال شدہ ورژن: ${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                when {
                    state.isChecking -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                            Text("GitHub Releases سے تازہ ترین ورژن چیک کیا جا رہا ہے…")
                        }
                    }

                    state.repoNotConfigured -> {
                        Text(
                            text = "اپڈیٹ چیک کرنے کے لیے اپنا GitHub ریپوزٹری نام درج کریں (مثلاً username/al-baheth):",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        OutlinedTextField(
                            value = repoInput,
                            onValueChange = { repoInput = it },
                            label = { Text("GitHub Repo (owner/repo)") },
                            placeholder = { Text("username/al-baheth") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("update_repo_input")
                        )
                    }

                    state.availableRelease != null -> {
                        val rel = state.availableRelease
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "نیا ورژن دستیاب ہے: ${rel.tagName}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (rel.apkSizeBytes > 0) {
                                    val sizeMb = rel.apkSizeBytes / (1024f * 1024f)
                                    Text(
                                        text = "APK سائز: ${String.format("%.1f MB", sizeMb)}",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                                if (rel.notes.isNotBlank()) {
                                    Text(
                                        text = rel.notes.take(400),
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }
                        }

                        if (state.isDownloading) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                LinearProgressIndicator(
                                    progress = { state.downloadProgress },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(
                                    text = "APK ڈاؤن لوڈ ہو رہی ہے… ${(state.downloadProgress * 100).toInt()}%",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }

                    state.upToDateRelease != null || (state.errorMessage == null && !state.isChecking) -> {
                        Surface(
                            color = VerifiedBadgeBg,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CheckCircle,
                                    contentDescription = null,
                                    tint = VerifiedBadgeText
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "آپ کی ایپ بالکل تازہ ترین ورژن (${state.upToDateRelease?.tagName ?: BuildConfig.VERSION_NAME}) پر ہے۔",
                                    color = VerifiedBadgeText,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }

                state.statusMessage?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                state.errorMessage?.let { err ->
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = err,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            when {
                state.repoNotConfigured -> {
                    Button(
                        onClick = { onSaveAndCheckRepo(repoInput) },
                        enabled = repoInput.contains('/')
                    ) {
                        Text("محفوظ کریں اور چیک کریں")
                    }
                }

                state.downloadedApkFile != null -> {
                    Button(
                        onClick = { onInstallDownloadedFile(state.downloadedApkFile) },
                        modifier = Modifier.testTag("install_downloaded_apk_button")
                    ) {
                        Icon(Icons.Filled.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("APK انسٹال کریں")
                    }
                }

                state.availableRelease != null && !state.isDownloading -> {
                    val rel = state.availableRelease
                    if (!rel.apkDownloadUrl.isNullOrBlank()) {
                        Button(
                            onClick = { onDownloadAndInstall(rel) },
                            modifier = Modifier.testTag("download_update_apk_button")
                        ) {
                            Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("ڈاؤن لوڈ اور انسٹال کریں")
                        }
                    } else if (rel.htmlUrl.isNotBlank()) {
                        Button(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(rel.htmlUrl)))
                                }
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("GitHub پر کھولیں")
                        }
                    }
                }

                state.errorMessage != null -> {
                    OutlinedButton(onClick = onRetryCheck) {
                        Text("دوبارہ چیک کریں")
                    }
                }

                else -> {
                    Button(onClick = onDismiss) {
                        Text("ٹھیک ہے")
                    }
                }
            }
        },
        dismissButton = {
            if (!state.isDownloading) {
                TextButton(onClick = onDismiss) {
                    Text("بند کریں")
                }
            }
        }
    )
}
