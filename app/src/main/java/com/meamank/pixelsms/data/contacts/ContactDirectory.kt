package com.meamank.pixelsms.data.contacts

import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.ContactsContract.PhoneLookup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** A resolved address-book entry: the label to show and its thumbnail, if any. */
data class ContactRecord(val name: String, val photoUri: String?)

/**
 * In-memory snapshot of the address book, keyed by phone number.
 *
 * The inbox needs a name for every visible thread on every frame, so a
 * per-row `PhoneLookup` query is far too slow. Instead the directory reads the
 * phone table once on IO, keeps a normalised number → contact map, and bumps
 * [version] whenever the address book changes. Callers observe the version
 * and recompose; lookups themselves are synchronous and cheap.
 *
 * When contacts access is denied the query fails/returns nothing, the map
 * stays empty and senders render as raw addresses exactly as before.
 */
class ContactDirectory private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val entries = HashMap<String, ContactRecord>(512)
    private val lock = Any()
    private var loaded = false

    private val _version = MutableStateFlow(0L)

    /** Increments after every completed address-book read. */
    val version: StateFlow<Long> = _version.asStateFlow()

    init {
        runCatching {
            appContext.contentResolver.registerContentObserver(
                ContactsContract.Contacts.CONTENT_URI,
                true,
                object : ContentObserver(Handler(Looper.getMainLooper())) {
                    override fun onChange(selfChange: Boolean) {
                        reload()
                    }
                },
            )
        }
        reload()
    }

    /** Re-reads the address book on IO; safe to call after a permission grant. */
    fun reload() {
        scope.launch {
            val snapshot = runCatching(::readContacts).getOrElse { emptyMap() }
            synchronized(lock) {
                entries.clear()
                entries.putAll(snapshot)
                loaded = true
                _version.value += 1
            }
        }
    }

    /** Cached contact for [rawAddress], or null when unknown/not yet loaded. */
    fun contactFor(rawAddress: String?): ContactRecord? {
        val keys = ContactKeys.lookupKeys(rawAddress)
        if (keys.isEmpty()) return null
        synchronized(lock) {
            if (!loaded) return null
            for (key in keys) entries[key]?.let { return it }
        }
        return null
    }

    /**
     * Lookup for one-off callers such as the incoming-SMS notifier, which may
     * run before the background address-book read has finished. Once the map
     * is loaded a miss is final; before that a single filtered [PhoneLookup]
     * avoids showing a number on a cold-start notification.
     */
    fun contactForNow(rawAddress: String?): ContactRecord? {
        if (!ContactKeys.isLookupNumber(rawAddress)) return null
        contactFor(rawAddress)?.let { return it }
        synchronized(lock) { if (loaded) return null }
        return runCatching { queryContact(rawAddress) }.getOrNull()
    }

    private fun queryContact(rawAddress: String?): ContactRecord? {
        if (rawAddress.isNullOrBlank()) return null
        val uri =
            Uri.withAppendedPath(
                PhoneLookup.CONTENT_FILTER_URI,
                Uri.encode(rawAddress),
            )
        appContext.contentResolver
            .query(
                uri,
                arrayOf(
                    PhoneLookup.DISPLAY_NAME,
                    PhoneLookup.PHOTO_THUMBNAIL_URI,
                    PhoneLookup.PHOTO_URI,
                ),
                null,
                null,
                null,
            )?.use { cursor ->
                if (!cursor.moveToFirst()) return null
                val name = cursor.getString(0)?.trim()?.takeIf(String::isNotEmpty) ?: return null
                val photo =
                    cursor.getString(1)?.takeIf(String::isNotBlank)
                        ?: cursor.getString(2)?.takeIf(String::isNotBlank)
                return ContactRecord(name, photo)
            }
        return null
    }

    private fun readContacts(): Map<String, ContactRecord> {
        val projection =
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.NUMBER,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
                ContactsContract.CommonDataKinds.Phone.PHOTO_URI,
            )
        val snapshot = HashMap<String, ContactRecord>(512)
        appContext.contentResolver
            .query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                null,
            )?.use { cursor ->
                val numberIndex =
                    cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val nameIndex =
                    cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val thumbnailIndex =
                    cursor.getColumnIndexOrThrow(
                        ContactsContract.CommonDataKinds.Phone.PHOTO_THUMBNAIL_URI,
                    )
                val photoIndex =
                    cursor.getColumnIndexOrThrow(ContactsContract.CommonDataKinds.Phone.PHOTO_URI)
                while (cursor.moveToNext()) {
                    val number = cursor.getString(numberIndex) ?: continue
                    val name = cursor.getString(nameIndex)?.trim() ?: continue
                    if (name.isEmpty()) continue
                    val photo =
                        cursor.getString(thumbnailIndex)?.takeIf(String::isNotBlank)
                            ?: cursor.getString(photoIndex)?.takeIf(String::isNotBlank)
                    val record = ContactRecord(name, photo)
                    // A contact with the same number twice (or a duplicate
                    // contact) keeps the first row - names never flicker.
                    for (key in ContactKeys.indexKeys(number)) {
                        snapshot.putIfAbsent(key, record)
                    }
                }
            }
        return snapshot
    }

    companion object {
        @Volatile private var instance: ContactDirectory? = null

        fun get(context: Context): ContactDirectory =
            instance ?: synchronized(this) {
                instance ?: ContactDirectory(context.applicationContext).also { instance = it }
            }
    }
}
