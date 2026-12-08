package com.scd.android

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.zip.ZipFile

/** Модуль Rich Presence теперь лежит в APK: один архив на ABI в app/src/discord/assets/discord. */
class PresenceFilesTest {
    @get:Rule val temp = TemporaryFolder()
    private val root = listOf(File("."), File("..")).first { it.resolve("app/src/discord/assets/discord").isDirectory }
    private val assets = root.resolve("app/src/discord/assets/discord")
    private val catalog = Json.decodeFromString<PresenceCatalog>(root.resolve("app/src/main/assets/discord-presence.json").readText())

    private fun sha256(bytes: ByteArray) =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    @Test fun everyArchitectureShipsItsOwnArchive() {
        assertEquals(setOf("arm64-v8a", "armeabi-v7a", "x86_64", "x86"), catalog.abis.keys)
        assertEquals(catalog.abis.keys.map { "$it.zip" }.toSet(), assets.list()!!.toSet())
        for ((abi, part) in catalog.abis) {
            val zip = assets.resolve("$abi.zip")
            val bytes = zip.readBytes()
            assertEquals(part.size, zip.length())
            assertEquals(part.sha256, sha256(bytes))
            assertEquals(0L, part.offset)
            assertEquals(setOf("presence.jar", "libdiscord_partner_sdk.so", "libscd_presence.so", "NOTICE.txt"), part.files.keys)
            ZipFile(zip).use { archive ->
                assertEquals(part.files.keys, archive.entries().asSequence().map { it.name }.toSet())
            }
            val files = PresenceFiles(temp.newFolder(abi), part)
            var progress = -1
            var checked = false
            PresenceRange(0, part.size, part.size).install(200, null, part.size, bytes.inputStream(), files,
                { assertTrue(it in progress..100); progress = it }, { checked = true })
            assertTrue(checked)
            assertEquals(100, progress)
            assertTrue(PresenceFiles(files.directory.parentFile!!, part).ready())
            assertTrue(files.directory.listFiles()!!.all { it.setWritable(true) })
        }
    }

    @Test fun damagedArchiveIsRejectedAndRetried() {
        val part = catalog.abis.getValue("arm64-v8a")
        val valid = assets.resolve("arm64-v8a.zip").readBytes()
        val files = PresenceFiles(temp.root, part)
        assertThrows(IOException::class.java) { files.install(valid.inputStream(0, valid.size - 1), {}, {}) }
        val damaged = valid.copyOf()
        damaged[0] = damaged[0].inc()
        assertThrows(IOException::class.java) {
            PresenceRange(0, part.size, part.size).install(200, null, part.size, damaged.inputStream(), files, {}, {})
        }
        assertFalse(files.ready())
        assertTrue(temp.root.listFiles()!!.isEmpty())
        PresenceRange(0, part.size, part.size).install(200, null, part.size, valid.inputStream(), files, {}, {})
        assertTrue(files.ready())
        assertTrue(files.directory.listFiles()!!.all { it.setWritable(true) })
        files.directory.resolve("presence.jar").writeText("broken")
        assertFalse(files.ready())
    }
}
