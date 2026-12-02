package com.georgedsouza.detour.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AddressBarTest {

    @Test
    fun `the domain is read from the forms browsers show in the address bar`() {
        assertEquals("facebook.com", AddressBar.domainOf("facebook.com"))
        assertEquals("m.youtube.com", AddressBar.domainOf("https://m.youtube.com/watch?v=abc"))
        assertEquals("news.ycombinator.com", AddressBar.domainOf("News.YCombinator.com/item?id=1"))
    }

    @Test
    fun `search terms and other non-URLs give no domain`() {
        assertNull(AddressBar.domainOf("facebook login"))
        assertNull(AddressBar.domainOf("youtube"))
        assertNull(AddressBar.domainOf(""))
    }
}
