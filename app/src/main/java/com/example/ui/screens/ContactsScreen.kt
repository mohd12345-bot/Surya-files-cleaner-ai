package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MergeType
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.data.model.ContactBackupSummary
import com.example.data.model.DuplicateContactReason
import com.example.ui.i18n.lString
import com.example.ui.theme.AccentEmerald
import com.example.ui.viewmodel.ContactsUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactsScreen(
    uiState: ContactsUiState,
    backups: List<ContactBackupSummary>,
    onScanContacts: () -> Unit,
    onToggleGroup: (String) -> Unit,
    onSelectPrimary: (groupId: String, contactId: Long) -> Unit,
    onConfirmMerge: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var hasPermissions by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CONTACTS) == PackageManager.PERMISSION_GRANTED
        )
    }
    var showConfirmMerge by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        hasPermissions = (result[Manifest.permission.READ_CONTACTS] == true) &&
            (result[Manifest.permission.WRITE_CONTACTS] == true)
        if (hasPermissions) onScanContacts()
    }

    LaunchedEffect(hasPermissions) {
        if (hasPermissions && uiState.totalContactsScanned == 0 && !uiState.isScanning) {
            onScanContacts()
        }
    }

    if (showConfirmMerge) {
        AlertDialog(
            onDismissRequest = { showConfirmMerge = false },
            icon = { Icon(Icons.AutoMirrored.Rounded.MergeType, contentDescription = null) },
            title = { Text("Backup & Merge Contacts?") },
            text = {
                Text(
                    "Smart AI Cleaner will first save a local backup of all contacts in the ${uiState.selectedGroupIds.size} selected group(s), then combine phone numbers, emails, and notes into each chosen Primary contact."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmMerge = false
                        onConfirmMerge()
                    },
                    modifier = Modifier.testTag("confirm_merge_contacts_button")
                ) { Text(lString(R.string.btn_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmMerge = false }) { Text(lString(R.string.btn_cancel)) }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(lString(R.string.contacts_title), style = MaterialTheme.typography.titleLarge)
                        if (hasPermissions) {
                            Text(
                                text = "${uiState.totalContactsScanned} contacts scanned • ${uiState.duplicateGroups.size} duplicate group(s)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (hasPermissions) {
                        IconButton(onClick = onScanContacts) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Rescan contacts")
                        }
                    }
                }
            )
        },
        bottomBar = {
            if (hasPermissions && uiState.selectedGroupIds.isNotEmpty()) {
                Surface(tonalElevation = 4.dp, shadowElevation = 6.dp) {
                    Button(
                        onClick = { showConfirmMerge = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                            .height(50.dp)
                            .testTag("merge_selected_contacts_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.MergeType, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("${lString(R.string.btn_merge_selected)} (${uiState.selectedGroupIds.size})")
                    }
                }
            }
        }
    ) { padding ->
        if (!hasPermissions) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Rounded.Contacts,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(56.dp)
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = lString(R.string.contacts_perm_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = lString(R.string.contacts_perm_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = {
                        permissionLauncher.launch(
                            arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
                        )
                    },
                    modifier = Modifier.testTag("grant_contacts_permission_button")
                ) {
                    Text(lString(R.string.btn_grant_contacts))
                }
            }
        } else {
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
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Shield, contentDescription = null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                            Text(
                                text = lString(R.string.contacts_backup_notice),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }

                if (uiState.isScanning) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalArrangement = Arrangement.Center
                        ) { CircularProgressIndicator() }
                    }
                } else if (uiState.duplicateGroups.isEmpty()) {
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
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = AccentEmerald, modifier = Modifier.size(40.dp))
                                Text("No duplicate contacts found", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Scanned ${uiState.totalContactsScanned} device contact(s) locally.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(uiState.duplicateGroups, key = { it.groupId }) { group ->
                        val isChecked = group.groupId in uiState.selectedGroupIds
                        val currentPrimaryId = uiState.primaryOverrides[group.groupId] ?: group.primaryContactId
                        val reasonText = when (group.reason) {
                            DuplicateContactReason.SAME_PHONE -> "Matching Phone: ${group.matchKey}"
                            DuplicateContactReason.SAME_EMAIL -> "Matching Email: ${group.matchKey}"
                            DuplicateContactReason.SAME_NAME -> "Matching Name: ${group.matchKey}"
                        }
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = isChecked,
                                        onCheckedChange = { onToggleGroup(group.groupId) }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(reasonText, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text(
                                            text = "Select the Primary contact to keep:",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                group.contacts.forEach { contact ->
                                    val isPrimary = contact.contactId == currentPrimaryId
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onSelectPrimary(group.groupId, contact.contactId) }
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = isPrimary,
                                            onClick = { onSelectPrimary(group.groupId, contact.contactId) }
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(contact.displayName, style = MaterialTheme.typography.titleSmall)
                                                if (isPrimary) {
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = AccentEmerald.copy(alpha = 0.14f)
                                                    ) {
                                                        Text(
                                                            text = lString(R.string.primary_contact),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = AccentEmerald,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            if (contact.phoneNumbers.isNotEmpty()) {
                                                Text(
                                                    text = "Phone: ${contact.phoneNumbers.joinToString(", ")}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (contact.emails.isNotEmpty()) {
                                                Text(
                                                    text = "Email: ${contact.emails.joinToString(", ")}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (backups.isNotEmpty()) {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Rounded.Backup, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text("Local Contact Backups (${backups.size})", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                    items(backups.take(5), key = { it.id }) { backup ->
                        val fmt = SimpleDateFormat("MMM d, yyyy HH:mm", Locale.getDefault())
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp)
                            ) {
                                Text(backup.description, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Saved locally • ${fmt.format(Date(backup.createdAt))}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
