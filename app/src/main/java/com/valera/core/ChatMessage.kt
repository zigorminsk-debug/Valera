package com.valera.core

enum class Role { USER, MODEL, SYSTEM }

data class ChatMessage(val role: Role, val text: String)
