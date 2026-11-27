package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.ScannedFileItem
import com.example.data.model.formatBytes
import com.example.ui.components.CleanupReviewDialog
import com.example.ui.components.ScanProgressBanner
import com.example.ui.i18n.lString
import com.example.ui.theme.AccentCoral
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.AccentViolet
import com.example.ui.viewmodel.CleanerUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PhotosScreen(
    uiState: CleanerUiState,
    initialTab: Int = 0,
    onPickPhotos: () -> Unit,
    onGrantFolderAccess: () -> Unit,
    onCancelScan: () -> Unit,
    onToggleDuplicate: (String) -> Unit,
    onKeepBestDuplicates: () -> Unit,
    onDeselectAllDuplicates: () -> Unit,
    onToggleSimilar: (String) -> Unit,
    onKeepBestSimilar: () -> Unit,
    onDeselectAllSimilar: () -> Unit,
    onToggleFavorite: (String) -> Unit,
    onConfirmClean: (items: List<ScannedFileItem>, moveToTrash: Boolean, label: String) -> Unit
) {
    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var comparePair by remember { mutableStateOf<Pair<ScannedFileItem, ScannedFileItem>?>(null) }
    var reviewPending by remember { mutableStateOf<Pair<List<ScannedFileItem>, Boolean>?>(null) }

    val activeSelectedItems: List<ScannedFileItem> = remember(
        selectedTab,
        uiState.duplicateGroups,
        uiState.selectedDuplicateUris,
        uiState.similarPhotoGroups,
        uiState.selectedSimilarUris
    ) {
        if (selectedTab == 0) {
            uiState.duplicateGroups.flatMap { it.items }.filter { it.uriString in uiState.selectedDuplicateUris }
        } else {
            uiState.similarPhotoGroups.flatMap { it.items }.filter { it.uriString in uiState.selectedSimilarUris }
        }
    }

    reviewPending?.let { (itemsToClean, permanent) ->
        CleanupReviewDialog(
            fileCount = itemsToClean.size,
            totalBytes = itemsToClean.sumOf { it.sizeBytes },
            permanentDelete = permanent,
            extraNote = if (selectedTab == 0) {
                "At least one original copy is kept untouched unless manually selected."
            } else {
                "You manually reviewed these similar photo candidates."
            },
            onConfirm = {
                reviewPending = null
                onConfirmClean(
                    itemsToClean,
                    !permanent,
                    if (selectedTab == 0) "Exact Duplicate Cleanup" else "Similar Photo Cleanup"
                )
            },
            onDismiss = { reviewPending = null }
        )
    }

    comparePair?.let { (left, right) ->
        PhotoCompareDialog(
            left = left,
            right = right,
            onDismiss = { comparePair = null }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header + Dual Source Buttons (Zero-permission Photo Picker & SAF Folder)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = lString(R.string.photos_title),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = onPickPhotos,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("pick_photos_button")
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(lString(R.string.btn_pick_photos), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = onGrantFolderAccess,
                    modifier = Modifier
                        .weight(0.9f)
                        .testTag("photos_scan_folder_button")
                ) {
                    Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(lString(R.string.btn_scan_folder), maxLines = 1)
                }
            }
        }

        // Exact Duplicates vs Similar Photos Tabs
        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = { Text("${lString(R.string.tab_exact_duplicates)} (${uiState.duplicateGroups.size})") },
                modifier = Modifier.testTag("tab_exact_duplicates")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = { Text("${lString(R.string.tab_similar_photos)} (${uiState.similarPhotoGroups.size})") },
                modifier = Modifier.testTag("tab_similar_photos")
            )
        }

        if (uiState.scanProgress.isScanning) {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                ScanProgressBanner(progress = uiState.scanProgress, onCancel = onCancelScan)
            }
        }

        // Toolbar: Keep Best / Select All / Deselect All
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = {
                    if (selectedTab == 0) onKeepBestDuplicates() else onKeepBestSimilar()
                },
                modifier = Modifier.testTag("keep_best_button")
            ) {
                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(lString(R.string.btn_keep_best))
            }
            TextButton(
                onClick = {
                    if (selectedTab == 0) onKeepBestDuplicates() else onKeepBestSimilar()
                },
                modifier = Modifier.testTag("photos_select_all_button")
            ) {
                Text(lString(R.string.btn_select_all))
            }
            TextButton(
                onClick = {
                    if (selectedTab == 0) onDeselectAllDuplicates() else onDeselectAllSimilar()
                },
                modifier = Modifier.testTag("photos_deselect_all_button")
            ) {
                Text(lString(R.string.btn_deselect_all))
            }
        }

        // Main Groups List
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (selectedTab == 0) lString(R.string.exact_dup_notice) else lString(R.string.similar_review_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            if (selectedTab == 0) {
                if (uiState.duplicateGroups.isEmpty()) {
                    item { EmptyPhotosCard(onPickPhotos = onPickPhotos, onScanFolder = onGrantFolderAccess) }
                } else {
                    items(uiState.duplicateGroups, key = { it.groupId }) { group ->
                        PhotoGroupCard(
                            title = "Exact Match • ${group.items.size} copies",
                            subtitle = "SHA-256: ${group.sha256.take(12)}… • Save ${formatBytes(group.recoverableBytes)}",
                            items = group.items,
                            bestUri = group.bestItemUri,
                            selectedUris = uiState.selectedDuplicateUris,
                            onToggleSelect = onToggleDuplicate,
                            onToggleFavorite = onToggleFavorite,
                            onCompare = {
                                if (group.items.size >= 2) comparePair = group.items[0] to group.items[1]
                            }
                        )
                    }
                }
            } else {
                if (uiState.similarPhotoGroups.isEmpty()) {
                    item { EmptyPhotosCard(onPickPhotos = onPickPhotos, onScanFolder = onGrantFolderAccess) }
                } else {
                    items(uiState.similarPhotoGroups, key = { it.groupId }) { group ->
                        PhotoGroupCard(
                            title = "Similar Photos • ${group.averageSimilarityPercent}% match",
                            subtitle = "${group.items.size} photos • Potential savings ${formatBytes(group.potentialSavingsBytes)}",
                            items = group.items,
                            bestUri = group.bestItemUri,
                            selectedUris = uiState.selectedSimilarUris,
                            onToggleSelect = onToggleSimilar,
                            onToggleFavorite = onToggleFavorite,
                            onCompare = {
                                if (group.items.size >= 2) comparePair = group.items[0] to group.items[1]
                            }
                        )
                    }
                }
            }
        }

        // Sticky Action Footer when items are selected
        if (activeSelectedItems.isNotEmpty()) {
            Surface(
                tonalElevation = 4.dp,
                shadowElevation = 6.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { reviewPending = activeSelectedItems to false },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("photos_move_trash_button")
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(lString(R.string.btn_move_to_trash), maxLines = 1)
                    }
                    Button(
                        onClick = { reviewPending = activeSelectedItems to true },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("photos_delete_selected_button")
                    ) {
                        Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("${lString(R.string.btn_delete_selected)} (${activeSelectedItems.size})", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun PhotoGroupCard(
    title: String,
    subtitle: String,
    items: List<ScannedFileItem>,
    bestUri: String,
    selectedUris: Set<String>,
    onToggleSelect: (String) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onCompare: () -> Unit
) {
    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(
                    onClick = onCompare,
                    modifier = Modifier.testTag("compare_photos_button")
                ) {
                    Icon(Icons.Rounded.Compare, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(lString(R.string.btn_compare))
                }
            }

            items.forEach { item ->
                val isSelected = item.uriString in selectedUris
                val isBest = item.uriString == bestUri
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        )
                        .border(
                            width = if (isBest) 1.5.dp else 0.5.dp,
                            color = if (isBest) AccentEmerald else MaterialTheme.colorScheme.outlineVariant,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable { onToggleSelect(item.uriString) }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(modifier = Modifier.size(64.dp)) {
                        AsyncImage(
                            model = Uri.parse(item.uriString),
                            contentDescription = item.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(10.dp))
                        )
                        Icon(
                            imageVector = if (isSelected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = if (isSelected) "Selected" else "Not selected",
                            tint = if (isSelected) AccentCoral else Color.White,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(4.dp)
                                .size(20.dp)
                                .background(Color.Black.copy(alpha = 0.35f), CircleShape)
                        )
                    }

                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (isBest) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = AccentEmerald.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = lString(R.string.badge_best_photo),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AccentEmerald,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = buildString {
                                append(formatBytes(item.sizeBytes))
                                if (item.resolutionLabel.isNotBlank()) append(" • ${item.resolutionLabel}")
                                if (item.sharpnessScore > 0) append(" • Sharpness ${item.sharpnessScore.toInt()}")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${dateFmt.format(Date(item.lastModified))} • ${item.locationLabel}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(onClick = { onToggleFavorite(item.uriString) }) {
                        Icon(
                            imageVector = if (item.isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (item.isFavorite) AccentCoral else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyPhotosCard(
    onPickPhotos: () -> Unit,
    onScanFolder: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_photo_organizer),
                contentDescription = "Smart photo organizer illustration",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .clip(RoundedCornerShape(18.dp))
            )
            Text(
                text = lString(R.string.no_photos_scanned),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = lString(R.string.no_photos_scanned_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onPickPhotos) {
                    Text(lString(R.string.btn_pick_photos))
                }
                OutlinedButton(onClick = onScanFolder) {
                    Text(lString(R.string.btn_scan_folder))
                }
            }
        }
    }
}

@Composable
private fun PhotoCompareDialog(
    left: ScannedFileItem,
    right: ScannedFileItem,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Compare Photos", style = MaterialTheme.typography.titleLarge) },
        text = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ComparePhotoColumn(item = left, badge = "AI Best Pick", badgeColor = AccentEmerald, modifier = Modifier.weight(1f))
                ComparePhotoColumn(item = right, badge = "Candidate", badgeColor = AccentViolet, modifier = Modifier.weight(1f))
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(lString(R.string.btn_close))
            }
        }
    )
}

@Composable
private fun ComparePhotoColumn(
    item: ScannedFileItem,
    badge: String,
    badgeColor: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        AsyncImage(
            model = Uri.parse(item.uriString),
            contentDescription = item.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
                .clip(RoundedCornerShape(12.dp))
        )
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = badgeColor.copy(alpha = 0.14f)
        ) {
            Text(
                text = badge,
                style = MaterialTheme.typography.labelSmall,
                color = badgeColor,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
        Text(item.name, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("Size: ${formatBytes(item.sizeBytes)}", style = MaterialTheme.typography.bodySmall)
        if (item.resolutionLabel.isNotBlank()) {
            Text("Res: ${item.resolutionLabel}", style = MaterialTheme.typography.bodySmall)
        }
        Text("Sharpness: ${item.sharpnessScore.toInt()}", style = MaterialTheme.typography.bodySmall)
    }
}
