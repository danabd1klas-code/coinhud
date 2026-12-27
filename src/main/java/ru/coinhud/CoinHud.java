package ru.coinhud;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.TntEntity;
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
    private static final String[] SKY_NAMES = {"обычное", "день", "закат", "ночь"};
    private static final long[] SKY_TIMES = {0, 6000, 12500, 18000};
    private static int sky = 0;
    private static String rate = "/exchange";
    private static String time = "";
    static final int HEIGHT = 38;

    @Override
    public void onInitializeClient() {
        load();

        KeyBinding key = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "Переместить курс коина", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_CONTROL,
                KeyBinding.Category.create(Identifier.of("coinhud", "main"))));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.world != null) {
                for (Entity entity : client.world.getEntities()) {
                    if (entity instanceof TntEntity tnt) {
                        tnt.setCustomName(Text.literal(String.format("%.1f с", tnt.getFuse() / 20.0)));
                        tnt.setCustomNameVisible(true);
                    }
                }
            }
            if (client.world != null && sky != 0) {
                client.world.setTime(client.world.getTime(), SKY_TIMES[sky], false);
            }
            while (key.wasPressed()) {
                if (client.currentScreen == null) client.setScreen(new Menu());
            }
        });

        HudElementRegistry.addLast(Identifier.of("coinhud", "rate"), (context, tick) -> {
            if (!(MinecraftClient.getInstance().currentScreen instanceof Menu)) draw(context);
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
                    String value = line.substring(line.toLowerCase(Locale.ROOT).indexOf("курс") + 4)
                            .replaceFirst("^[\\s:\\-—]+", "").trim();
                    rate = value.isEmpty() ? line.trim() : value;
                    time = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm"));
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

    static int width() {
        var font = MinecraftClient.getInstance().textRenderer;
        return Math.max(HEIGHT, Math.max(font.getWidth(rate), font.getWidth("Коин")) + 8);
    }

    static void draw(DrawContext context) {
        var font = MinecraftClient.getInstance().textRenderer;
        int left = Math.max(0, Math.min(x, context.getScaledWindowWidth() - width()));
        int top = Math.max(0, Math.min(y, context.getScaledWindowHeight() - HEIGHT));
        int middle = left + width() / 2;
        context.fill(left, top, left + width(), top + HEIGHT, 0x90000000);
        context.drawCenteredTextWithShadow(font, "Коин", middle, top + 4, 0xFFFFD700);
        context.drawCenteredTextWithShadow(font, rate, middle, top + 15, 0xFFFFFFFF);
        context.drawCenteredTextWithShadow(font, time, middle, top + 26, 0xFFAAAAAA);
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

    private static class Menu extends Screen {
        private boolean dragging;
        private int offsetX, offsetY;

        Menu() {
            super(Text.literal("Позиция курса"));
        }

        @Override
        protected void init() {
            addDrawableChild(ButtonWidget.builder(skyText(), button -> {
                sky = (sky + 1) % SKY_NAMES.length;
                button.setMessage(skyText());
            }).dimensions(width / 2 - 75, height / 2 + 16, 150, 20).build());
        }

        private Text skyText() {
            return Text.literal("Небо: " + SKY_NAMES[sky]);
        }

        @Override
        public void render(DrawContext context, int mouseX, int mouseY, float delta) {
            super.render(context, mouseX, mouseY, delta);
            context.drawCenteredTextWithShadow(textRenderer, "Перетащите надпись мышкой, Esc — сохранить",
                    width / 2, height / 2, 0xFFFFFFFF);
            CoinHud.draw(context);
        }

        @Override
        public boolean mouseClicked(Click click, boolean doubled) {
            if (click.button() == 0 && click.x() >= CoinHud.x && click.x() <= CoinHud.x + CoinHud.width()
                    && click.y() >= CoinHud.y && click.y() <= CoinHud.y + CoinHud.HEIGHT) {
                dragging = true;
                offsetX = (int) click.x() - CoinHud.x;
                offsetY = (int) click.y() - CoinHud.y;
                return true;
            }
            return super.mouseClicked(click, doubled);
        }

        @Override
        public boolean mouseDragged(Click click, double deltaX, double deltaY) {
            if (!dragging) return super.mouseDragged(click, deltaX, deltaY);
            CoinHud.x = Math.max(0, Math.min((int) click.x() - offsetX, width - CoinHud.width()));
            CoinHud.y = Math.max(0, Math.min((int) click.y() - offsetY, height - CoinHud.HEIGHT));
            return true;
        }

        @Override
        public boolean mouseReleased(Click click) {
            dragging = false;
            return super.mouseReleased(click);
        }

        @Override
        public void removed() {
            CoinHud.save();
        }

        @Override
        public boolean shouldPause() {
            return false;
        }
    }
}
