package com.cobblemon.mod.fabric.gametest;

import com.cobblemon.mod.common.datafixer.CobblemonSchemas;
import java.lang.reflect.Method;
import java.nio.file.Files;
import net.fabricmc.fabric.api.gametest.v1.CustomTestMethodInvoker;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.SharedConstants;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.chunk.storage.SimpleRegionStorage;

/** Exercises the actual storage mixin when Minecraft itself does not need a version upgrade. */
public final class CobblemonChunkDataFixGameTest implements CustomTestMethodInvoker {
    @GameTest
    public void currentMinecraftVersionStillMigratesCobblemonChunk(GameTestHelper context) throws Exception {
        var properties = new CompoundTag();
        properties.putString("should_grow", "true");
        properties.putString("stunted", "true");
        var paletteEntry = new CompoundTag();
        paletteEntry.putString("Name", "cobblemon:fire_gem_cluster");
        paletteEntry.put("Properties", properties);
        var palette = new ListTag(); palette.add(paletteEntry);
        var blockStates = new CompoundTag(); blockStates.put("palette", palette);
        var section = new CompoundTag(); section.put("block_states", blockStates);
        var sections = new ListTag(); sections.add(section);
        var chunk = new CompoundTag(); chunk.put("sections", sections);
        chunk.putInt(CobblemonSchemas.VERSION_KEY, 2);
        int version = SharedConstants.getCurrentVersion().dataVersion().version();
        chunk.putInt("DataVersion", version);
        var path = Files.createTempDirectory("cobblemon-chunk-datafix-test-");
        try (var storage = new SimpleRegionStorage(new RegionStorageInfo("gametest", Level.OVERWORLD, "chunk"),
                path, DataFixers.getDataFixer(), false, DataFixTypes.CHUNK)) {
            var result = storage.upgradeChunkTag(chunk, 0, null, version);
            var actual = result.getListOrEmpty("sections").getCompoundOrEmpty(0)
                    .getCompoundOrEmpty("block_states").getListOrEmpty("palette").getCompoundOrEmpty(0)
                    .getCompoundOrEmpty("Properties");
            if (!"stunted".equals(actual.getStringOr("growth_type", "")) || actual.contains("should_grow") || actual.contains("stunted")) {
                throw new AssertionError("Cobblemon chunk migration failed for current Minecraft version: " + actual);
            }
        }
        context.succeed();
    }

    @Override
    public void invokeTestMethod(GameTestHelper context, Method method) throws ReflectiveOperationException {
        method.invoke(this, context);
    }
}
