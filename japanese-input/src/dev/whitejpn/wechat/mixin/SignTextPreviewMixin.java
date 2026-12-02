package dev.whitejpn.wechat.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.whitejpn.chatime.ChatInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.client.renderer.tileentity.TileEntitySignRenderer", remap = false)
public abstract class SignTextPreviewMixin {
    @ModifyExpressionValue(method = "func_147500_a(Lnet/minecraft/tileentity/TileEntitySign;DDDF)V",
            at = @At(value = "FIELD", target = "Lnet/minecraft/tileentity/TileEntitySign;field_145915_a:[Ljava/lang/String;",
                    ordinal = 1), require = 1, remap = false)
    private String[] chatime$previewSignText(String[] lines) {
        return ChatInput.signLinesForRender(lines);
    }
}
