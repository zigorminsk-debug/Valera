package com.valera.skills

import android.content.Context
import com.valera.core.LlmManager
import com.valera.device.DeviceController

/** Holds all available skills and picks the first one that matches a command. */
class SkillRegistry(context: Context, llm: LlmManager) {
    private val device = DeviceController(context)
    private val skills: List<Skill> = listOf(
        GitHubSkill(),
        CallSkill(device),
        SmsSkill(device),
        FlashlightSkill(device),
        WifiSkill(device),
        BluetoothSkill(device),
        VolumeSkill(device),
        AlarmSkill(device),
        TimerSkill(device),
        OpenUrlSkill(device),
        OpenAppSkill(device),
        AccessibilitySkill(device),
        WebSearchSkill(llm)
    )

    fun match(text: String): Skill? = skills.firstOrNull { it.canHandle(text) }
}
