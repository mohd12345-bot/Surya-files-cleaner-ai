package com.example.data.contacts

import android.content.ContentProviderOperation
import android.content.Context
import android.provider.ContactsContract
import com.example.data.local.CleanerDao
import com.example.data.local.ContactBackupEntity
import com.example.data.model.ContactBackupSummary
import com.example.data.model.DeviceContact
import com.example.data.model.DuplicateContactGroup
import com.example.data.model.DuplicateContactReason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class ContactCleanerRepository(
    private val context: Context,
    private val dao: CleanerDao
) {

    val backupsFlow: Flow<List<ContactBackupSummary>> = dao.getContactBackups().map { list ->
        list.map {
            ContactBackupSummary(
                id = it.id,
                createdAt = it.createdAt,
                contactCount = it.contactCount,
                description = it.description,
                payloadJson = it.payloadJson
            )
        }
    }

    suspend fun scanDuplicateContacts(): Pair<Int, List<DuplicateContactGroup>> = withContext(Dispatchers.IO) {
        val contacts = loadAllDeviceContacts()
        val groups = mutableListOf<DuplicateContactGroup>()
        val usedIds = mutableSetOf<Long>()

        // 1. Group by normalized phone number (last 10 digits or full normalized digits)
        val byPhone = mutableMapOf<String, MutableList<DeviceContact>>()
        for (c in contacts) {
            c.phoneNumbers.map { normalizePhone(it) }.filter { it.length >= 7 }.distinct().forEach { norm ->
                byPhone.getOrPut(norm) { mutableListOf() }.add(c)
            }
        }
        byPhone.filter { it.value.distinctBy { c -> c.contactId }.size > 1 }.forEach { (phone, list) ->
            val unique = list.distinctBy { it.contactId }
            val primary = chooseBestPrimary(unique)
            groups.add(
                DuplicateContactGroup(
                    groupId = "phone_$phone",
                    reason = DuplicateContactReason.SAME_PHONE,
                    matchKey = phone,
                    contacts = unique,
                    primaryContactId = primary.contactId
                )
            )
            unique.forEach { usedIds.add(it.contactId) }
        }

        // 2. Group remaining by normalized email
        val byEmail = mutableMapOf<String, MutableList<DeviceContact>>()
        for (c in contacts.filter { it.contactId !in usedIds }) {
            c.emails.map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct().forEach { email ->
                byEmail.getOrPut(email) { mutableListOf() }.add(c)
            }
        }
        byEmail.filter { it.value.distinctBy { c -> c.contactId }.size > 1 }.forEach { (email, list) ->
            val unique = list.distinctBy { it.contactId }
            val primary = chooseBestPrimary(unique)
            groups.add(
                DuplicateContactGroup(
                    groupId = "email_$email",
                    reason = DuplicateContactReason.SAME_EMAIL,
                    matchKey = email,
                    contacts = unique,
                    primaryContactId = primary.contactId
                )
            )
            unique.forEach { usedIds.add(it.contactId) }
        }

        // 3. Group remaining by normalized exact display name
        val byName = contacts
            .filter { it.contactId !in usedIds && it.displayName.isNotBlank() }
            .groupBy { it.displayName.trim().lowercase().replace(Regex("\\s+"), " ") }
            .filter { it.value.size > 1 }

        byName.forEach { (normName, list) ->
            val primary = chooseBestPrimary(list)
            groups.add(
                DuplicateContactGroup(
                    groupId = "name_$normName",
                    reason = DuplicateContactReason.SAME_NAME,
                    matchKey = list.first().displayName,
                    contacts = list,
                    primaryContactId = primary.contactId
                )
            )
        }

        contacts.size to groups
    }

    /**
     * Always creates a full local JSON backup in Room before applying ContentProviderOperation merge.
     */
    suspend fun backupAndMergeGroup(
        group: DuplicateContactGroup,
        primaryContactId: Long
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val primary = group.contacts.firstOrNull { it.contactId == primaryContactId }
                ?: group.contacts.first()
            val duplicates = group.contacts.filter { it.contactId != primary.contactId }
            if (duplicates.isEmpty()) return@runCatching 0

            // Step 1: Mandatory local backup before modifying any contact
            val backupJson = serializeContactsToJson(group.contacts)
            dao.insertContactBackup(
                ContactBackupEntity(
                    createdAt = System.currentTimeMillis(),
                    contactCount = group.contacts.size,
                    description = "Pre-merge backup: ${primary.displayName} (${group.contacts.size} contacts)",
                    payloadJson = backupJson
                )
            )

            // Step 2: Merge all unique phone numbers, emails, and notes into primary raw contact
            val existingPhones = primary.phoneNumbers.map { normalizePhone(it) }.toMutableSet()
            val existingEmails = primary.emails.map { it.trim().lowercase() }.toMutableSet()
            val combinedNotes = buildList {
                if (primary.note.isNotBlank()) add(primary.note.trim())
                duplicates.map { it.note.trim() }.filter { it.isNotBlank() && it != primary.note.trim() }
                    .distinct().forEach { add(it) }
            }.joinToString("\n")

            val ops = ArrayList<ContentProviderOperation>()

            for (dup in duplicates) {
                for (phone in dup.phoneNumbers) {
                    val norm = normalizePhone(phone)
                    if (norm.isNotEmpty() && existingPhones.add(norm)) {
                        ops.add(
                            ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                                .withValue(ContactsContract.Data.RAW_CONTACT_ID, primary.rawContactId)
                                .withValue(
                                    ContactsContract.Data.MIMETYPE,
                                    ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE
                                )
                                .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, phone)
                                .withValue(
                                    ContactsContract.CommonDataKinds.Phone.TYPE,
                                    ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE
                                )
                                .build()
                        )
                    }
                }
                for (email in dup.emails) {
                    val norm = email.trim().lowercase()
                    if (norm.isNotEmpty() && existingEmails.add(norm)) {
                        ops.add(
                            ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                                .withValue(ContactsContract.Data.RAW_CONTACT_ID, primary.rawContactId)
                                .withValue(
                                    ContactsContract.Data.MIMETYPE,
                                    ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE
                                )
                                .withValue(ContactsContract.CommonDataKinds.Email.ADDRESS, email)
                                .withValue(
                                    ContactsContract.CommonDataKinds.Email.TYPE,
                                    ContactsContract.CommonDataKinds.Email.TYPE_OTHER
                                )
                                .build()
                        )
                    }
                }
            }

            if (combinedNotes.isNotBlank() && combinedNotes != primary.note.trim()) {
                ops.add(
                    ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
                        .withValue(ContactsContract.Data.RAW_CONTACT_ID, primary.rawContactId)
                        .withValue(
                            ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE
                        )
                        .withValue(ContactsContract.CommonDataKinds.Note.NOTE, combinedNotes)
                        .build()
                )
            }

            // Step 3: Delete merged redundant raw contacts
            for (dup in duplicates) {
                ops.add(
                    ContentProviderOperation.newDelete(ContactsContract.RawContacts.CONTENT_URI)
                        .withSelection("${ContactsContract.RawContacts._ID} = ?", arrayOf(dup.rawContactId.toString()))
                        .build()
                )
            }

            context.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
            duplicates.size
        }
    }

    private fun loadAllDeviceContacts(): List<DeviceContact> {
        val resolver = context.contentResolver
        val contactMap = LinkedHashMap<Long, MutableContactBuilder>()

        val rawProjection = arrayOf(
            ContactsContract.RawContacts._ID,
            ContactsContract.RawContacts.CONTACT_ID,
            ContactsContract.RawContacts.DISPLAY_NAME_PRIMARY
        )
        resolver.query(
            ContactsContract.RawContacts.CONTENT_URI,
            rawProjection,
            "${ContactsContract.RawContacts.DELETED} = 0",
            null,
            null
        )?.use { cursor ->
            val rawIdCol = cursor.getColumnIndex(ContactsContract.RawContacts._ID)
            val contactIdCol = cursor.getColumnIndex(ContactsContract.RawContacts.CONTACT_ID)
            val nameCol = cursor.getColumnIndex(ContactsContract.RawContacts.DISPLAY_NAME_PRIMARY)
            while (cursor.moveToNext()) {
                val rawId = cursor.getLong(rawIdCol)
                val contactId = cursor.getLong(contactIdCol)
                val name = cursor.getString(nameCol) ?: ""
                if (contactId > 0L && !contactMap.containsKey(contactId)) {
                    contactMap[contactId] = MutableContactBuilder(contactId, rawId, name)
                }
            }
        }

        val dataProjection = arrayOf(
            ContactsContract.Data.CONTACT_ID,
            ContactsContract.Data.MIMETYPE,
            ContactsContract.Data.DATA1
        )
        resolver.query(
            ContactsContract.Data.CONTENT_URI,
            dataProjection,
            null,
            null,
            null
        )?.use { cursor ->
            val cIdCol = cursor.getColumnIndex(ContactsContract.Data.CONTACT_ID)
            val mimeCol = cursor.getColumnIndex(ContactsContract.Data.MIMETYPE)
            val data1Col = cursor.getColumnIndex(ContactsContract.Data.DATA1)
            while (cursor.moveToNext()) {
                val cId = cursor.getLong(cIdCol)
                val builder = contactMap[cId] ?: continue
                val mime = cursor.getString(mimeCol) ?: continue
                val data1 = cursor.getString(data1Col)?.trim().orEmpty()
                if (data1.isEmpty()) continue
                when (mime) {
                    ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE -> builder.phones.add(data1)
                    ContactsContract.CommonDataKinds.Email.CONTENT_ITEM_TYPE -> builder.emails.add(data1)
                    ContactsContract.CommonDataKinds.Note.CONTENT_ITEM_TYPE -> builder.note = data1
                    ContactsContract.CommonDataKinds.Organization.CONTENT_ITEM_TYPE -> builder.org = data1
                }
            }
        }

        return contactMap.values.map { it.build() }
    }

    private fun chooseBestPrimary(contacts: List<DeviceContact>): DeviceContact {
        return contacts.maxByOrNull { c ->
            (c.phoneNumbers.size * 3) + (c.emails.size * 3) +
                (if (c.note.isNotBlank()) 2 else 0) + (if (c.displayName.isNotBlank()) 2 else 0)
        } ?: contacts.first()
    }

    private fun normalizePhone(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return if (digits.length > 10) digits.takeLast(10) else digits
    }

    private fun serializeContactsToJson(contacts: List<DeviceContact>): String {
        val arr = JSONArray()
        contacts.forEach { c ->
            val obj = JSONObject()
            obj.put("contactId", c.contactId)
            obj.put("displayName", c.displayName)
            obj.put("phones", JSONArray(c.phoneNumbers))
            obj.put("emails", JSONArray(c.emails))
            obj.put("note", c.note)
            obj.put("organization", c.organization)
            arr.put(obj)
        }
        return arr.toString(2)
    }

    private class MutableContactBuilder(
        val contactId: Long,
        val rawContactId: Long,
        val displayName: String
    ) {
        val phones = LinkedHashSet<String>()
        val emails = LinkedHashSet<String>()
        var note: String = ""
        var org: String = ""

        fun build() = DeviceContact(
            contactId = contactId,
            rawContactId = rawContactId,
            displayName = displayName.ifBlank { phones.firstOrNull() ?: emails.firstOrNull() ?: "Unnamed Contact" },
            phoneNumbers = phones.toList(),
            emails = emails.toList(),
            note = note,
            organization = org
        )
    }
}
