package dev.whitejpn.wechat.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.whitejpn.chatime.ChatInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

@Mixin(targets = "net.minecraft.client.renderer.EntityRenderer", remap = false)
public abstract class ScreenTextInputMixin {
    @WrapOperation(method = "func_78480_b(F)V", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/gui/GuiScreen;func_73863_a(IIF)V"), remap = false)
    private void chatime$observeScreen(@Coerce Object screen, int mouseX, int mouseY, float partialTicks,
                                      Operation<Void> original) {
        ChatInput.beginScreenDraw(screen);
        try {
            original.call(screen, mouseX, mouseY, partialTicks);
        } finally {
            ChatInput.endScreenDraw(screen);
        }
    }
}
