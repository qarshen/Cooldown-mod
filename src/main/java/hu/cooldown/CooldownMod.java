package hu.cooldown;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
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

    @Override
    public void onInitializeClient() {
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
            int y = 10;
            for (int i = 0; i < KEYS.length; i++) {
                if (readyAt[i] == 0) continue;
                long left = (readyAt[i] - now + 999) / 1000;
                String text = LABELS[i] + ": " + (left > 0 ? left + " mp" : "KÉSZ!");
                graphics.drawString(Minecraft.getInstance().font, text, 10, y, left > 0 ? 0xFFFF5555 : 0xFF55FF55);
                y += 12;
            }
        });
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
