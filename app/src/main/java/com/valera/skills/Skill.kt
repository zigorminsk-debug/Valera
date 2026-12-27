package com.valera.skills

/** A capability the assistant can trigger from a voice command. */
interface Skill {
    val name: String
    fun canHandle(text: String): Boolean
    suspend fun execute(text: String): String
}
