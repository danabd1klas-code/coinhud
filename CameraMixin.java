package com.example.freelook.mixin;

import com.example.freelook.FreeLookClient;
import net.minecraft.client.render.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(Camera.class)
public class CameraMixin {
    @ModifyArgs(method = "update",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/Camera;setRotation(FF)V"))
    private void freelook$rotation(Args args) {
        if (FreeLookClient.active) {
            args.set(0, FreeLookClient.yaw);
            args.set(1, FreeLookClient.pitch);
        }
    }
}
