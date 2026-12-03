package com.cobblemon.mod.fabric.gametest;

import com.cobblemon.mod.common.CobblemonItems;
import com.cobblemon.mod.common.client.gui.toast.CobblemonToast;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import javax.imageio.ImageIO;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/** Exercises inventory item model resolution and block translation keys for every chest variant. */
@SuppressWarnings("UnstableApiUsage")
final class CobblemonGildedChestClientGameTest {
    static void verify(ClientGameTestContext context) {
        for (String color : List.of("gilded_chest", "blue_gilded_chest", "yellow_gilded_chest",
                "pink_gilded_chest", "black_gilded_chest", "white_gilded_chest", "green_gilded_chest")) {
            verifyVisibleTexture("gilded_chest", color);
        }
        verifyVisibleTexture("gimmighoul_chest", "gilded_chest");
        context.computeOnClient(client -> {
            var items = List.of(CobblemonItems.GILDED_CHEST, CobblemonItems.BLUE_GILDED_CHEST,
                    CobblemonItems.YELLOW_GILDED_CHEST, CobblemonItems.PINK_GILDED_CHEST,
                    CobblemonItems.BLACK_GILDED_CHEST, CobblemonItems.WHITE_GILDED_CHEST,
                    CobblemonItems.GREEN_GILDED_CHEST, CobblemonItems.GIMMIGHOUL_CHEST);
            for (var item : items) {
                var stack = new ItemStack(item);
                if (!item.getDescriptionId().startsWith("block.cobblemon.")) {
                    throw new AssertionError("Chest has incorrect translation key: " + item.getDescriptionId());
                }
                var state = new ItemStackRenderState();
                client.getItemModelResolver().updateForTopItem(state, stack, ItemDisplayContext.GUI, client.level, client.player, 0);
                var material = state.pickParticleMaterial(RandomSource.create(0));
                if (state.isEmpty() || material == null || material.sprite().contents().name().getPath().equals("missingno")) {
                    throw new AssertionError("Chest item has no baked model: " + item.getDescriptionId());
                }
            }
            client.gui.toastManager().clear();
            for (var item : List.of(CobblemonItems.GILDED_CHEST, CobblemonItems.BLUE_GILDED_CHEST,
                    CobblemonItems.GIMMIGHOUL_CHEST)) {
                client.gui.toastManager().addToast(new CobblemonToast(UUID.randomUUID(), List.of(new ItemStack(item)),
                        Component.literal("Chest visual check"), Component.translatable(item.getDescriptionId()),
                        Identifier.withDefaultNamespace("toast/advancement"), -1F, 0, null));
            }
            return null;
        });
        long deadline = System.nanoTime() + 900_000_000L;
        context.waitFor(client -> System.nanoTime() >= deadline, 100);
        context.takeScreenshot("gilded-chest-items");
        context.computeOnClient(client -> { client.gui.toastManager().clear(); return null; });
    }

    private static void verifyVisibleTexture(String model, String texture) {
        var loader = CobblemonGildedChestClientGameTest.class.getClassLoader();
        String modelPath = "assets/cobblemon/models/block/" + model + ".json";
        String texturePath = "assets/cobblemon/textures/block/functional/" + texture + ".png";
        try (var modelStream = loader.getResourceAsStream(modelPath);
             var textureStream = loader.getResourceAsStream(texturePath)) {
            if (modelStream == null || textureStream == null) throw new AssertionError("Missing chest model or texture");
            var modelJson = JsonParser.parseString(new String(modelStream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8))
                    .getAsJsonObject();
            var image = ImageIO.read(textureStream);
            int opaque = 0;
            for (var element : modelJson.getAsJsonArray("elements")) {
                for (var face : element.getAsJsonObject().getAsJsonObject("faces").asMap().values()) {
                    var uv = face.getAsJsonObject().getAsJsonArray("uv");
                    int x1 = (int) Math.floor(Math.min(uv.get(0).getAsFloat(), uv.get(2).getAsFloat()) * image.getWidth() / 16);
                    int x2 = (int) Math.ceil(Math.max(uv.get(0).getAsFloat(), uv.get(2).getAsFloat()) * image.getWidth() / 16);
                    int y1 = (int) Math.floor(Math.min(uv.get(1).getAsFloat(), uv.get(3).getAsFloat()) * image.getHeight() / 16);
                    int y2 = (int) Math.ceil(Math.max(uv.get(1).getAsFloat(), uv.get(3).getAsFloat()) * image.getHeight() / 16);
                    for (int y = Math.max(0, y1); y < Math.min(image.getHeight(), y2); y++) {
                        for (int x = Math.max(0, x1); x < Math.min(image.getWidth(), x2); x++) {
                            if ((image.getRGB(x, y) >>> 24) != 0) opaque++;
                        }
                    }
                }
            }
            if (opaque == 0) throw new AssertionError("Chest UVs only sample transparent pixels: " + texture);
        } catch (IOException error) {
            throw new AssertionError("Could not inspect chest model or texture", error);
        }
    }
}
