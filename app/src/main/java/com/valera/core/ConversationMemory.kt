package com.valera.core

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File

/** Persists the recent conversation so the assistant "remembers" context. */
class ConversationMemory(private val context: Context) {
    private val file = File(context.filesDir, "conversation.json")
    private val gson = Gson()
    private val maxTurns = 20

    fun getHistory(): List<ChatMessage> {
        if (!file.exists()) return emptyList()
        return try {
            val type = object : TypeToken<List<ChatMessage>>() {}.type
            gson.fromJson<List<ChatMessage>>(file.readText(), type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addTurn(user: String, model: String) {
        val list = getHistory().toMutableList()
        list.add(ChatMessage(Role.USER, user))
        list.add(ChatMessage(Role.MODEL, model))
        while (list.size > maxTurns * 2) list.removeAt(0)
        try {
            file.writeText(gson.toJson(list))
        } catch (_: Exception) {
        }
    }

    fun clear() {
        if (file.exists()) file.delete()
    }
}
