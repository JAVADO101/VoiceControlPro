package com.example.voicecontrolpro

object VoiceCommandParser {

    enum class Action {
        START_AUDIO, STOP_AUDIO,
        START_VIDEO, STOP_VIDEO,
        START_SCREEN, STOP_SCREEN, TAKE_SCREENSHOT,
        START_CALL_RECORD,
        NONE
    }

    private val startAudioCmds = listOf("صدا ضبط", "صدا ظبط", "صدا بگیر", "یک", "سبز")
    private val stopAudioCmds = listOf("ضبط صدا قطع", "ظبط صدا قطع", "صدا نگیر", "دو", "سفید")

    private val startVideoCmds = listOf("فیلم بگیر", "سه", "سیاه", "باشه")
    private val stopVideoCmds = listOf("فیلم نگیر", "چهار", "زرد", "برو")

    private val startScreenCmds = listOf("فیلم از صفحه بگیر", "پنج", "صفحه", "قرمز")
    private val stopScreenCmds = listOf("فیلم از صفحه قطع", "هفت", "مشکی", "صفحه قطع")
    private val screenshotCmds = listOf("اسکرین شات", "عکس از صفحه", "اسکرین")

    private val startCallCmds = listOf("ضبط کن", "ظبط کن", "شروع", "پنجاه", "هفتاد", "هشتاد")

    fun parse(text: String, activeFeature: Int): Action {
        val cleanText = text.trim()

        return when (activeFeature) {
            1 -> when {
                stopAudioCmds.any { cleanText.contains(it) } -> Action.STOP_AUDIO
                startAudioCmds.any { cleanText.contains(it) } -> Action.START_AUDIO
                else -> Action.NONE
            }
            2 -> when {
                stopVideoCmds.any { cleanText.contains(it) } -> Action.STOP_VIDEO
                startVideoCmds.any { cleanText.contains(it) } -> Action.START_VIDEO
                else -> Action.NONE
            }
            3 -> when {
                stopScreenCmds.any { cleanText.contains(it) } -> Action.STOP_SCREEN
                screenshotCmds.any { cleanText.contains(it) } -> Action.TAKE_SCREENSHOT
                startScreenCmds.any { cleanText.contains(it) } -> Action.START_SCREEN
                else -> Action.NONE
            }
            4 -> when {
                startCallCmds.any { cleanText.contains(it) } -> Action.START_CALL_RECORD
                else -> Action.NONE
            }
            else -> Action.NONE
        }
    }
}
