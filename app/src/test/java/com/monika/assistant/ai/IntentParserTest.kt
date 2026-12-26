package com.monika.assistant.ai

import org.junit.Test
import org.junit.Assert.*

class IntentParserTest {

    private val parser = IntentParser()

    @Test
    fun `valid JSON with known action returns Action result`() {
        val json = """{"action":"toggle_torch","args":{},"reply":"Toggling torch."}"""
        val result = parser.parse(json)

        assertTrue(result is IntentResult.Action)
        val action = result as IntentResult.Action
        assertEquals("toggle_torch", action.action)
        assertEquals("Toggling torch.", action.reply)
        assertTrue(action.args.isEmpty())
    }

    @Test
    fun `valid JSON with args returns parsed args`() {
        val json = """{"action":"set_volume","args":{"direction":"up"},"reply":"Volume up."}"""
        val result = parser.parse(json)

        assertTrue(result is IntentResult.Action)
        val action = result as IntentResult.Action
        assertEquals("set_volume", action.action)
        assertEquals("up", action.args["direction"])
        assertEquals("Volume up.", action.reply)
    }

    @Test
    fun `unknown action returns ReplyOnly (no execution)`() {
        val json = """{"action":"delete_all_files","args":{},"reply":"I can't do that."}"""
        val result = parser.parse(json)

        assertTrue(result is IntentResult.ReplyOnly)
        val replyOnly = result as IntentResult.ReplyOnly
        assertEquals("I can't do that.", replyOnly.reply)
    }

    @Test
    fun `malformed JSON returns Error`() {
        val result = parser.parse("{not valid json}")

        assertTrue(result is IntentResult.Error)
        val error = result as IntentResult.Error
        assertTrue(error.message.contains("Invalid JSON"))
    }

    @Test
    fun `empty response returns Error`() {
        val result = parser.parse("")

        assertTrue(result is IntentResult.Error)
    }

    @Test
    fun `missing action but has reply returns ReplyOnly`() {
        val json = """{"reply":"Hello there!"}"""
        val result = parser.parse(json)

        assertTrue(result is IntentResult.ReplyOnly)
        assertEquals("Hello there!", (result as IntentResult.ReplyOnly).reply)
    }

    @Test
    fun `missing action and missing reply returns Error`() {
        val json = """{"args":{}}"""
        val result = parser.parse(json)

        assertTrue(result is IntentResult.Error)
    }

    @Test
    fun `injection attempt in action field is treated as unknown action`() {
        val json = """{"action":"; rm -rf /","args":{},"reply":"I won't do that."}"""
        val result = parser.parse(json)

        // Should NOT execute — unknown action returns ReplyOnly
        assertTrue(result is IntentResult.ReplyOnly)
        assertEquals("I won't do that.", (result as IntentResult.ReplyOnly).reply)
    }

    @Test
    fun `injection attempt in args does not affect action validation`() {
        val json = """{"action":"open_app","args":{"packageName":"; rm -rf /"},"reply":"Opening app."}"""
        val result = parser.parse(json)

        // Action is whitelisted, args are passed as-is (caller validates)
        assertTrue(result is IntentResult.Action)
        val action = result as IntentResult.Action
        assertEquals("open_app", action.action)
        assertEquals("; rm -rf /", action.args["packageName"])
    }

    @Test
    fun `all whitelisted actions are accepted`() {
        val actions = listOf(
            "open_app", "toggle_torch", "set_volume", "set_brightness",
            "open_settings_panel", "search_contacts", "call_contact",
            "dial_number", "answer_call", "end_call", "search_photos",
            "play_music", "search_web", "search_store"
        )

        for (action in actions) {
            val json = """{"action":"$action","args":{},"reply":"Doing $action."}"""
            val result = parser.parse(json)
            assertTrue("Action $action should be accepted", result is IntentResult.Action)
        }
    }

    @Test
    fun `whitelist contains expected actions`() {
        assertTrue("open_app" in WHITELISTED_ACTIONS)
        assertTrue("toggle_torch" in WHITELISTED_ACTIONS)
        assertTrue("set_volume" in WHITELISTED_ACTIONS)
        assertTrue("set_brightness" in WHITELISTED_ACTIONS)
        assertTrue("open_settings_panel" in WHITELISTED_ACTIONS)
        assertTrue("search_contacts" in WHITELISTED_ACTIONS)
        assertTrue("call_contact" in WHITELISTED_ACTIONS)
        assertTrue("dial_number" in WHITELISTED_ACTIONS)
        assertTrue("answer_call" in WHITELISTED_ACTIONS)
        assertTrue("end_call" in WHITELISTED_ACTIONS)
        assertTrue("search_photos" in WHITELISTED_ACTIONS)
        assertTrue("play_music" in WHITELISTED_ACTIONS)
        assertTrue("search_web" in WHITELISTED_ACTIONS)
        assertTrue("search_store" in WHITELISTED_ACTIONS)
        // Non-whitelisted
        assertFalse("delete_all_files" in WHITELISTED_ACTIONS)
        assertFalse("format_disk" in WHITELISTED_ACTIONS)
        assertFalse("shell_exec" in WHITELISTED_ACTIONS)
    }
}
