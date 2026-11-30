package com.faithbridge.v2.core

import com.faithbridge.v2.core.config.BackendUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackendUrlTest {

    @Test
    fun acceptsSecureUrls() {
        assertTrue(BackendUrl.isValid("https://api.example.com"))
        assertTrue(BackendUrl.isValid("wss://api.example.com/v1"))
    }

    @Test
    fun cleartextOnlyForLocalServers() {
        assertTrue(BackendUrl.isValid("http://10.0.2.2:8080"))
        assertTrue(BackendUrl.isValid("ws://localhost:8080"))
        assertFalse(BackendUrl.isValid("http://api.example.com"))
    }

    @Test
    fun rejectsEmptyAndMalformed() {
        assertFalse(BackendUrl.isValid(""))
        assertFalse(BackendUrl.isValid("api.example.com"))
        assertFalse(BackendUrl.isValid("ftp://api.example.com"))
        assertFalse(BackendUrl.isValid("https://exa mple.com"))
    }

    @Test
    fun convertsBetweenHttpAndWebSocketBases() {
        assertEquals("wss://api.example.com", BackendUrl.webSocketBase("https://API.example.com/"))
        assertEquals("https://api.example.com/base", BackendUrl.httpBase("wss://api.example.com/base/"))
        assertEquals("ws://10.0.2.2:8080", BackendUrl.webSocketBase("http://10.0.2.2:8080"))
        assertNull(BackendUrl.webSocketBase("http://api.example.com"))
    }
}
