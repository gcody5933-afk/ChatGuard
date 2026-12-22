package dev.chatguard.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.chatguard.core.ChatLine;
import dev.chatguard.core.Store;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

public final class ChatGuardClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        Store store = new Store(FabricLoader.getInstance().getConfigDir().resolve("chatguard"));

        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("chatguard", "main"));
        KeyMapping open = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.chatguard.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, category));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (open.consumeClick()) {
                if (client.gui.screen() == null) client.gui.setScreen(new ChatGuardScreen(store));
            }
        });

        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, time) -> {
            if (sender != null) {
                String body = signed != null ? signed.signedContent() : message.getString();
                if (store.process(sender.name(), body, time.toEpochMilli()) != null && store.soundAlerts)
                    net.minecraft.client.Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 0.8F));
            } else {
                ChatLine line = ChatLine.parse(message.getString());
                if (store.process(line.sender(), line.body(), time.toEpochMilli()) != null && store.soundAlerts)
                    net.minecraft.client.Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 0.8F));
            }
        });

        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (overlay || !store.scanSystemMessages) return;
            ChatLine line = ChatLine.parse(message.getString());
            if (store.process(line.sender(), line.body(), System.currentTimeMillis()) != null && store.soundAlerts)
                net.minecraft.client.Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_PLING.value(), 0.8F));
        });
    }
}
