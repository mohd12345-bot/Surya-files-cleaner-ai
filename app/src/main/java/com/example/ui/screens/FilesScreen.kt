package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.files.ManagedFileNode
import com.example.data.model.FileCategory
import com.example.data.model.FileSortOption
import com.example.data.model.formatBytes
import com.example.ui.i18n.lString
import com.example.ui.theme.AccentAmber
import com.example.ui.theme.AccentEmerald
import com.example.ui.theme.AccentViolet
import com.example.ui.theme.RoyalBlue
import com.example.ui.viewmodel.FileManagerUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun FilesScreen(
    uiState: FileManagerUiState,
    authorizedFolders: Set<String>,
    trashCount: Int,
    canNavigateUp: Boolean,
    onNavigateUp: () -> Unit,
    onOpenWorkspace: () -> Unit,
    onOpenSafTree: (String) -> Unit,
    onMountSafFolder: () -> Unit,
    onOpenDirectory: (ManagedFileNode) -> Unit,
    onSearchChange: (String) -> Unit,
    onCategorySelect: (FileCategory) -> Unit,
    onSortSelect: (FileSortOption) -> Unit,
    onCreateFolder: (String) -> Unit,
    onRename: (ManagedFileNode, String) -> Unit,
    onCopy: (ManagedFileNode) -> Unit,
    onMove: (ManagedFileNode) -> Unit,
    onPasteHere: () -> Unit,
    onShare: (ManagedFileNode) -> Unit,
    onCompress: (ManagedFileNode) -> Unit,
    onExtract: (ManagedFileNode) -> Unit,
    onDeleteToTrash: (ManagedFileNode) -> Unit,
    onOpenRecycleBin: () -> Unit
) {
    var showNewFolderDialog by remember { mutableStateOf(false) }
    var newFolderName by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<ManagedFileNode?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var propertiesTarget by remember { mutableStateOf<ManagedFileNode?>(null) }
    var sortMenuExpanded by remember { mutableStateOf(false) }

    if (showNewFolderDialog) {
        AlertDialog(
            onDismissRequest = { showNewFolderDialog = false },
            title = { Text("New Folder") },
            text = {
                OutlinedTextField(
                    value = newFolderName,
                    onValueChange = { newFolderName = it },
                    label = { Text("Folder name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (newFolderName.isNotBlank()) {
                        onCreateFolder(newFolderName)
                        newFolderName = ""
                        showNewFolderDialog = false
                    }
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showNewFolderDialog = false }) { Text(lString(R.string.btn_cancel)) }
            }
        )
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text(lString(R.string.action_rename)) },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    label = { Text("New name") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (renameInput.isNotBlank()) {
                        onRename(target, renameInput)
                        renameTarget = null
                    }
                }) { Text(lString(R.string.btn_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) { Text(lString(R.string.btn_cancel)) }
            }
        )
    }

    propertiesTarget?.let { target ->
        val dateStr = SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault()).format(Date(target.lastModified))
        AlertDialog(
            onDismissRequest = { propertiesTarget = null },
            icon = { Icon(Icons.Rounded.Info, contentDescription = null) },
            title = { Text(lString(R.string.action_properties)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Name: ${target.name}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    Text("Type: ${if (target.isDirectory) "Folder" else target.mimeType}", style = MaterialTheme.typography.bodySmall)
                    Text("Size: ${if (target.isDirectory) "Directory" else formatBytes(target.sizeBytes)}", style = MaterialTheme.typography.bodySmall)
                    Text("Modified: $dateStr", style = MaterialTheme.typography.bodySmall)
                    Text("Location: ${target.locationPath}", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                TextButton(onClick = { propertiesTarget = null }) { Text(lString(R.string.btn_close)) }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                if (canNavigateUp) {
                    IconButton(onClick = onNavigateUp) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Up")
                    }
                }
                Column {
                    Text(
                        text = lString(R.string.files_title),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = uiState.breadcrumbPath,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row {
                IconButton(
                    onClick = { showNewFolderDialog = true },
                    modifier = Modifier.testTag("files_new_folder_button")
                ) {
                    Icon(Icons.Rounded.CreateNewFolder, contentDescription = "New Folder")
                }
                Box {
                    IconButton(
                        onClick = { sortMenuExpanded = true },
                        modifier = Modifier.testTag("files_sort_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Sort, contentDescription = "Sort")
                    }
                    DropdownMenu(expanded = sortMenuExpanded, onDismissRequest = { sortMenuExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text("Name (A–Z)") },
                            onClick = { onSortSelect(FileSortOption.NAME_ASC); sortMenuExpanded = false }
                        )
                        DropdownMenuItem(
                            text = { Text("Size (Largest)") },
                            onClick = { onSortSelect(FileSortOption.SIZE_DESC); sortMenuExpanded = false }
                        )
                        DropdownMenuItem(
                            text = { Text("Date (Newest)") },
                            onClick = { onSortSelect(FileSortOption.DATE_DESC); sortMenuExpanded = false }
                        )
                    }
                }
            }
        }

        // Storage Mount Chips (Workspace, SAF folders, Mount SAF, Recycle Bin)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = !uiState.isBrowsingSaf,
                onClick = onOpenWorkspace,
                label = { Text("Workspace") },
                leadingIcon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp)) }
            )
            authorizedFolders.forEachIndexed { idx, uriStr ->
                FilterChip(
                    selected = uiState.currentSafTreeUri == uriStr,
                    onClick = { onOpenSafTree(uriStr) },
                    label = { Text("SAF #${idx + 1}") },
                    leadingIcon = { Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
            }
            OutlinedButton(
                onClick = onMountSafFolder,
                modifier = Modifier.testTag("files_mount_saf_button")
            ) {
                Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(lString(R.string.btn_add_storage_folder))
            }
            OutlinedButton(
                onClick = onOpenRecycleBin,
                modifier = Modifier.testTag("files_recycle_bin_button")
            ) {
                Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Trash ($trashCount)")
            }
        }

        // Search Bar
        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text(lString(R.string.search_files_hint)) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .testTag("files_search_input")
        )

        // Category Filter Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val cats = listOf(
                FileCategory.ALL to "All",
                FileCategory.PHOTOS to "Photos",
                FileCategory.VIDEOS to "Videos",
                FileCategory.AUDIO to "Audio",
                FileCategory.DOCUMENTS to "Docs",
                FileCategory.ARCHIVES to "ZIP"
            )
            cats.forEach { (cat, label) ->
                FilterChip(
                    selected = uiState.selectedCategory == cat,
                    onClick = { onCategorySelect(cat) },
                    label = { Text(label) }
                )
            }
        }

        // Clipboard Paste Banner
        uiState.clipboardNode?.let { staged ->
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${if (uiState.clipboardIsMove) "Move" else "Copy"}: ${staged.name}",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Button(
                        onClick = onPasteHere,
                        modifier = Modifier.testTag("files_paste_button")
                    ) {
                        Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Paste Here")
                    }
                }
            }
        }

        // File List
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (uiState.displayedNodes.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(40.dp)
                            )
                            Text("This folder is empty", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Mount any device folder via Android SAF or create folders in your local workspace.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(uiState.displayedNodes, key = { it.id }) { node ->
                    FileNodeRow(
                        node = node,
                        onOpen = { if (node.isDirectory) onOpenDirectory(node) else propertiesTarget = node },
                        onCopy = { onCopy(node) },
                        onMove = { onMove(node) },
                        onRename = { renameInput = node.name; renameTarget = node },
                        onShare = { onShare(node) },
                        onCompress = { onCompress(node) },
                        onExtract = { onExtract(node) },
                        onProperties = { propertiesTarget = node },
                        onDelete = { onDeleteToTrash(node) }
                    )
                }
            }
        }
    }
}

