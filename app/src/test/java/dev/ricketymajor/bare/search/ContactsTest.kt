package dev.ricketymajor.bare.search

import org.junit.Assert.assertEquals
import org.junit.Test

class ContactsTest {
    private val mama = Contact("Mamá", "+56911111111")
    private val manuel = Contact("Manuel Pérez", "+56922222222")
    private val pedro = Contact("Pedro Martínez", "+56933333333")
    private val marta = Contact("Marta", "+56944444444")
    private val all = listOf(pedro, marta, manuel, mama)

    @Test
    fun wordPrefixWithoutAccentsAlphabeticalMaxThree() {
        assertEquals(listOf(mama, manuel, marta), searchContacts("ma", all)) // "pedro martinez" also matches, 4th alphabetically
        assertEquals(listOf(pedro), searchContacts("martin", all))            // second word
        assertEquals(listOf(mama), searchContacts("mama", all))               // accent-insensitive
        assertEquals(emptyList<Contact>(), searchContacts("", all))
        assertEquals(emptyList<Contact>(), searchContacts("xyz", all))
    }

    @Test
    fun primaryThenMobileThenFirst() {
        assertEquals("2", pickNumber(listOf(PhoneRow("1", false, true), PhoneRow("2", true, false))))
        assertEquals("2", pickNumber(listOf(PhoneRow("1", false, false), PhoneRow("2", false, true))))
        assertEquals("1", pickNumber(listOf(PhoneRow("1", false, false), PhoneRow("2", false, false))))
    }
}
