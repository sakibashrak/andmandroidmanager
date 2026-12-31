package com.example.admandroidmanager.data

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Asset listing the tones bundled with the phone app; keep it the same as the phone app's warning_tones.json. */
private const val WARNING_TONES_ASSET = "warning_tones.json"

/** What the phone plays when a lock names no tone, so the one selected at first. "biohazard-alarm.mp3". */
const val DEFAULT_TONE_CODE = "9Oda6twU"

/** A sound the phone can play while locked: its file [name], and the [code] a LOCK sends to pick it. */
@Serializable
data class WarningTone(val name: String, val code: String) {
    /** "civil-defense-siren.mp3" reads "Civil defense siren". */
    val label: String get() = name.substringBeforeLast('.').replace('-', ' ').replaceFirstChar { it.uppercase() }
}

fun parseWarningTones(json: String): List<WarningTone> = Json.decodeFromString(json)

fun Context.loadWarningTones(): List<WarningTone> =
    parseWarningTones(assets.open(WARNING_TONES_ASSET).bufferedReader().use { it.readText() })
