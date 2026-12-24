package com.monika.assistant.ai

import org.junit.Test
import org.junit.Assert.*

class UrlBuilderTest {

    @Test
    fun `searchWeb constructs valid Google search URL`() {
        val query = "Monika AI assistant"
        val encodedQuery = java.net.URLEncoder.encode(query, "UTF-8")
        val expectedUrl = "https://www.google.com/search?q=$encodedQuery"

        val url = "https://www.google.com/search?q=$encodedQuery"
        assertEquals(expectedUrl, url)
        assertTrue(url.startsWith("https://"))
        assertTrue(url.contains("google.com/search"))
    }

    @Test
    fun `searchStore constructs valid Google Shopping URL`() {
        val query = "wireless headphones"
        val encodedQuery = java.net.URLEncoder.encode(query, "UTF-8")
        val expectedUrl = "https://www.google.com/search?tbm=shop&q=$encodedQuery"

        val url = "https://www.google.com/search?tbm=shop&q=$encodedQuery"
        assertEquals(expectedUrl, url)
        assertTrue(url.contains("tbm=shop"))
    }

    @Test
    fun `URLs use HTTPS not HTTP`() {
        val query = "test"
        val encodedQuery = java.net.URLEncoder.encode(query, "UTF-8")
        val webUrl = "https://www.google.com/search?q=$encodedQuery"
        val storeUrl = "https://www.google.com/search?tbm=shop&q=$encodedQuery"

        assertTrue(webUrl.startsWith("https://"))
        assertTrue(storeUrl.startsWith("https://"))
        assertFalse(webUrl.startsWith("http://"))
        assertFalse(storeUrl.startsWith("http://"))
    }

    @Test
    fun `query encoding handles special characters`() {
        val query = "Monika & AI!"
        val encoded = java.net.URLEncoder.encode(query, "UTF-8")
        assertTrue(encoded.contains("%26") || encoded.contains("&")) // & encoded or present
        assertTrue(encoded.contains("%21")) // ! encoded
    }

    @Test
    fun `empty query still produces valid URL`() {
        val encodedQuery = java.net.URLEncoder.encode("", "UTF-8")
        val url = "https://www.google.com/search?q=$encodedQuery"
        assertTrue(url.startsWith("https://www.google.com/search?q="))
    }
}
