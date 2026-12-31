package com.example.admandroidmanager.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class WarningTonesTest {
    private val tones = parseWarningTones(File("src/main/assets/warning_tones.json").readText())

    @Test
    fun `every bundled tone has its own code, in the format the server accepts`() {
        assertTrue(tones.isNotEmpty())
        assertEquals(tones.size, tones.map { it.code }.toSet().size)
        assertTrue(tones.all { Regex("[A-Za-z0-9]{8}").matches(it.code) })
    }

    @Test
    fun `the default tone is in the list`() {
        assertEquals("Biohazard alarm", tones.single { it.code == DEFAULT_TONE_CODE }.label)
    }
}
