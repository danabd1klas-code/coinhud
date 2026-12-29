package com.example.freelook;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.option.Perspective;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

public class FreeLookClient implements ClientModInitializer {
    public static boolean active;
    public static float yaw;
    public static float pitch;

    private static Perspective previous;
    private static KeyBinding key;

    @Override
    public void onInitializeClient() {
        KeyBinding.Category category = KeyBinding.Category.create(Identifier.of("freelook", "main"));
        key = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.freelook.hold", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_GRAVE_ACCENT, category));

        ClientTickEvents.END_CLIENT_TICK.register(FreeLookClient::tick);
    }

    private static void tick(MinecraftClient client) {
        boolean wanted = client.player != null && key.isPressed();

        if (wanted && !active) {
            previous = client.options.getPerspective();
            yaw = client.player.getYaw();
            pitch = client.player.getPitch();
            client.options.setPerspective(Perspective.THIRD_PERSON_BACK);
            active = true;
        } else if (!wanted && active) {
            client.options.setPerspective(previous);
            active = false;
        }
    }

    public static void turn(double dx, double dy) {
        yaw += (float) dx * 0.15F;
        pitch = MathHelper.clamp(pitch + (float) dy * 0.15F, -90.0F, 90.0F);
    }
}
