package com.donutbot;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

public class BotConfigScreen extends Screen {
    private final Screen parent;
    private ButtonWidget bEnabled, bFarm, bEnchant, bSpeed, bDelay, bLevel;

    public BotConfigScreen(Screen parent) {
        super(Text.literal("DonutBot"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int x = width / 2 - 100, y = height / 2 - 70;
        bEnabled = addDrawableChild(ButtonWidget.builder(Text.empty(), b -> { BotConfig.enabled = !BotConfig.enabled; refresh(); })
                .dimensions(x, y, 200, 20).build());
        bFarm = addDrawableChild(ButtonWidget.builder(Text.empty(), b -> { BotConfig.farm = !BotConfig.farm; refresh(); })
                .dimensions(x, y + 24, 200, 20).build());
        bEnchant = addDrawableChild(ButtonWidget.builder(Text.empty(), b -> { BotConfig.enchant = !BotConfig.enchant; refresh(); })
                .dimensions(x, y + 48, 200, 20).build());
        bSpeed = addDrawableChild(ButtonWidget.builder(Text.empty(), b -> {
            BotConfig.lookSpeed += 0.15f; if (BotConfig.lookSpeed > 1.01f) BotConfig.lookSpeed = 0.05f; refresh(); })
                .dimensions(x, y + 72, 200, 20).build());
        bDelay = addDrawableChild(ButtonWidget.builder(Text.empty(), b -> {
            BotConfig.clickDelay += 2; if (BotConfig.clickDelay > 12) BotConfig.clickDelay = 2; refresh(); })
                .dimensions(x, y + 96, 200, 20).build());
        bLevel = addDrawableChild(ButtonWidget.builder(Text.empty(), b -> {
            BotConfig.minLevel++; if (BotConfig.minLevel > 30) BotConfig.minLevel = 1; refresh(); })
                .dimensions(x, y + 120, 200, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Close"), b -> close())
                .dimensions(x, y + 148, 200, 20).build());
        refresh();
    }

    private void refresh() {
        bEnabled.setMessage(Text.literal("Bot: " + (BotConfig.enabled ? "ON" : "OFF")));
        bFarm.setMessage(Text.literal("Enderman farm: " + (BotConfig.farm ? "ON" : "OFF")));
        bEnchant.setMessage(Text.literal("Anvil upgrade: " + (BotConfig.enchant ? "ON" : "OFF")));
        bSpeed.setMessage(Text.literal(String.format("Mouse speed: %.2f", BotConfig.lookSpeed)));
        bDelay.setMessage(Text.literal("Click delay (ticks): " + BotConfig.clickDelay));
        bLevel.setMessage(Text.literal("Min level to open anvil: " + BotConfig.minLevel));
    }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        super.render(ctx, mx, my, delta);
        ctx.drawCenteredTextWithShadow(textRenderer, title, width / 2, height / 2 - 90, 0xFFFFFF);
    }

    @Override
    public void close() {
        client.setScreen(parent);
    }
}
