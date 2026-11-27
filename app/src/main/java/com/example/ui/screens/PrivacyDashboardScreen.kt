package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.local.ProtectedFolderEntity
import com.example.ui.i18n.lString
import com.example.ui.theme.AccentEmerald

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyDashboardScreen(
    authorizedFoldersCount: Int,
    gmailConnected: Boolean,
    protectedFolders: List<ProtectedFolderEntity>,
    onAddProtectedFolder: (pathOrName: String) -> Unit,
    onRemoveProtectedFolder: (uriOrPath: String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val contactsGranted = ContextCompat.checkSelfPermission(
        context, Manifest.permission.READ_CONTACTS
    ) == PackageManager.PERMISSION_GRANTED

    var showAddProtected by remember { mutableStateOf(false) }
    var folderKeyword by remember { mutableStateOf("") }

    if (showAddProtected) {
        AlertDialog(
            onDismissRequest = { showAddProtected = false },
            title = { Text("Add Protected Folder") },
            text = {
                OutlinedTextField(
                    value = folderKeyword,
                    onValueChange = { folderKeyword = it },
                    label = { Text("Folder name (e.g. TaxDocs, Family)") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (folderKeyword.isNotBlank()) {
                        onAddProtectedFolder(folderKeyword.trim())
                        folderKeyword = ""
                        showAddProtected = false
                    }
                }) { Text("Protect") }
            },
            dismissButton = {
                TextButton(onClick = { showAddProtected = false }) { Text(lString(R.string.btn_cancel)) }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(lString(R.string.setting_privacy_dashboard), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(32.dp)
                        )
                        Column {
                            Text(
                                text = "Local-First Privacy Architecture",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Text(
                                text = "SHA-256 hashing, perceptual photo similarity, sharpness scoring, and contact duplicate detection run 100% on your device. No personal files are uploaded.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }
            }

            item {
                Text("Permission & Access Status", style = MaterialTheme.typography.titleMedium)
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PermissionRow("Scoped Storage Folders (SAF)", "$authorizedFoldersCount folder(s) granted", authorizedFoldersCount > 0)
                    PermissionRow("Android Photo Picker", "Zero-permission on-demand access", true)
                    PermissionRow("Contacts Access", if (contactsGranted) "Granted (on-device only)" else "Not requested / denied", contactsGranted)
                    PermissionRow("Gmail OAuth 2.0", if (gmailConnected) "Authorized (gmail.modify)" else "Disconnected", gmailConnected)
                    PermissionRow("Restricted SMS / Broad Storage", "Never requested (Play Policy compliant)", true)
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(lString(R.string.setting_protected_folders), style = MaterialTheme.typography.titleMedium)
                    TextButton(
                        onClick = { showAddProtected = true },
                        modifier = Modifier.testTag("add_protected_folder_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Add")
                    }
                }
            }

            if (protectedFolders.isEmpty()) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Text(
                            text = "System directories, app databases, and Recycle Bin are always protected automatically. Add custom folder names here to exclude them from every scan.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                items(protectedFolders, key = { it.uriOrPath }) { pf ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(Icons.Rounded.Lock, contentDescription = null, tint = AccentEmerald)
                                Text(pf.displayName, style = MaterialTheme.typography.titleSmall)
                            }
                            IconButton(onClick = { onRemoveProtectedFolder(pf.uriOrPath) }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove protection")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(title: String, status: String, active: Boolean) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (active) AccentEmerald.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceVariant
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (active) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = AccentEmerald, modifier = Modifier.size(14.dp))
                    }
                    Text(
                        text = if (active) "Active" else "Off",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) AccentEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
