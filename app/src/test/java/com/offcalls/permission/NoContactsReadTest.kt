package com.offcalls.permission

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * READ_CONTACTS is held only so Telecom screens calls from saved contacts (see [Permissions]); the
 * app must never read 系统通讯录 (PRD §1 / §6.4). Guard: no main source touches the contacts provider.
 */
class NoContactsReadTest {

    private val forbidden = listOf("ContactsContract", "content://com.android.contacts", "PhoneLookup")

    @Test
    fun `no source reads the system contacts provider`() {
        val root = File("src/main/java")
        assertTrue("run from the app module dir", root.isDirectory)
        val hits = root.walk().filter { it.extension in setOf("kt", "java") }.flatMap { f ->
            f.readLines().mapIndexedNotNull { i, line ->
                forbidden.firstOrNull { it in line }?.let { "${f.path}:${i + 1}: $it" }
            }
        }.toList()
        assertTrue("contacts provider access found:\n" + hits.joinToString("\n"), hits.isEmpty())
    }
}
