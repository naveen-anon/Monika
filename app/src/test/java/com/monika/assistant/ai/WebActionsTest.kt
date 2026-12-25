package com.monika.assistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebActionsTest {

    @Test
    fun searchUrlEncodesSpacesAndAmpersand() {
        assertEquals(
            "https://www.google.com/search?q=a+b+%26+c",
            WebActions.searchUrl("a b & c")
        )
    }

    @Test
    fun storeUrlUsesKnownTemplate() {
        assertEquals(
            "https://www.amazon.in/s?k=usb+cable",
            WebActions.storeSearchUrl("amazon", "usb cable")
        )
    }

    @Test
    fun unknownStoreReturnsNull() {
        assertNull(WebActions.storeSearchUrl("ebay", "phone"))
    }

    @Test
    fun onlyHttpsIsAccepted() {
        assertTrue(WebActions.isHttpsUrl("https://example.com"))
        assertFalse(WebActions.isHttpsUrl("http://example.com"))
        assertFalse(WebActions.isHttpsUrl("file:///etc/passwd"))
        assertFalse(WebActions.isHttpsUrl("intent://x#Intent;end"))
        assertFalse(WebActions.isHttpsUrl("javascript:alert(1)"))
        assertFalse(WebActions.isHttpsUrl("https://"))
    }

    @Test
    fun apkUrlMustEndWithApk() {
        assertTrue(WebActions.isApkUrl("https://x.com/y.apk"))
        assertTrue(WebActions.isApkUrl("https://x.com/y.apk?download=1"))
        assertFalse(WebActions.isApkUrl("https://x.com/y.zip"))
        assertFalse(WebActions.isApkUrl("http://x.com/y.apk"))
    }

    @Test
    fun packageNameValidation() {
        assertTrue(WebActions.isValidPackageName("com.whatsapp"))
        assertFalse(WebActions.isValidPackageName("com.whatsapp; rm"))
        assertFalse(WebActions.isValidPackageName(""))
        assertFalse(WebActions.isValidPackageName("whatsapp"))
    }

    @Test
    fun sha256OfAbc() {
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            WebActions.sha256Hex("abc".toByteArray())
        )
    }
}
