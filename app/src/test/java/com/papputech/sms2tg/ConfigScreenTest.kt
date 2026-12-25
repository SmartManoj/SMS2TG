package com.papputech.sms2tg

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast
import org.junit.Rule as JUnitRule

/** Runs the settings screen on the JVM, with real SharedPreferences. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ConfigScreenTest {
    @get:JUnitRule
    val compose = createComposeRule()

    private val prefs: SharedPreferences
        get() = RuntimeEnvironment.getApplication().getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val netflix = Rule("Netflix OTP", """Netflix:.*\bcode\b""", "-1002")
    private val bank = Rule("Bank", "debited", "-1003")

    private fun click(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

    private fun type(label: String, text: String) =
        compose.onNodeWithText(label).performScrollTo().performTextInput(text)

    @Test
    fun addRule_saveStoresIt() {
        compose.setContent { ConfigScreen() }
        type("Bot Token", "123:abc")
        type("Chat ID", "-1001")
        type("Regex Filter (optional)", "otp|code")
        click("Add Rule")
        type("Rule Name (optional)", " Netflix OTP ")
        type("Rule Regex", netflix.regex)
        type("Rule Chat ID", " -1002 ")
        click("Save")

        assertEquals("Saved!", ShadowToast.getTextOfLatestToast())
        assertEquals("123:abc", prefs.getString("bot_token", null))
        assertEquals("-1001", prefs.getString("chat_id", null))
        assertEquals("otp|code", prefs.getString("regex", null))
        assertEquals(listOf(netflix), loadRules(prefs))
    }

    @Test
    fun savedRules_areShownAndSaveKeepsThem() {
        prefs.edit()
            .putString("bot_token", "123:abc")
            .putString("chat_id", "-1001")
            .putString("regex", "otp|code")
            .putRules(listOf(netflix, bank))
            .commit()
        compose.setContent { ConfigScreen() }

        for (text in listOf("123:abc", "-1001", "otp|code", "Rule 1", "Rule 2")) {
            compose.onNodeWithText(text).assertExists()
        }
        for (rule in listOf(netflix, bank)) {
            compose.onNodeWithText(rule.name).assertExists()
            compose.onNodeWithText(rule.regex).assertExists()
            compose.onNodeWithText(rule.chatId).assertExists()
        }
        click("Save")

        assertEquals("123:abc", prefs.getString("bot_token", null))
        assertEquals("-1001", prefs.getString("chat_id", null))
        assertEquals("otp|code", prefs.getString("regex", null))
        assertEquals(listOf(netflix, bank), loadRules(prefs))
    }

    @Test
    fun removeRule_saveDropsIt() {
        prefs.edit().putRules(listOf(netflix, bank)).commit()
        compose.setContent { ConfigScreen() }

        compose.onAllNodesWithText("Remove")[0].performScrollTo().performClick()
        compose.onAllNodesWithText("Remove").assertCountEquals(1)
        compose.onNodeWithText(netflix.regex).assertDoesNotExist()
        click("Save")

        assertEquals(listOf(bank), loadRules(prefs))
    }

    @Test
    fun badRule_saveShowsTheErrorAndStoresNothing() {
        compose.setContent { ConfigScreen() }
        type("Chat ID", "-1001")
        click("Add Rule")
        type("Rule Regex", "(")
        type("Rule Chat ID", "-1002")
        click("Save")

        assertEquals("Rule 1: the regex has a syntax error.", ShadowToast.getTextOfLatestToast())
        assertFalse(prefs.contains("chat_id"))
        assertFalse(prefs.contains("rules"))
    }
}
