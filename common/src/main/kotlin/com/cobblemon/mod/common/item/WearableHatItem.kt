/*
 * Copyright (C) 2023 Cobblemon Contributors
 *
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */

package com.cobblemon.mod.common.item

import com.cobblemon.mod.common.entity.pokemon.PokemonEntity
import com.cobblemon.mod.common.util.traceFirstEntityCollision
import net.minecraft.world.InteractionHand
import com.cobblemon.mod.common.util.CobblemonInteractionResults
import net.minecraft.world.InteractionResult
import net.minecraft.world.entity.player.Player
import net.minecraft.world.entity.EquipmentSlot
import net.minecraft.core.component.DataComponents
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.Level
import net.minecraft.stats.Stats
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents.PREVENT_ARMOR_CHANGE
import net.minecraft.world.item.enchantment.EnchantmentHelper


class WearableHatItem(properties: net.minecraft.world.item.Item.Properties, override val name: String): CobblemonItem(properties.equippable(EquipmentSlot.HEAD)), WearableItem {
    override fun use(level: Level, player: Player, usedHand: InteractionHand): InteractionResult {
        val itemStack = player.getItemInHand(usedHand)
        val hitPokemon = player.traceFirstEntityCollision(
            entityClass = PokemonEntity::class.java,
            maxDistance = player.entityInteractionRange().toFloat()
        )
        // If the player is looking at a Pokémon within range, block the ability to swap the item onto their head
        return if (player.isCrouching && hitPokemon != null && hitPokemon.isOwnedBy(player)) {
            CobblemonInteractionResults.fail(itemStack)
        } else {
            val slot = player.getEquipmentSlotForItem(itemStack)
            if (!player.canUseSlot(slot)) return InteractionResult.PASS
            val equipped = player.getItemBySlot(slot)
            if ((EnchantmentHelper.has(equipped, PREVENT_ARMOR_CHANGE) && !player.isCreative) || ItemStack.matches(itemStack, equipped)) return InteractionResult.FAIL
            if (!level.isClientSide) player.awardStat(Stats.ITEM_USED.get(itemStack.item))
            val equippedOne = itemStack.split(1)
            val remaining = if (itemStack.isEmpty) equipped.copyAndClear() else {
                player.addItem(equipped.copyAndClear())
                itemStack
            }
            player.setItemSlot(slot, equippedOne)
            CobblemonInteractionResults.sidedSuccess(remaining, level.isClientSide)
        }
    }
}
