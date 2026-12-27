package ru.coinhud.mixin;

import net.minecraft.client.render.Camera;
import net.minecraft.client.render.SkyRendering;
import net.minecraft.client.render.state.SkyRenderState;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.coinhud.CoinHud;

@Mixin(SkyRendering.class)
public class SkyMixin {
    @Inject(method = "updateRenderState", at = @At("TAIL"))
    private void coinhud$color(ClientWorld world, float tickProgress, Camera camera,
                               SkyRenderState state, CallbackInfo info) {
        int color = CoinHud.skyColor();
        if (color >= 0) state.skyColor = 0xFF000000 | color;
        if (CoinHud.brightStars()) state.starBrightness = 1.0f;
    }
}
