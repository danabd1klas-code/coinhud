package com.example.freelook.mixin;

import com.example.freelook.FreeLookClient;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public class EntityMixin {
    // Мышь крутит камеру, а не персонажа
    @Inject(method = "changeLookDirection", at = @At("HEAD"), cancellable = true)
    private void freelook$turnCamera(double dx, double dy, CallbackInfo ci) {
        if (FreeLookClient.active && (Object) this == MinecraftClient.getInstance().player) {
            FreeLookClient.turn(dx, dy);
            ci.cancel();
        }
    }
}
