package hu.cooldown;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;

public class CooldownMod implements ClientModInitializer {
    private static final String[] KEYS = {"VASGÓLEM", "WITHERCSONTVÁZ"};
    private static final String[] LABELS = {"Vasgólem vas", "Wither rózsa"};
    private static final long COOLDOWN_MS = 60_000;
    private static final Pattern MESSAGE = Pattern.compile("Várnod kell (\\d+) másodpercet");

    private final long[] readyAt = new long[KEYS.length];
    private int lastItem = -1;
    private long lastUse;

    private final Path config = FabricLoader.getInstance().getConfigDir().resolve("cooldown-timer.properties");
    private int posX = 10;
    private int posY = 10;
    private float scale = 1.0f;

    @Override
    public void onInitializeClient() {
        load();

        // /cooldown hely <x> <y>   és   /cooldown meret <szorzó>
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(
            ClientCommandManager.literal("cooldown")
                .then(ClientCommandManager.literal("hely")
                    .then(ClientCommandManager.argument("x", IntegerArgumentType.integer(0))
                        .then(ClientCommandManager.argument("y", IntegerArgumentType.integer(0))
                            .executes(ctx -> {
                                posX = IntegerArgumentType.getInteger(ctx, "x");
                                posY = IntegerArgumentType.getInteger(ctx, "y");
                                save();
                                return 1;
                            }))))
                .then(ClientCommandManager.literal("meret")
                    .then(ClientCommandManager.argument("szorzo", FloatArgumentType.floatArg(0.5f, 5f))
                        .executes(ctx -> {
                            scale = FloatArgumentType.getFloat(ctx, "szorzo");
                            save();
                            return 1;
                        })))));
        UseItemCallback.EVENT.register((player, level, hand) -> {
            if (level.isClientSide()) used(player.getItemInHand(hand));
            return InteractionResult.PASS;
        });
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (level.isClientSide()) used(player.getItemInHand(hand));
            return InteractionResult.PASS;
        });

        // A szerver üzenete pontosítja a hátralévő időt
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            Matcher m = MESSAGE.matcher(message.getString());
            long now = System.currentTimeMillis();
            if (m.find() && lastItem >= 0 && now - lastUse < 2000) {
                readyAt[lastItem] = now + Long.parseLong(m.group(1)) * 1000;
            }
        });

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("cooldown-timer", "hud"), (graphics, delta) -> {
            long now = System.currentTimeMillis();
            int y = 0;
            graphics.pose().pushMatrix();
            graphics.pose().translate((float) posX, (float) posY);
            graphics.pose().scale(scale, scale);
            for (int i = 0; i < KEYS.length; i++) {
                if (readyAt[i] == 0) continue;
                long left = (readyAt[i] - now + 999) / 1000;
                String text = LABELS[i] + ": " + (left > 0 ? left + " mp" : "KÉSZ!");
                graphics.drawString(Minecraft.getInstance().font, text, 0, y, left > 0 ? 0xFFFF5555 : 0xFF55FF55);
                y += 12;
            }
            graphics.pose().popMatrix();
        });
    }

    private void load() {
        if (!Files.exists(config)) return;
        try (var in = Files.newInputStream(config)) {
            Properties p = new Properties();
            p.load(in);
            posX = Integer.parseInt(p.getProperty("x", "10"));
            posY = Integer.parseInt(p.getProperty("y", "10"));
            scale = Float.parseFloat(p.getProperty("meret", "1.0"));
        } catch (IOException | NumberFormatException e) {
            System.err.println("Cooldown Timer: hibás beállításfájl: " + e.getMessage());
        }
    }

    private void save() {
        Properties p = new Properties();
        p.setProperty("x", String.valueOf(posX));
        p.setProperty("y", String.valueOf(posY));
        p.setProperty("meret", String.valueOf(scale));
        try (var out = Files.newOutputStream(config)) {
            p.store(out, "Cooldown Timer");
        } catch (IOException e) {
            System.err.println("Cooldown Timer: nem sikerült menteni: " + e.getMessage());
        }
    }

    private void used(ItemStack stack) {
        String name = stack.getHoverName().getString().toUpperCase(Locale.ROOT);
        for (int i = 0; i < KEYS.length; i++) {
            if (!name.contains(KEYS[i])) continue;
            long now = System.currentTimeMillis();
            lastItem = i;
            lastUse = now;
            if (readyAt[i] <= now) readyAt[i] = now + COOLDOWN_MS;
        }
    }
}
