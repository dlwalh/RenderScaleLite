package com.example.renderscalelite.mixin;

import com.example.renderscalelite.RenderScaleLite;
import net.minecraft.client.MinecraftClient;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {

    // Chay dau moi khung hinh: chinh kich thuoc framebuffer chinh theo render scale.
    @Inject(method = "render(Z)V", at = @At("HEAD"))
    private void renderscalelite$applyScale(boolean tick, CallbackInfo ci) {
        try {
            RenderScaleLite.update((MinecraftClient) (Object) this);
        } catch (Throwable t) {
            // Neu co loi thi tu tat mod de game khong crash lien tuc.
            RenderScaleLite.disableAfterError(t);
        }
    }
}
