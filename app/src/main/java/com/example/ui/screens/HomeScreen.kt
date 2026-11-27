package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.FilterNone
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.CleanupCategoryType
import com.example.data.model.formatBytes
import com.example.ui.components.CategoryGridCard
import com.example.ui.components.ScanProgressBanner
import com.example.ui.components.StorageRingChart
import com.example.ui.i18n.lString
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.AccentCoral
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.AccentIndigo
import com.example.ui.theme.AccentOrange
import com.example.ui.theme.AccentTeal
import com.example.ui.theme.AccentViolet
import com.example.ui.theme.DeepRoyalBlue
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SkyCyan
import com.example.ui.viewmodel.CleanerUiState

@Composable
fun HomeScreen(
    uiState: CleanerUiState,
    authorizedFoldersCount: Int,
    onScanPhone: () -> Unit,
    onCancelScan: () -> Unit,
    onQuickClean: () -> Unit,
    onRequestFolderAccess: () -> Unit,
    onOpenCategory: (CleanupCategoryType) -> Unit,
    onOpenSms: () -> Unit,
    onOpenRecycleBin: () -> Unit,
    onOpenPrivacy: () -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Top Brand Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = lString(R.string.app_name),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = lString(R.string.home_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onOpenPrivacy,
                    modifier = Modifier.testTag("home_privacy_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = lString(R.string.setting_privacy_dashboard),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        // Hero Blue Storage Dashboard Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(
                        Brush.linearGradient(
                            colors = listOf(DeepRoyalBlue, RoyalBlue, SkyCyan)
                        )
                    )
                    .padding(20.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    StorageRingChart(
                        storageInfo = uiState.storageInfo,
                        isScanning = uiState.scanProgress.isScanning,
                        usedLabel = lString(R.string.storage_used),
                        freeLabel = lString(R.string.storage_free)
                    )

                    // Real storage stats row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        StorageStatPill(
                            label = lString(R.string.storage_total),
                            value = formatBytes(uiState.storageInfo.totalBytes)
                        )
                        StorageStatPill(
                            label = lString(R.string.storage_used),
                            value = formatBytes(uiState.storageInfo.usedBytes)
                        )
                        StorageStatPill(
                            label = lString(R.string.recoverable_space),
                            value = formatBytes(uiState.totalRecoverableBytes),
                            highlight = true
                        )
                    }

                    // Primary Action Buttons: Large Scan Phone + Quick Clean
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = if (uiState.scanProgress.isScanning) onCancelScan else onScanPhone,
                            modifier = Modifier
                                .weight(1.25f)
                                .height(52.dp)
                                .testTag("scan_phone_button"),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color.White,
                                contentColor = DeepRoyalBlue
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Radar,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (uiState.scanProgress.isScanning) {
                                    lString(R.string.btn_cancel_scan)
                                } else {
                                    lString(R.string.btn_scan_phone)
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        FilledTonalButton(
                            onClick = onQuickClean,
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .testTag("quick_clean_button"),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = Color.White.copy(alpha = 0.2f),
                                contentColor = Color.White
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = lString(R.string.btn_quick_clean),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }

        // Active Scan Progress
        if (uiState.scanProgress.isScanning) {
            item {
                ScanProgressBanner(
                    progress = uiState.scanProgress,
                    onCancel = onCancelScan
                )
            }
        }

        // SAF Scoped Folder Access Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                shape = MaterialTheme.shapes.medium
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CreateNewFolder,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (authorizedFoldersCount == 0) {
                                lString(R.string.add_folder_access)
                            } else {
                                "$authorizedFoldersCount folder(s) authorized (SAF)"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = lString(R.string.add_folder_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = onRequestFolderAccess,
                        modifier = Modifier.testTag("grant_folder_button")
                    ) {
                        Text("Add")
                    }
                }
            }
        }

        // Section Heading
        item {
            Text(
                text = lString(R.string.categories_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        // 10 Cleanup Categories in crisp 2-column rows
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CategoryGridCard(
                        title = lString(R.string.cat_junk),
                        subtitle = "${uiState.junkFiles.size} accessible item(s)",
                        metricText = formatBytes(uiState.junkFiles.sumOf { it.sizeBytes }),
                        icon = Icons.Rounded.CleaningServices,
                        accentColor = AccentCoral,
                        testTag = "cat_junk_card",
                        onClick = { onOpenCategory(CleanupCategoryType.JUNK_FILES) },
                        modifier = Modifier.weight(1f)
                    )
                    CategoryGridCard(
                        title = lString(R.string.cat_duplicates),
                        subtitle = "${uiState.duplicateGroups.size} SHA-256 group(s)",
                        metricText = formatBytes(uiState.duplicateGroups.sumOf { it.recoverableBytes }),
                        icon = Icons.Rounded.FilterNone,
                        accentColor = RoyalBlue,
                        testTag = "cat_duplicates_card",
                        onClick = { onOpenCategory(CleanupCategoryType.DUPLICATE_PHOTOS) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CategoryGridCard(
                        title = lString(R.string.cat_similar),
                        subtitle = "${uiState.similarPhotoGroups.size} visual group(s)",
                        metricText = formatBytes(uiState.similarPhotoGroups.sumOf { it.potentialSavingsBytes }),
                        icon = Icons.Rounded.AutoAwesome,
                        accentColor = AccentViolet,
                        testTag = "cat_similar_card",
                        onClick = { onOpenCategory(CleanupCategoryType.SIMILAR_PHOTOS) },
                        modifier = Modifier.weight(1f)
                    )
                    CategoryGridCard(
                        title = lString(R.string.cat_large_videos),
                        subtitle = "${uiState.largeVideos.size} video(s) >20 MB",
                        metricText = formatBytes(uiState.largeVideos.sumOf { it.sizeBytes }),
                        icon = Icons.Rounded.VideoLibrary,
                        accentColor = AccentOrange,
                        testTag = "cat_large_videos_card",
                        onClick = { onOpenCategory(CleanupCategoryType.LARGE_VIDEOS) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CategoryGridCard(
                        title = lString(R.string.cat_screenshots),
                        subtitle = "${uiState.screenshots.size} capture(s)",
                        metricText = formatBytes(uiState.screenshots.sumOf { it.sizeBytes }),
                        icon = Icons.Rounded.Screenshot,
                        accentColor = AccentCyan,
                        testTag = "cat_screenshots_card",
                        onClick = { onOpenCategory(CleanupCategoryType.SCREENSHOTS) },
                        modifier = Modifier.weight(1f)
                    )
                    CategoryGridCard(
                        title = lString(R.string.cat_downloads),
                        subtitle = "${uiState.downloads.size} file(s)",
                        metricText = formatBytes(uiState.downloads.sumOf { it.sizeBytes }),
                        icon = Icons.Rounded.Download,
                        accentColor = AccentEmerald,
                        testTag = "cat_downloads_card",
                        onClick = { onOpenCategory(CleanupCategoryType.DOWNLOADS) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CategoryGridCard(
                        title = lString(R.string.cat_documents),
                        subtitle = "${uiState.documents.size} file(s)",
                        metricText = formatBytes(uiState.documents.sumOf { it.sizeBytes }),
                        icon = Icons.Rounded.Description,
                        accentColor = AccentAmber,
                        testTag = "cat_documents_card",
                        onClick = { onOpenCategory(CleanupCategoryType.DOCUMENTS) },
                        modifier = Modifier.weight(1f)
                    )
                    CategoryGridCard(
                        title = lString(R.string.cat_audio),
                        subtitle = "${uiState.audioFiles.size} track(s)",
                        metricText = formatBytes(uiState.audioFiles.sumOf { it.sizeBytes }),
                        icon = Icons.Rounded.MusicNote,
                        accentColor = AccentTeal,
                        testTag = "cat_audio_card",
                        onClick = { onOpenCategory(CleanupCategoryType.AUDIO) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CategoryGridCard(
                        title = lString(R.string.cat_contacts),
                        subtitle = "Merge & Backup",
                        metricText = "Safe",
                        icon = Icons.Rounded.Contacts,
                        accentColor = AccentIndigo,
                        testTag = "cat_contacts_card",
                        onClick = { onOpenCategory(CleanupCategoryType.CONTACTS) },
                        modifier = Modifier.weight(1f)
                    )
                    CategoryGridCard(
                        title = lString(R.string.cat_email),
                        subtitle = "Gmail OAuth Cleaner",
                        metricText = "OAuth",
                        icon = Icons.Rounded.Email,
                        accentColor = AccentCoral,
                        testTag = "cat_email_card",
                        onClick = { onOpenCategory(CleanupCategoryType.EMAIL) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CategoryGridCard(
                        title = lString(R.string.cat_sms),
                        subtitle = "OTP & Policy Guide",
                        metricText = "Local",
                        icon = Icons.Rounded.Sms,
                        accentColor = SkyCyan,
                        testTag = "cat_sms_card",
                        onClick = onOpenSms,
                        modifier = Modifier.weight(1f)
                    )
                    CategoryGridCard(
                        title = lString(R.string.cat_recycle_bin),
                        subtitle = "Restore deleted files",
                        metricText = "Trash",
                        icon = Icons.Rounded.DeleteSweep,
                        accentColor = AccentEmerald,
                        testTag = "cat_recycle_bin_card",
                        onClick = onOpenRecycleBin,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun StorageStatPill(
    label: String,
    value: String,
    highlight: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (highlight) Color.White.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.14f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.82f)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (highlight) Color(0xFF86EFAC) else Color.White
            )
        }
    }
}
