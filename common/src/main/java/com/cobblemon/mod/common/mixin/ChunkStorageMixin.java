/*
 * Copyright (C) 2023 Cobblemon Contributors
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package com.cobblemon.mod.common.mixin;

import static com.cobblemon.mod.common.datafixer.CobblemonSchemas.VERSION_KEY;

import com.cobblemon.mod.common.datafixer.CobblemonSchemas;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.chunk.storage.SimpleRegionStorage;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SimpleRegionStorage.class)
public class ChunkStorageMixin {
    @Shadow @Final private DataFixTypes dataFixType;

    // Vanilla skips its data fixer for current-version chunks. Cobblemon's
    // independent schema can still need an upgrade in that case.
    @ModifyReturnValue(
        method = "upgradeChunkTag(Lnet/minecraft/nbt/CompoundTag;ILnet/minecraft/nbt/CompoundTag;I)Lnet/minecraft/nbt/CompoundTag;",
        at = @At("RETURN")
    )
    private CompoundTag cobblemon$upgradeChunkData(CompoundTag chunk) {
        if (this.dataFixType != DataFixTypes.CHUNK) return chunk;
        int currentVersion = chunk.getIntOr(VERSION_KEY, 0);
        return DataFixTypes.CHUNK.update(CobblemonSchemas.getDATA_FIXER(), chunk, currentVersion, CobblemonSchemas.DATA_VERSION);
    }
}
