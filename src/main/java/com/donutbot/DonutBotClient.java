package com.donutbot;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import org.lwjgl.glfw.GLFW;

public class DonutBotClient implements ClientModInitializer {
    private static KeyBinding menuKey;

    @Override
    public void onInitializeClient() {
        menuKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "DonutBot Menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_F10, "DonutBot"));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (menuKey.wasPressed()) {
                mc.setScreen(new BotConfigScreen(mc.currentScreen));
            }
            if (BotConfig.enabled && mc.player != null && mc.world != null && mc.interactionManager != null) {
                BotLogic.tick(mc);
            } else {
                BotLogic.reset();
            }
        });
    }
}
