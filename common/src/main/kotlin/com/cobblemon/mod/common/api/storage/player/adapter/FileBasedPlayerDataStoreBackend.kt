/*
 * Copyright (C) 2023 Cobblemon Contributors
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.cobblemon.mod.common.api.storage.player.adapter

import com.cobblemon.mod.common.Cobblemon
import com.cobblemon.mod.common.api.storage.player.InstancedPlayerData
import com.cobblemon.mod.common.api.storage.player.PlayerInstancedDataStoreType
import net.minecraft.server.MinecraftServer
import net.minecraft.world.level.storage.LevelResource
import java.io.File
import java.io.IOException
import java.nio.file.Path
import java.util.UUID

/**
 * A [PlayerDataStoreBackend] that stores the [InstancedPlayerData] in a file.
 *
 * @author Apion
 * @since February 21, 2024
 */
abstract class FileBasedPlayerDataStoreBackend<T : InstancedPlayerData>(
    val subfolder: String,
    val type: PlayerInstancedDataStoreType,
    val fileExt: String
) : PlayerDataStoreBackend<T>(type) {

    abstract val defaultData: (UUID) -> (T)
    lateinit var savePath: Path
    val useNestedStructure = true

    override fun setup(server: MinecraftServer) {
        savePath = server.getWorldPath(LevelResource.PLAYER_DATA_DIR).parent
    }

    protected fun postSaveFileMoving(uuid: UUID) {
        val tempFile = filePath(uuid, TEMPORARY_FILE_EXTENSION)
        val oldFile = filePath(uuid, OLD_FILE_EXTENSION)
        val file = filePath(uuid)
        if (file.exists()) {
            file.copyTo(oldFile, overwrite = true)
        }
        tempFile.copyTo(file, overwrite = true)
        tempFile.delete()
    }

    protected fun loadWithFallback(uuid: UUID, loadFunction: (File) -> T): T {
        val playerFile = filePath(uuid)
        val playerFileOld = filePath(uuid, OLD_FILE_EXTENSION)
        playerFile.parentFile.mkdirs()
        if (!playerFile.exists() && !playerFileOld.exists()) {
            return defaultData.invoke(uuid).also(::save).also { it.initialize() }
        }
        if (playerFile.exists() && playerFile.length() > 0L) {
            val primary = try {
                loadFunction(playerFile)
            }
            catch (e: Exception) {
                Cobblemon.LOGGER.warn("Failed to load $subfolder for $uuid due to ${e.message}")
                Cobblemon.LOGGER.warn(e)
                null
            }
            if (primary != null) return primary.also { it.initialize() }
        }

        if (!playerFileOld.exists() || playerFileOld.length() == 0L) {
            throw IOException("Cannot load $subfolder for $uuid: no readable primary file or backup; existing files were preserved")
        }
        val result = try {
            loadFunction(playerFileOld)
        } catch (e: Exception) {
            throw IOException("Cannot load $subfolder for $uuid: primary file and backup could not be read; existing files were preserved", e)
        }
        if (playerFile.exists()) {
            val preserved = File(playerFile.parentFile, "${playerFile.name}.corrupt-${UUID.randomUUID()}")
            playerFile.copyTo(preserved)
            Cobblemon.LOGGER.warn("Preserved unreadable {} for {} at {}", subfolder, uuid, preserved)
        }
        playerFileOld.copyTo(playerFile, overwrite = true)
        Cobblemon.LOGGER.warn("Recovered {} for {} from .old", subfolder, uuid)
        return result.also { it.initialize() }
    }

    @JvmOverloads
    fun getSubFile(uuid: UUID, extension: String? = null): String {
        return if (useNestedStructure) {
            "${uuid.toString().substring(0, 2)}/$uuid.$fileExt${if (extension != null) ".$extension" else ""}"
        } else {
            "$uuid.$fileExt.${if (extension != null) ".$extension" else ""}"
        }
    }

    @JvmOverloads
    fun filePath(uuid: UUID, extension: String? = null): File = savePath.resolve("$subfolder/${getSubFile(uuid, extension)}").toFile()

    companion object {
        const val OLD_FILE_EXTENSION = "old"
        const val TEMPORARY_FILE_EXTENSION = "tmp"
    }
}