@Composable
private fun FileNodeRow(
    node: ManagedFileNode,
    onOpen: () -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onRename: () -> Unit,
    onShare: () -> Unit,
    onCompress: () -> Unit,
    onExtract: () -> Unit,
    onProperties: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    val dateFmt = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }

    val (icon, tint) = when {
        node.isDirectory -> Icons.Rounded.Folder to AccentAmber
        node.category == FileCategory.PHOTOS -> Icons.Rounded.Image to RoyalBlue
        node.category == FileCategory.VIDEOS -> Icons.Rounded.VideoFile to AccentViolet
        node.category == FileCategory.AUDIO -> Icons.Rounded.AudioFile to AccentEmerald
        node.category == FileCategory.ARCHIVES -> Icons.Rounded.Archive to AccentAmber
        else -> Icons.Rounded.Description to MaterialTheme.colorScheme.primary
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(30.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = node.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (node.isDirectory) {
                        "Folder • ${dateFmt.format(Date(node.lastModified))}"
                    } else {
                        "${formatBytes(node.sizeBytes)} • ${dateFmt.format(Date(node.lastModified))}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = "More actions")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(lString(R.string.action_copy)) },
                        leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                        onClick = { menuOpen = false; onCopy() }
                    )
                    DropdownMenuItem(
                        text = { Text(lString(R.string.action_move)) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.DriveFileMove, contentDescription = null) },
                        onClick = { menuOpen = false; onMove() }
                    )
                    DropdownMenuItem(
                        text = { Text(lString(R.string.action_rename)) },
                        leadingIcon = { Icon(Icons.Rounded.DriveFileRenameOutline, contentDescription = null) },
                        onClick = { menuOpen = false; onRename() }
                    )
                    if (!node.isDirectory) {
                        DropdownMenuItem(
                            text = { Text(lString(R.string.action_share)) },
                            leadingIcon = { Icon(Icons.Rounded.Share, contentDescription = null) },
                            onClick = { menuOpen = false; onShare() }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(lString(R.string.action_compress)) },
                        leadingIcon = { Icon(Icons.Rounded.Archive, contentDescription = null) },
                        onClick = { menuOpen = false; onCompress() }
                    )
                    if (node.name.endsWith(".zip", ignoreCase = true)) {
                        DropdownMenuItem(
                            text = { Text(lString(R.string.action_extract)) },
                            leadingIcon = { Icon(Icons.Rounded.Unarchive, contentDescription = null) },
                            onClick = { menuOpen = false; onExtract() }
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(lString(R.string.action_properties)) },
                        leadingIcon = { Icon(Icons.Rounded.Info, contentDescription = null) },
                        onClick = { menuOpen = false; onProperties() }
                    )
                    DropdownMenuItem(
                        text = { Text(lString(R.string.action_delete), color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                        onClick = { menuOpen = false; onDelete() }
                    )
                }
            }
        }
    }
}
