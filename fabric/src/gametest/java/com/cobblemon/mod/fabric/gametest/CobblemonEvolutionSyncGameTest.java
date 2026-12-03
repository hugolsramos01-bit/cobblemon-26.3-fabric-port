package com.cobblemon.mod.fabric.gametest;

import com.cobblemon.mod.common.api.moves.Moves;
import com.cobblemon.mod.common.api.pokemon.PokemonProperties;
import com.cobblemon.mod.common.api.pokemon.PokemonSpecies;
import com.cobblemon.mod.common.api.storage.party.PartyStore;
import com.cobblemon.mod.common.CobblemonItems;
import com.cobblemon.mod.common.api.pokedex.entry.DexEntries;
import com.cobblemon.mod.common.net.messages.client.data.DexEvolutionDisplaySyncPacket;
import com.cobblemon.mod.common.util.adapters.RegistryAccessResolver;
import io.netty.buffer.Unpooled;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import net.fabricmc.fabric.api.gametest.v1.CustomTestMethodInvoker;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.RegistryAccess;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import java.util.UUID;

/** Packet contract checks; no registry mutation and no claim to exercise a remote connection. */
public final class CobblemonEvolutionSyncGameTest implements CustomTestMethodInvoker {
    @GameTest
    public void evolutionDisplayPacketPreservesEntriesAndFraming(GameTestHelper context) {
        var entries = new ArrayList<>(DexEntries.INSTANCE.getEvolutionDisplays());
        if (entries.isEmpty()) throw new AssertionError("No evolution displays were loaded");
        for (String source : new String[]{"cobblemon:grotle", "cobblemon:bisharp"}) {
            if (entries.stream().noneMatch(entry -> entry.getFromSpecies().equals(Identifier.parse(source)))) {
                throw new AssertionError("Missing evolution displays for " + source);
            }
        }
        if (entries.stream().noneMatch(entry -> entry.getFromSpecies().equals(Identifier.parse("cobblemon:eevee"))
                && entry.getToSpecies().equals(Identifier.parse("cobblemon:jolteon"))
                && entry.getRequirements().stream().anyMatch(requirement -> requirement.getIcon() == CobblemonItems.THUNDER_STONE))) {
            throw new AssertionError("Eevee to Jolteon evolution display or its Thunder Stone is missing");
        }
        var wire = new RegistryFriendlyByteBuf(Unpooled.buffer(), context.getLevel().registryAccess());
        DexEvolutionDisplaySyncPacket received = null;
        try {
            new DexEvolutionDisplaySyncPacket(entries).encode(wire);
            received = DexEvolutionDisplaySyncPacket.Companion.decode(wire);
            if (wire.isReadable()) throw new AssertionError("Bytes outside packet frame");
            var payload = received.getBuffer();
            if (payload == null || payload.readVarInt() != entries.size()) throw new AssertionError("Incorrect entry count");
            for (var expected : entries) {
                var actual = received.decodeEntry(payload);
                if (!expected.equals(actual)) throw new AssertionError("Evolution display changed after round trip: " + expected);
            }
            if (payload.isReadable()) throw new AssertionError("Unread evolution display bytes");
        } finally {
            if (received != null && received.getBuffer() != null) received.getBuffer().release();
            wire.release();
        }
        context.succeed();
    }

    @GameTest
    public void partyNbtReloadPreservesPokemonIdentityFormMovesExperienceAndHealth(GameTestHelper context) {
        var pokemon = PokemonProperties.Companion.parse("basculin striped=white level=31").create();
        pokemon.setCurrentHealth(Math.max(1, pokemon.getMaxHealth() - 7));
        pokemon.getMoveSet().setMove(0, Moves.INSTANCE.getByNameOrDummy("tackle").create());
        pokemon.getMoveSet().setMove(1, Moves.INSTANCE.getByNameOrDummy("watergun").create());

        UUID pokemonId = pokemon.getUuid();
        Identifier speciesId = pokemon.getSpecies().getResourceIdentifier();
        String formId = pokemon.getForm().formOnlyShowdownId();
        int experience = pokemon.getExperience();
        int currentHealth = pokemon.getCurrentHealth();
        var moveIds = pokemon.getMoveSet().getMoves().stream()
                .map(move -> move.getTemplate().getName()).toList();
        if (!"cobblemon:basculin".equals(speciesId.toString()) || !"whitestriped".equals(formId)) {
            throw new AssertionError("Persistence fixture did not resolve Basculin's White-Striped form: "
                    + speciesId + "/" + formId);
        }

        var registryAccess = context.getLevel().registryAccess();
        var party = new PartyStore(UUID.randomUUID());
        if (!party.add(pokemon)) throw new AssertionError("Could not add the Pokémon to the persistence fixture party");
        var savedParty = party.saveToNBT(new CompoundTag(), registryAccess);
        var restoredParty = new PartyStore(party.getUuid()).loadFromNBT(savedParty, registryAccess);
        restoredParty.initialize();

        var restored = restoredParty.get(0);
        if (restored == null
                || !restored.getUuid().equals(pokemonId)
                || !restored.getSpecies().getResourceIdentifier().equals(speciesId)
                || !restored.getForm().formOnlyShowdownId().equals(formId)
                || restored.getExperience() != experience
                || restored.getCurrentHealth() != currentHealth
                || !restored.getMoveSet().getMoves().stream().map(move -> move.getTemplate().getName()).toList().equals(moveIds)) {
            throw new AssertionError("Party NBT reload changed Pokémon UUID, species/form, moves, experience, or health");
        }
        context.succeed();
    }

    @GameTest
    public void registryScopeRestoresOuterAccessAfterFailure(GameTestHelper context) {
        var resolver = RegistryAccessResolver.INSTANCE;
        var before = resolver.getAccess();
        var worldAccess = context.getLevel().registryAccess();
        resolver.withAccess(worldAccess, () -> {
            if (resolver.getAccess() != worldAccess) throw new AssertionError("Packet registry scope not applied");
            var expectedFailure = new IllegalStateException("deliberate nested registry scope failure");
            try {
                resolver.withAccess(RegistryAccess.EMPTY, () -> { throw expectedFailure; });
                throw new AssertionError("Registry scope swallowed an exception");
            } catch (IllegalStateException actual) {
                if (actual != expectedFailure) throw actual;
            }
            if (resolver.getAccess() != worldAccess) throw new AssertionError("Nested failure leaked registry scope");
            return null;
        });
        if (resolver.getAccess() != before) throw new AssertionError("Registry scope escaped packet operation");
        context.succeed();
    }

    @Override
    public void invokeTestMethod(GameTestHelper context, Method method) throws ReflectiveOperationException {
        method.invoke(this, context);
    }
}
