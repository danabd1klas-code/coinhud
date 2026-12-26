package ru.coinhud;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

public class MoveScreen extends Screen {
    private boolean dragging;
    private int offsetX, offsetY;

    public MoveScreen() {
        super(Text.literal("Позиция курса"));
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
                && click.y() >= CoinHud.y && click.y() <= CoinHud.y + 16) {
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
        CoinHud.y = Math.max(0, Math.min((int) click.y() - offsetY, height - 16));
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
