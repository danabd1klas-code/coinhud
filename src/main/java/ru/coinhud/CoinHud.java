package ru.coinhud;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.slot.Slot;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class CoinHud implements ClientModInitializer {
    private static final Logger LOG = LoggerFactory.getLogger("coinhud");
    private static final Path CONFIG = FabricLoader.getInstance().getConfigDir().resolve("coinhud.txt");
    private static final Set<String> logged = new HashSet<>();

    static int x = 5, y = 5;
    private static String rate = "откройте /exchange";

    @Override
    public void onInitializeClient() {
        load();

        KeyBinding key = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "Переместить курс коина", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_CONTROL,
                KeyBinding.Category.create(Identifier.of("coinhud", "main"))));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (key.wasPressed()) {
                if (client.currentScreen == null) client.setScreen(new MoveScreen());
            }
        });

        HudElementRegistry.addLast(Identifier.of("coinhud", "rate"), (context, tick) -> {
            if (!(MinecraftClient.getInstance().currentScreen instanceof MoveScreen)) draw(context);
        });

        ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof HandledScreen<?> handled) {
                ScreenEvents.afterTick(screen).register(s -> read(handled));
            }
        });
    }

    /** Читает курс из меню биржи. Мод ничего не нажимает и не отправляет. */
    private static void read(HandledScreen<?> screen) {
        String title = screen.getTitle().getString();
        String low = title.toLowerCase(Locale.ROOT);
        if (!low.contains("бирж") && !low.contains("exchange") && !low.contains("обмен")) {
            if (logged.add(title)) LOG.info("Меню: {}", title);
            return;
        }
        for (Slot slot : screen.getScreenHandler().slots) {
            if (slot.inventory instanceof PlayerInventory || !slot.hasStack()) continue;
            for (String line : lines(slot.getStack())) {
                if (logged.add(line)) LOG.info("Биржа: {}", line);
                if (line.toLowerCase(Locale.ROOT).contains("курс") && line.matches(".*\\d.*")) {
                    rate = line.trim() + " (" + LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm")) + ")";
                    return;
                }
            }
        }
    }

    private static List<String> lines(ItemStack stack) {
        List<String> result = new ArrayList<>();
        result.add(stack.getName().getString());
        LoreComponent lore = stack.get(DataComponentTypes.LORE);
        if (lore != null) {
            for (Text text : lore.lines()) result.add(text.getString());
        }
        return result;
    }

    static String label() {
        return "Коин: " + rate;
    }

    static int width() {
        return MinecraftClient.getInstance().textRenderer.getWidth(label()) + 8;
    }

    static void draw(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        int left = Math.max(0, Math.min(x, context.getScaledWindowWidth() - width()));
        int top = Math.max(0, Math.min(y, context.getScaledWindowHeight() - 16));
        context.fill(left, top, left + width(), top + 16, 0x90000000);
        context.drawTextWithShadow(client.textRenderer, label(), left + 4, top + 4, 0xFFFFD700);
    }

    private static void load() {
        try {
            String[] parts = Files.readString(CONFIG).trim().split(" ");
            x = Integer.parseInt(parts[0]);
            y = Integer.parseInt(parts[1]);
        } catch (IOException | RuntimeException ignored) {
            // первый запуск: позиция по умолчанию
        }
    }

    static void save() {
        try {
            Files.writeString(CONFIG, x + " " + y);
        } catch (IOException e) {
            LOG.warn("Не удалось сохранить позицию", e);
        }
    }
}
