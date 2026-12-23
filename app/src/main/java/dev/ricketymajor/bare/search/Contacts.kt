package dev.ricketymajor.bare.search

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.Contacts as SystemContacts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

const val MAX_CONTACTS = 3

/** U3 (D9): a contact with a phone number. Memory and screen only, never Room or logs. */
data class Contact(val name: String, val number: String) {
    /** Normalized once per load, not on every keystroke. */
    val key = normalize(name)
}

data class PhoneRow(val number: String, val primary: Boolean, val mobile: Boolean)

/** U3: the primary number, else the first mobile, else the first. */
fun pickNumber(rows: List<PhoneRow>): String =
    (rows.firstOrNull { it.primary } ?: rows.firstOrNull { it.mobile } ?: rows.first()).number

/** U3: same normalization and word prefix as apps (SPEC 5.4), alphabetical, at most [max]. */
fun searchContacts(query: String, contacts: List<Contact>, max: Int = MAX_CONTACTS): List<Contact> {
    val q = normalize(query.trim())
    if (q.isEmpty()) return emptyList()
    return contacts
        .filter { c -> c.key.split(' ').any { it.startsWith(q) } }
        .sortedBy { it.key }
        .take(max)
}

/** Loads once READ_CONTACTS is granted ([start] from onResume), then refreshes on a ContentObserver; never polls. */
class ContactsSource(private val context: Context, private val scope: CoroutineScope) {
    private val _contacts = MutableStateFlow(emptyList<Contact>())
    val contacts: StateFlow<List<Contact>> = _contacts
    private var started = false
    private val observer = object : ContentObserver(null) {
        override fun onChange(selfChange: Boolean) = reload()
    }

    fun start() {
        if (started || context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return
        started = true
        context.contentResolver.registerContentObserver(SystemContacts.CONTENT_URI, true, observer)
        reload()
    }

    private val loading = Mutex() // a sync burst fires many changes: reloads finish in order

    private fun reload() {
        scope.launch(Dispatchers.IO) {
            loading.withLock { runCatching { load() }.onSuccess { _contacts.value = it } } // provider errors keep the old list
        }
    }

    private fun load(): List<Contact> {
        val byContact = linkedMapOf<Long, Pair<String, MutableList<PhoneRow>>>()
        context.contentResolver.query(
            Phone.CONTENT_URI,
            arrayOf(Phone.CONTACT_ID, Phone.DISPLAY_NAME_PRIMARY, Phone.NUMBER, Phone.IS_PRIMARY, Phone.TYPE),
            null, null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(1) ?: continue
                val number = c.getString(2) ?: continue
                byContact.getOrPut(c.getLong(0)) { name to mutableListOf() }.second +=
                    PhoneRow(number, primary = c.getInt(3) != 0, mobile = c.getInt(4) == Phone.TYPE_MOBILE)
            }
        }
        return byContact.values.map { (name, rows) -> Contact(name, pickNumber(rows)) }
    }
}
