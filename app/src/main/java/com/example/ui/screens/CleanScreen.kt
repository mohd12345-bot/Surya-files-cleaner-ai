package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.BeforeAfterReport
import com.example.data.model.formatBytes
import com.example.ui.components.CleanupReviewDialog
import com.example.ui.components.ScanProgressBanner
import com.example.ui.i18n.lString
import com.example.ui.theme.AccentCoral
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.AccentIndigo
import com.example.ui.theme.SkyCyan
import com.example.ui.viewmodel.CleanerUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CleanScreen(
    uiState: CleanerUiState,
    recentReports: List<BeforeAfterReport>,
    onScanNow: () -> Unit,
    onCancelScan: () -> Unit,
    onToggleJunk: (String) -> Unit,
    onSelectAllJunk: (Boolean) -> Unit,
    onConfirmCleanJunk: (moveToTrash: Boolean) -> Unit,
    onOpenContacts: () -> Unit,
    onOpenGmail: () -> Unit,
    onOpenSms: () -> Unit,
    onOpenRecycleBin: () -> Unit
) {
    var showReviewDialog by remember { mutableStateOf(false) }
    var usePermanentDelete by remember { mutableStateOf(false) }

    val selectedItems = remember(uiState.junkFiles, uiState.selectedJunkUris) {
        uiState.junkFiles.filter { it.uriString in uiState.selectedJunkUris }
    }
    val selectedBytes = selectedItems.sumOf { it.sizeBytes }

    if (showReviewDialog && selectedItems.isNotEmpty()) {
        CleanupReviewDialog(
            fileCount = selectedItems.size,
            totalBytes = selectedBytes,
            permanentDelete = usePermanentDelete,
            extraNote = "System files, protected folders, and other apps' private caches are never touched.",
            onConfirm = {
                showReviewDialog = false
                onConfirmCleanJunk(!usePermanentDelete)
            },
            onDismiss = { showReviewDialog = false }
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = lString(R.string.junk_title),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Recoverable: ${formatBytes(uiState.junkFiles.sumOf { it.sizeBytes })}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                OutlinedButton(
                    onClick = onScanNow,
                    modifier = Modifier.testTag("clean_rescan_button")
                ) {
                    Icon(Icons.Rounded.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Scan")
                }
            }
        }

        if (uiState.scanProgress.isScanning) {
            item {
                ScanProgressBanner(progress = uiState.scanProgress, onCancel = onCancelScan)
            }
        }

        // Transparent Android Scoped Storage Scope Notice
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = MaterialTheme.shapes.medium
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = lString(R.string.junk_scope_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        // Specialized Cleaner Tools Shortcut Row
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Smart Cleanup Tools",
                    style = MaterialTheme.typography.titleMedium
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MiniToolChip(
                        label = lString(R.string.cat_contacts),
                        icon = Icons.Rounded.Contacts,
                        tint = AccentIndigo,
                        onClick = onOpenContacts,
                        testTag = "clean_contacts_chip",
                        modifier = Modifier.weight(1f)
                    )
                    MiniToolChip(
                        label = lString(R.string.cat_email),
                        icon = Icons.Rounded.Email,
                        tint = AccentCoral,
                        onClick = onOpenGmail,
                        testTag = "clean_gmail_chip",
                        modifier = Modifier.weight(1f)
                    )
                    MiniToolChip(
                        label = lString(R.string.cat_sms),
                        icon = Icons.Rounded.Sms,
                        tint = SkyCyan,
                        onClick = onOpenSms,
                        testTag = "clean_sms_chip",
                        modifier = Modifier.weight(1f)
                    )
                    MiniToolChip(
                        label = "Trash",
                        icon = Icons.Rounded.DeleteSweep,
                        tint = AccentEmerald,
                        onClick = onOpenRecycleBin,
                        testTag = "clean_trash_chip",
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Junk Items Selection Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Accessible Junk & Cache (${uiState.junkFiles.size})",
                    style = MaterialTheme.typography.titleMedium
                )
                if (uiState.junkFiles.isNotEmpty()) {
                    val allSelected = selectedItems.size == uiState.junkFiles.size
                    TextButton(
                        onClick = { onSelectAllJunk(!allSelected) },
                        modifier = Modifier.testTag("junk_select_all_button")
                    ) {
                        Text(if (allSelected) lString(R.string.btn_deselect_all) else lString(R.string.btn_select_all))
                    }
                }
            }
        }

        if (uiState.junkFiles.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_cleaner_hero_clean),
                            contentDescription = "Clean storage illustration",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(148.dp)
                                .clip(RoundedCornerShape(16.dp))
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = AccentEmerald)
                            Text(
                                text = "Accessible cache & temp files are clean",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        Text(
                            text = "Tap Scan or authorize Downloads/Documents folders via SAF on Home to detect leftover APKs, temporary files, and empty files.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(uiState.junkFiles, key = { it.uriString }) { item ->
                val checked = item.uriString in uiState.selectedJunkUris
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleJunk(item.uriString) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { onToggleJunk(item.uriString) }
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.InsertDriveFile,
                            contentDescription = null,
                            tint = AccentCoral,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${item.junkReason ?: "Temporary file"} • ${item.locationLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = formatBytes(item.sizeBytes),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            usePermanentDelete = false
                            showReviewDialog = true
                        },
                        enabled = selectedItems.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("junk_move_trash_button")
                    ) {
                        Text(lString(R.string.btn_move_to_trash))
                    }
                    Button(
                        onClick = {
                            usePermanentDelete = true
                            showReviewDialog = true
                        },
                        enabled = selectedItems.isNotEmpty(),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("junk_clean_selected_button")
                    ) {
                        Icon(Icons.Rounded.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("${lString(R.string.btn_review_clean)} (${formatBytes(selectedBytes)})", maxLines = 1)
                    }
                }
            }
        }

        // Before & After Cleanup Reports History
        if (recentReports.isNotEmpty()) {
            item {
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.History, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = lString(R.string.report_before_after),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
            items(recentReports.take(5), key = { it.id }) { report ->
                val dateText = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(report.timestamp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(report.summaryLabel, style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "$dateText • ${report.filesCleanedCount} file(s) • Before ${formatBytes(report.beforeUsedBytes)} → After ${formatBytes(report.afterUsedBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = AccentEmerald.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "+${formatBytes(report.freedBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = AccentEmerald,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniToolChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .testTag(testTag)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(tint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
