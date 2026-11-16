package com.cobblemon.mod.common.api.storage.player.adapter

import com.cobblemon.mod.common.api.storage.player.InstancedPlayerData
import com.cobblemon.mod.common.api.storage.player.PlayerInstancedDataStoreType
import com.cobblemon.mod.common.api.storage.player.client.ClientInstancedPlayerData
import java.io.IOException
import java.nio.file.Path
import java.util.UUID
import net.minecraft.resources.Identifier
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class FileBasedPlayerDataStoreBackendTest {
    @TempDir lateinit var directory: Path
    private val uuid = UUID.randomUUID()

    private data class Data(override val uuid: UUID, val value: String) : InstancedPlayerData {
        override fun toClientData(): ClientInstancedPlayerData = error("Not used")
    }

    private fun backend() = object : FileBasedPlayerDataStoreBackend<Data>(
        "players", PlayerInstancedDataStoreType(Identifier.fromNamespaceAndPath("test", "storage"), { error("Not used") }, {}), "json"
    ) {
        init { savePath = directory }
        override val defaultData: (UUID) -> Data = { Data(it, "new") }
        override fun load(uuid: UUID): Data = loadWithFallback(uuid) { file ->
            val text = file.readText()
            if (!text.startsWith("valid:")) throw IOException("invalid data")
            Data(uuid, text.removePrefix("valid:"))
        }
        override fun save(playerData: Data) { filePath(playerData.uuid).writeText("valid:${playerData.value}") }
    }

    @Test fun `new player creates default data`() {
        val store = backend()
        assertEquals("new", store.load(uuid).value)
        assertEquals("valid:new", store.filePath(uuid).readText())
    }

    @Test fun `valid primary remains preferred`() {
        val store = backend()
        store.filePath(uuid).also { it.parentFile.mkdirs(); it.writeText("valid:primary") }
        store.filePath(uuid, "old").writeText("valid:backup")
        assertEquals("primary", store.load(uuid).value)
    }

    @Test fun `valid backup is restored while corrupt primary is preserved`() {
        val store = backend()
        val primary = store.filePath(uuid).also { it.parentFile.mkdirs(); it.writeText("corrupt") }
        val old = store.filePath(uuid, "old").also { it.writeText("valid:backup") }
        assertEquals("backup", store.load(uuid).value)
        assertEquals("valid:backup", primary.readText())
        assertEquals("valid:backup", old.readText())
        assertEquals("corrupt", primary.parentFile.listFiles()!!.single { it.name.startsWith(primary.name + ".corrupt-") }.readText())
    }

    @Test fun `unreadable primary and backup remain unchanged`() {
        val store = backend()
        val primary = store.filePath(uuid).also { it.parentFile.mkdirs(); it.writeText("broken main") }
        val old = store.filePath(uuid, "old").also { it.writeText("broken backup") }
        assertThrows(IOException::class.java) { store.load(uuid) }
        assertEquals("broken main", primary.readText())
        assertEquals("broken backup", old.readText())
    }

    @Test fun `empty primary without backup is preserved`() {
        val store = backend()
        val primary = store.filePath(uuid).also { it.parentFile.mkdirs(); it.writeText("") }
        assertThrows(IOException::class.java) { store.load(uuid) }
        assertTrue(primary.exists())
        assertEquals(0L, primary.length())
    }
}
