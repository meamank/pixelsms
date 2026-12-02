package com.meamank.pixelsms.data.contacts

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * Address-book matching rules. The inbox receives numbers in whatever format
 * the carrier used, so formatting must not decide whether a name is shown.
 */
class ContactKeysTest {
    @Test
    fun `punctuation and spaces are ignored`() {
        assertThat(ContactKeys.digitsOf("+91 98765-43210")).isEqualTo("919876543210")
        assertThat(ContactKeys.digitsOf("(987) 654.3210")).isEqualTo("9876543210")
    }

    @Test
    fun `short codes and sender ids are not contacts`() {
        assertThat(ContactKeys.digitsOf("57575")).isNull()
        assertThat(ContactKeys.digitsOf("12345")).isNull()
        assertThat(ContactKeys.digitsOf("VM-HDFCBK")).isNull()
        assertThat(ContactKeys.digitsOf("AX-AMAZON")).isNull()
        assertThat(ContactKeys.digitsOf(null)).isNull()
    }

    @Test
    fun `country code on the contact matches a national number from SMS`() {
        val contactKeys = ContactKeys.indexKeys("+91 98765 43210")
        val senderKeys = ContactKeys.lookupKeys("9876543210")
        assertThat(contactKeys).containsAnyIn(senderKeys)
    }

    @Test
    fun `country code on the sender matches a national number in contacts`() {
        val contactKeys = ContactKeys.indexKeys("9876543210")
        val senderKeys = ContactKeys.lookupKeys("+91 98765 43210")
        assertThat(contactKeys).containsAnyIn(senderKeys)
    }

    @Test
    fun `trunk prefix still matches the ten digit national number`() {
        val contactKeys = ContactKeys.indexKeys("098765 43210")
        val senderKeys = ContactKeys.lookupKeys("+91 98765 43210")
        assertThat(contactKeys).containsAnyIn(senderKeys)
    }

    @Test
    fun `different numbers do not collide`() {
        val contactKeys = ContactKeys.indexKeys("+91 98765 43210")
        val senderKeys = ContactKeys.lookupKeys("+91 98765 43211")
        assertThat(contactKeys).containsNoneIn(senderKeys)
    }
}
