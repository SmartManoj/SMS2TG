package com.papputech.sms2tg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RulesTest {
    private val main = "-1001"
    private val netflix = "-1002"
    private val mainRegex = "otp|code"
    private val rules = listOf(Rule("Netflix OTP", """Netflix:.*\bcode\b""", netflix))

    private fun chats(message: String, mainRegex: String = this.mainRegex, rules: List<Rule> = this.rules) =
        chatsFor(message, main, mainRegex, rules).toList()

    @Test
    fun netflixCode_goesToMainChatAndRuleChat() {
        val sms = "SMS from 57575711: Netflix: 1234 is your temporary sign-in code. " +
            "Please don't share this code outside your household."
        assertEquals(listOf(main, netflix), chats(sms))
    }

    @Test
    fun netflixAccessCodeLink_goesToRuleChat() {
        val sms = "SMS from 56161878: From Netflix: Hi. Your account is requesting a temporary " +
            "access code. Please visit: m.netflix.com/abc"
        assertEquals(listOf(main, netflix), chats(sms))
    }

    @Test
    fun otherCode_goesToMainChatOnly() {
        assertEquals(listOf(main), chats("SMS from AX-BANK: 123456 is your OTP code"))
    }

    @Test
    fun netflixWithoutCode_doesNotGoToRuleChat() {
        val household = "SMS from 56161878: Netflix: Did you ask to update the Netflix household " +
            "for your account? Tap to confirm this was you: m.netflix.com/abc"
        val bankDebit = "SMS from JD-BANK-S: Dear Customer, Your account has been successfully " +
            "debited with Rs. 649.00 on 03-Dec-26 towards Netflix UPI AutoPay, abc@upi"
        assertEquals(emptyList<String>(), chats(household))
        assertEquals(emptyList<String>(), chats(bankDebit))
    }

    @Test
    fun ruleMatches_whenMainRegexDoesNot() {
        val rules = listOf(Rule("Bank", "debited", "-1003"))
        assertEquals(listOf("-1003"), chats("SMS from JD-BANK-S: Rs. 649.00 debited", rules = rules))
    }

    @Test
    fun emptyMainRegex_sendsAllToMainChat() {
        assertEquals(listOf(main), chats("SMS from 123: hello", mainRegex = ""))
    }

    @Test
    fun regexIgnoresCase() {
        assertEquals(listOf(main, netflix), chats("SMS from 57575711: NETFLIX: 1234 IS YOUR CODE"))
    }

    @Test
    fun sameChatInTwoRules_getsOneMessage() {
        val rules = listOf(Rule("A", "code", main), Rule("B", "sign-in", netflix), Rule("C", "1234", netflix))
        assertEquals(listOf(main, netflix), chats("SMS from 57575711: Netflix: 1234 is your sign-in code", rules = rules))
    }

    @Test
    fun incompleteRule_matchesNothing() {
        val rules = listOf(Rule("No regex", "", netflix), Rule("No chat", "code", ""))
        assertEquals(listOf(main), chats("SMS from 123: your code is 1", rules = rules))
    }

    @Test
    fun badRegex_matchesNothingAndIsReported() {
        val bad = mutableListOf<String>()
        val rules = listOf(Rule("Bad", "(", netflix), Rule("Good", "code", "-1003"))
        val chats = chatsFor("SMS from 123: your code is 1", main, "[", rules) { bad += it }
        assertEquals(listOf("-1003"), chats.toList())
        assertEquals(listOf("[", "("), bad)
    }

    @Test
    fun noMainChat_rulesStillSend() {
        val chats = chatsFor("SMS from 57575711: Netflix: 1 is your code", "", mainRegex, rules)
        assertEquals(listOf(netflix), chats.toList())
    }

    @Test
    fun settingsError_acceptsGoodSettings() {
        assertNull(settingsError("", emptyList()))
        assertNull(settingsError(mainRegex, rules))
    }

    @Test
    fun settingsError_namesTheBadField() {
        assertEquals("The regex filter has a syntax error.", settingsError("[", rules))
        assertEquals("Rule 1: enter a regex.", settingsError("", listOf(Rule("", "", netflix))))
        assertEquals("Rule 2: the regex has a syntax error.", settingsError("", rules + Rule("", "(", netflix)))
        assertEquals("Rule 1: enter a chat ID.", settingsError("", listOf(Rule("", "code", " "))))
    }
}
