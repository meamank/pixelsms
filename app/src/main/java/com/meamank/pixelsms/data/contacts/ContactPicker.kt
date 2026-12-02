package com.meamank.pixelsms.data.contacts

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.telephony.PhoneNumberUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * A contact selected from the system picker, ready to become an SMS recipient.
 *
 * [number] is the canonical dialable form the outbox stores. [displayNumber]
 * keeps the address book's spacing so the composer shows the number the way
 * the user recognises it.
 */
data class PickedContact(
    val name: String?,
    val number: String,
    val displayNumber: String = number,
)

/**
 * The system address-book picker for a single phone number.
 *
 * Picking from the phone table (rather than the contact table) means the
 * result is already the exact number the user tapped, so no extra
 * "which number?" step is needed. Some OEM pickers still return a contact
 * URI; [resolve] handles that too.
 */
object ContactPicker {
    fun intent(): Intent =
        Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)

    /** Reads the selected row off the main thread and normalises its number. */
    suspend fun resolve(context: Context, data: Uri): PickedContact? =
        withContext(Dispatchers.IO) {
            runCatching { readPhoneRow(context, data) }.getOrNull()
                ?: runCatching { readContactRow(context, data) }.getOrNull()
        }

    private fun readPhoneRow(context: Context, uri: Uri): PickedContact? =
        context.contentResolver
            .query(
                uri,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ),
                null,
                null,
                null,
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return null
                picked(cursor.getString(0), cursor.getString(1))
            }

    /** Fallback for pickers that hand back a contact URI instead of a phone row. */
    private fun readContactRow(context: Context, uri: Uri): PickedContact? {
        // Contacts can appear more than once (e.g. a lookup URI plus a raw
        // contact); the first row is the one the picker showed.
        val contactId =
            context.contentResolver
                .query(
                    uri,
                    arrayOf(ContactsContract.Contacts._ID),
                    null,
                    null,
                    null,
                )?.use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }
                ?: return null
        return context.contentResolver
            .query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ),
                "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID}=?",
                arrayOf(contactId.toString()),
                null,
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return null
                picked(cursor.getString(0), cursor.getString(1))
            }
    }

    private fun picked(rawNumber: String?, rawName: String?): PickedContact? {
        val display = rawNumber?.trim()?.replace(Regex("\\s+"), " ")?.takeIf(String::isNotEmpty)
            ?: return null
        // Keep the canonical +country form for the outbox while displaying the
        // address book's own formatting.
        val number = PhoneNumberUtils.normalizeNumber(display).ifBlank { display }
        val name = rawName?.trim()?.takeIf(String::isNotEmpty)
        return PickedContact(name = name, number = number, displayNumber = display)
    }
}
