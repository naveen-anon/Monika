package com.monika.assistant.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApkRulesTest {

    @Test
    fun fileNameKeepsApkAndReplacesSpaces() {
        assertEquals("my_app.apk", ApkRules.fileNameFor("https://x.com/dl/my app.apk"))
    }

    @Test
    fun fileNameDropsQueryString() {
        assertEquals("app.apk", ApkRules.fileNameFor("https://x.com/app.apk?token=1"))
    }

    @Test
    fun fileNameRejectsNonApkAndHiddenNames() {
        assertNull(ApkRules.fileNameFor("https://x.com/app.zip"))
        assertNull(ApkRules.fileNameFor("http://x.com/app.apk"))
        assertNull(ApkRules.fileNameFor("https://x.com/.apk"))
    }

    @Test
    fun sha256FormatCheck() {
        assertTrue(ApkRules.isSha256Hex("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"))
        assertFalse(ApkRules.isSha256Hex("abc"))
        assertFalse(ApkRules.isSha256Hex("g" + "a".repeat(63)))
    }

    @Test
    fun hostIsShownWithoutPath() {
        assertEquals("x.com", ApkRules.hostOf("https://x.com/dl/app.apk?x=1"))
    }
}
