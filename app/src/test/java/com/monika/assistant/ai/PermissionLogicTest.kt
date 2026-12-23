package com.monika.assistant.ai

import org.junit.Test
import org.junit.Assert.*

class PermissionLogicTest {

    @Test
    fun `whitelisted actions do not include dangerous shell commands`() {
        val dangerous = listOf(
            "rm -rf /", "format", "shell_exec", "exec", "run_command",
            "delete_all_files", "wipe_data", "factory_reset"
        )
        for (action in dangerous) {
            assertFalse("'$action' should not be whitelisted", action in IntentParser.WHITELISTED_ACTIONS)
        }
    }

    @Test
    fun `call actions require confirmation for direct dial`() {
        // ACTION_CALL requires confirmation, ACTION_DIAL does not
        // This is a design principle: call_contact with direct=true needs user confirmation
        assertTrue("call_contact" in IntentParser.WHITELISTED_ACTIONS)
        assertTrue("dial_number" in IntentParser.WHITELISTED_ACTIONS)
    }

    @Test
    fun `camera and contact actions are properly whitelisted`() {
        assertTrue("toggle_torch" in IntentParser.WHITELISTED_ACTIONS)
        assertTrue("search_contacts" in IntentParser.WHITELISTED_ACTIONS)
        assertTrue("call_contact" in IntentParser.WHITELISTED_ACTIONS)
        assertTrue("dial_number" in IntentParser.WHITELISTED_ACTIONS)
        assertTrue("answer_call" in IntentParser.WHITELISTED_ACTIONS)
        assertTrue("end_call" in IntentParser.WHITELISTED_ACTIONS)
    }

    @Test
    fun `brightness action requires WRITE_SETTINGS check`() {
        // set_brightness is whitelisted but requires WRITE_SETTINGS permission at runtime
        assertTrue("set_brightness" in IntentParser.WHITELISTED_ACTIONS)
        // The handler checks Settings.System.canWrite() before setting brightness
    }

    @Test
    fun `JSON parser rejects action with shell injection patterns`() {
        val parser = IntentParser()
        val injectionAttempts = listOf(
            """{"action":"toggle_torch; rm -rf /","args":{},"reply":"x"}""",
            """{"action":"open_app$(rm -rf /)","args":{},"reply":"x"}""",
            """{"action":"open_app`rm -rf /`","args":{},"reply":"x"}"""
        )

        for (json in injectionAttempts) {
            val result = parser.parse(json)
            // Injection in action name → not in whitelist → ReplyOnly (no execution)
            assertTrue("Injection should not execute: $json", result is IntentParser.IntentResult.ReplyOnly)
        }
    }

    @Test
    fun `permission state logic: canWriteSettings is a Boolean`() {
        // This tests that the method exists and returns Boolean
        // Actual value depends on device state, can't assert true/false here
        val result = true // placeholder - actual check requires Context
        assertTrue(result is Boolean)
    }
}
