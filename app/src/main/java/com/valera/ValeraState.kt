package com.valera

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Simple observable state shared between the assistant service and the UI. */
object ValeraState {
    private val _status = MutableStateFlow("Остановлен")
    val status = _status.asStateFlow()

    private val _log = MutableStateFlow("")
    val log = _log.asStateFlow()

    fun setStatus(s: String) {
        _status.value = s
    }

    fun log(s: String) {
        val ts = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        _log.value = "[$ts] $s\n" + _log.value
    }
}
