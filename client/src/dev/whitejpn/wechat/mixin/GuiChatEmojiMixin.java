package dev.whitejpn.wechat.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import dev.whitejpn.wechat.ChatEmoji;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(targets = "net.minecraft.client.gui.GuiNewChat", remap = false)
public abstract class GuiChatEmojiMixin {
    @WrapMethod(method = "func_146230_a(I)V", remap = false)
    private void whitechat$drawChat(int updateCounter, Operation<Void> original) {
        ChatEmoji.drawReceivedChat(() -> original.call(updateCounter));
    }

    @ModifyExpressionValue(method = "func_146237_a(Lnet/minecraft/util/IChatComponent;IIZ)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/IChatComponent;func_150261_e()Ljava/lang/String;"),
            require = 0, remap = false)
    private String whitechat$replaceEmojiBeforeWrapping(String text) {
        return ChatEmoji.glyphs(text, true);
    }
}
