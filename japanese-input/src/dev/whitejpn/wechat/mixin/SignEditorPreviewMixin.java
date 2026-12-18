package dev.whitejpn.wechat.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.whitejpn.chatime.ChatInput;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(targets = "net.minecraft.client.gui.inventory.GuiEditSign", remap = false)
public abstract class SignEditorPreviewMixin {
    // The dispatcher call can be replaced by other mods. Scope the preview to the
    // screen draw instead. ChatInput also checks the identity of the sign's lines.
    @WrapMethod(method = "func_73863_a(IIF)V", require = 0, remap = false)
    private void chatime$drawSign(int mouseX, int mouseY, float partialTicks, Operation<Void> original) {
        ChatInput.renderSign(this, () -> original.call(mouseX, mouseY, partialTicks));
    }
}
