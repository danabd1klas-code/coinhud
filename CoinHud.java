package ru.coinhud;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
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
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.InputUtil;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.entity.Entity;
import net.minecraft.entity.TntEntity;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.screen.slot.Slot;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Formatting;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class CoinHud implements ClientModInitializer {
    private static final Logger LOG = LoggerFactory.getLogger("coinhud");
    private static final Path CONFIG = FabricLoader.getInstance().getConfigDir().resolve("holyworld-hud.txt");
    private static final Set<String> logged = new HashSet<>();

    static int x = 5, y = 5;
    private static final String[] SKY_NAMES = {"обычное", "розовое", "фиолетовое", "красное", "оранжевое",
            "бирюзовое", "изумрудное", "синяя ночь", "чёрное", "радуга"};
    private static final int[] SKY_COLORS = {0, 0xFF7AC8, 0x7B3FF2, 0xC81E3A, 0xFF8C32,
            0x1FD5C9, 0x1DB954, 0x0B1455, 0x050505, 0};
    static int sky = 0;
    static boolean showCooldowns = true, showCompass = true;
    private static final String[] HIT_NAMES = {"обычный", "синий", "зелёный", "фиолетовый", "розовый", "белый", "жёлтый"};
    private static final int[] HIT_COLORS = {0xB2FF0000, 0x802050FF, 0x8020E040, 0x809030FF, 0x80FF60B0,
            0x80FFFFFF, 0x80FFE000};
    static int hit = 0;
    static boolean neon = true;
    private static NativeImageBackedTexture hitTexture;
    private static final Pattern COORDS =
            Pattern.compile("(-?\\d{1,6})[ ,;]+(-?\\d{1,4})[ ,;]+(-?\\d{1,6})");
    static int[] mark;
    private static final Pattern NUMBER = Pattern.compile("\\d[\\d ,.\u00a0]*");
    private static final Pattern PRICE = Pattern.compile("(?:цена|стоимость)[^0-9]*(\\d[\\d ,.\u00a0]*)");
    private static final Map<Item, double[]> started = new HashMap<>();
    private static String rate = "/exchange";
    private static String time = "";
    static final int HEIGHT = 38;

    @Override
    public void onInitializeClient() {
        load();

        ItemTooltipCallback.EVENT.register((stack, tooltipContext, type, lines) -> addCoinPrice(lines));

        AttackEntityCallback.EVENT.register((player, world, hand, entity, result) -> {
            if (neon && world.isClient()) {
                MinecraftClient.getInstance().particleManager.addEmitter(entity, ParticleTypes.END_ROD);
            }
            return ActionResult.PASS;
        });

        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            String text = message.getString();
            String low = text.toLowerCase(Locale.ROOT);
            if (!low.contains("ивент") && !low.contains("координат")) return;
            Matcher found = COORDS.matcher(text);
            if (found.find()) {
                mark = new int[]{Integer.parseInt(found.group(1)), Integer.parseInt(found.group(3))};
            }
        });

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
            while (key.wasPressed()) {
                if (client.currentScreen == null) client.setScreen(new Menu());
            }
        });

        HudElementRegistry.addLast(Identifier.of("coinhud", "rate"), (context, tick) -> {
            if (!(MinecraftClient.getInstance().currentScreen instanceof Menu)) draw(context);
            drawExtras(context);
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
        context.fill(left, top, left + width(), top + HEIGHT, neon ? 0xC0100820 : 0x90000000);
        if (neon) {
            context.fillGradient(left, top, left + 1, top + HEIGHT, 0xFF00F0FF, 0xFFB060FF);
            context.fillGradient(left + width() - 1, top, left + width(), top + HEIGHT, 0xFF00F0FF, 0xFFB060FF);
            context.fill(left, top, left + width(), top + 1, 0xFF00F0FF);
            context.fill(left, top + HEIGHT - 1, left + width(), top + HEIGHT, 0xFFB060FF);
        }
        context.drawCenteredTextWithShadow(font, "Коин", middle, top + 4, 0xFFFFD700);
        context.drawCenteredTextWithShadow(font, rate, middle, top + 15, 0xFFFFFFFF);
        context.drawCenteredTextWithShadow(font, time, middle, top + 26, 0xFFAAAAAA);
    }

    /** Цвет неба для миксина: -1 означает не менять. */
    public static int skyColor() {
        if (sky == 0) return -1;
        if (sky == SKY_NAMES.length - 1) {
            return java.awt.Color.HSBtoRGB(System.currentTimeMillis() % 8000 / 8000f, 0.7f, 0.9f) & 0xFFFFFF;
        }
        return SKY_COLORS[sky];
    }

    /** Вызывается миксином при создании текстуры удара. */
    public static void hitTexture(NativeImageBackedTexture texture) {
        hitTexture = texture;
        paintHit();
    }

    static void paintHit() {
        if (hitTexture == null || hitTexture.getImage() == null) return;
        for (int row = 0; row < 8; row++) {
            for (int column = 0; column < 16; column++) {
                hitTexture.getImage().setColorArgb(column, row, HIT_COLORS[hit]);
            }
        }
        hitTexture.upload();
    }

    /** Делит цену лота на курс (монет за один коин). */
    private static void addCoinPrice(List<Text> lines) {
        for (Text line : lines) {
            Matcher price = PRICE.matcher(line.getString().toLowerCase(Locale.ROOT));
            if (!price.find()) continue;
            double money = number(price.group(1));
            double perCoin = 0;
            Matcher part = NUMBER.matcher(rate);
            while (part.find()) perCoin = Math.max(perCoin, number(part.group()));
            lines.add(Text.literal(perCoin > 0
                    ? String.format("≈ %.2f коинов", money / perCoin)
                    : "Коины: сначала открой /exchange").formatted(Formatting.GOLD));
            return;
        }
    }

    private static double number(String text) {
        String digits = text.replaceAll("[\\s\u00a0,]+", "");
        if (digits.matches("\\d{1,3}(\\.\\d{3})+")) digits = digits.replace(".", "");
        try {
            return Double.parseDouble(digits);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static void drawExtras(DrawContext context) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null) return;
        if (neon && client.currentScreen == null && client.options.getPerspective().isFirstPerson()) {
            int cx = context.getScaledWindowWidth() / 2;
            int cy = context.getScaledWindowHeight() / 2;
            context.fill(cx - 8, cy, cx - 5, cy + 1, 0xFF00F0FF);
            context.fill(cx + 6, cy, cx + 9, cy + 1, 0xFF00F0FF);
            context.fill(cx, cy - 8, cx + 1, cy - 5, 0xFFB060FF);
            context.fill(cx, cy + 6, cx + 1, cy + 9, 0xFFB060FF);
        }
        if (mark != null) {
            double dx = mark[0] - client.player.getX();
            double dz = mark[1] - client.player.getZ();
            double turn = Math.toDegrees(Math.atan2(-dx, dz)) - client.player.getYaw();
            String arrow = String.valueOf("↑↗→↘↓↙←↖".charAt(Math.floorMod((int) Math.round(turn / 45), 8)));
            String text = arrow + " Ивент " + mark[0] + " " + mark[1] + " (" + Math.round(Math.hypot(dx, dz)) + " м)";
            context.drawCenteredTextWithShadow(client.textRenderer, text,
                    context.getScaledWindowWidth() / 2, 30, 0xFFFFAA00);
        }
        int line = context.getScaledWindowHeight() / 2 - 20;
        Set<Item> seen = new HashSet<>();
        for (int i = 0; i < client.player.getInventory().size(); i++) {
            ItemStack stack = client.player.getInventory().getStack(i);
            if (stack.isEmpty() || !seen.add(stack.getItem())) continue;
            boolean compass = stack.getItem() == Items.COMPASS;
            if (compass ? !showCompass : !showCooldowns) continue;
            float left = client.player.getItemCooldownManager().getCooldownProgress(stack, 0f);
            if (left <= 0) {
                started.remove(stack.getItem());
                if (!compass) continue;
            }
            context.drawItem(stack, 4, line);
            context.drawTextWithShadow(client.textRenderer, left <= 0 ? "готов" : remaining(stack.getItem(), left),
                    24, line + 4, left <= 0 ? 0xFF55FF55 : 0xFFFF5555);
            line += 18;
        }
    }

    /** Секунды считаются по скорости, с которой убывает перезарядка. */
    private static String remaining(Item item, float left) {
        double now = System.currentTimeMillis() / 1000.0;
        double[] first = started.get(item);
        if (first == null || left > first[0] + 0.01) {
            started.put(item, new double[]{left, now});
            return Math.round(left * 100) + "%";
        }
        if (now - first[1] < 0.3 || first[0] - left <= 0) return Math.round(left * 100) + "%";
        return String.format("%.1f с", left * (now - first[1]) / (first[0] - left));
    }

    private static void load() {
        try {
            String[] parts = Files.readString(CONFIG).trim().split(" ");
            x = Integer.parseInt(parts[0]);
            y = Integer.parseInt(parts[1]);
            sky = Math.floorMod(Integer.parseInt(parts[2]), SKY_NAMES.length);
            showCooldowns = Boolean.parseBoolean(parts[3]);
            showCompass = Boolean.parseBoolean(parts[4]);
            hit = Math.floorMod(Integer.parseInt(parts[5]), HIT_NAMES.length);
            neon = Boolean.parseBoolean(parts[6]);
        } catch (IOException | RuntimeException ignored) {
            // первый запуск: позиция по умолчанию
        }
    }

    static void save() {
        try {
            Files.writeString(CONFIG, x + " " + y + " " + sky + " " + showCooldowns + " " + showCompass + " " + hit + " " + neon);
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
            toggle(0, 0, () -> "Небо: " + SKY_NAMES[sky], () -> sky = (sky + 1) % SKY_NAMES.length);
            toggle(1, 0, () -> "Перезарядка: " + onOff(showCooldowns), () -> showCooldowns = !showCooldowns);
            toggle(0, 1, () -> "Компас: " + onOff(showCompass), () -> showCompass = !showCompass);
            toggle(1, 1, () -> "Цвет удара: " + HIT_NAMES[hit], () -> {
                hit = (hit + 1) % HIT_NAMES.length;
                paintHit();
            });
            toggle(0, 2, () -> mark == null ? "Метки нет" : "Убрать метку", () -> mark = null);
            toggle(1, 2, () -> "Неон-стиль: " + onOff(neon), () -> neon = !neon);
        }

        private void toggle(int column, int row, Supplier<String> label, Runnable action) {
            addDrawableChild(ButtonWidget.builder(Text.literal(label.get()), button -> {
                action.run();
                button.setMessage(Text.literal(label.get()));
            }).dimensions(width / 2 - 154 + column * 158, height / 2 - 20 + row * 24, 150, 20).build());
        }

        private static String onOff(boolean value) {
            return value ? "вкл" : "выкл";
        }

        @Override
        public void render(DrawContext context, int mouseX, int mouseY, float delta) {
            super.render(context, mouseX, mouseY, delta);
            context.drawCenteredTextWithShadow(textRenderer, "HolyWorld Мод. Квадратик можно перетащить, Esc: сохранить",
                    width / 2, height / 2 - 36, 0xFFFFD700);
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
