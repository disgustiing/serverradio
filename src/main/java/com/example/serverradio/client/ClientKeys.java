package com.example.serverradio.client;

import net.minecraft.client.settings.KeyBinding;

import org.lwjgl.input.Keyboard;

public final class ClientKeys {

    /** Открыть / закрыть окно радио (по умолчанию Insert). */
    public static final KeyBinding OPEN = new KeyBinding(
        "key.serverradio.open",
        Keyboard.KEY_INSERT,
        "category.serverradio");
    /** Показать / скрыть маленькое окошко с треком (по умолчанию Home). */
    public static final KeyBinding TOGGLE_HUD = new KeyBinding(
        "key.serverradio.toggle_hud",
        Keyboard.KEY_HOME,
        "category.serverradio");

    private ClientKeys() {}
}
