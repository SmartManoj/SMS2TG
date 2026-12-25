package com.papputech.sms2tg

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.util.regex.PatternSyntaxException

/** An SMS that matches [regex] also goes to the Telegram chat [chatId]. [name] is only a label. */
data class Rule(val name: String, val regex: String, val chatId: String)

private const val KEY_RULES = "rules"

/** Reads the saved rules. They are one JSON array in the "rules" preference. */
fun loadRules(prefs: SharedPreferences): List<Rule> {
    val json = prefs.getString(KEY_RULES, null) ?: return emptyList()
    return try {
        val array = JSONArray(json)
        List(array.length()) { i ->
            val rule = array.getJSONObject(i)
            Rule(rule.optString("name"), rule.optString("regex"), rule.optString("chat_id"))
        }
    } catch (e: JSONException) {
        emptyList()
    }
}

fun SharedPreferences.Editor.putRules(rules: List<Rule>): SharedPreferences.Editor {
    val array = JSONArray()
    for (rule in rules) {
        array.put(
            JSONObject()
                .put("name", rule.name)
                .put("regex", rule.regex)
                .put("chat_id", rule.chatId)
        )
    }
    return putString(KEY_RULES, array.toString())
}

/**
 * The chats that must get [message], each one time: the main chat if the main regex is empty or
 * matches, then the chat of each rule that matches. A rule does not stop the main chat.
 *
 * A regex with bad syntax matches nothing, and [onBadRegex] gets it.
 */
fun chatsFor(
    message: String,
    mainChatId: String,
    mainRegex: String,
    rules: List<Rule>,
    onBadRegex: (String) -> Unit = {},
): Set<String> {
    fun matches(regex: String): Boolean =
        try {
            message.contains(regex.toRegex(RegexOption.IGNORE_CASE))
        } catch (e: PatternSyntaxException) {
            onBadRegex(regex)
            false
        }

    val chats = LinkedHashSet<String>()
    if (mainChatId.isNotEmpty() && (mainRegex.isEmpty() || matches(mainRegex))) chats += mainChatId
    for (rule in rules) {
        // A rule with an empty regex is not complete. It must not send every SMS to its chat.
        if (rule.chatId.isNotEmpty() && rule.regex.isNotEmpty() && matches(rule.regex)) {
            chats += rule.chatId
        }
    }
    return chats
}

/** Why Save must refuse these settings, or null if they are good. */
fun settingsError(mainRegex: String, rules: List<Rule>): String? {
    if (!isValidRegex(mainRegex)) return "The regex filter has a syntax error."
    rules.forEachIndexed { i, rule ->
        val label = "Rule ${i + 1}"
        if (rule.regex.isEmpty()) return "$label: enter a regex."
        if (!isValidRegex(rule.regex)) return "$label: the regex has a syntax error."
        if (rule.chatId.isBlank()) return "$label: enter a chat ID."
    }
    return null
}

private fun isValidRegex(regex: String): Boolean =
    try {
        regex.toRegex()
        true
    } catch (e: PatternSyntaxException) {
        false
    }
