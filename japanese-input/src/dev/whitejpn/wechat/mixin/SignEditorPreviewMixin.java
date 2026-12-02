package dev.whitejpn.wechat.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.whitejpn.chatime.ChatInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;

@Mixin(targets = "net.minecraft.client.gui.inventory.GuiEditSign", remap = false)
public abstract class SignEditorPreviewMixin {
    @WrapOperation(method = "func_73863_a(IIF)V", at = @At(value = "INVOKE", target =
            "Lnet/minecraft/client/renderer/tileentity/TileEntityRendererDispatcher;func_147549_a(Lnet/minecraft/tileentity/TileEntity;DDDF)V"),
            require = 1, remap = false)
    private void chatime$drawSign(@Coerce Object dispatcher, @Coerce Object sign, double x, double y, double z,
                                 float delta, Operation<Void> original) {
        ChatInput.renderSign(this, () -> original.call(dispatcher, sign, x, y, z, delta));
    }
}
