package dev.whitejpn.wechat;

import com.gtnewhorizon.gtnhmixins.IEarlyMixinLoader;
import cpw.mods.fml.relauncher.FMLLaunchHandler;
import cpw.mods.fml.relauncher.IFMLLoadingPlugin;

import java.io.File;
import java.util.Collections;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@IFMLLoadingPlugin.Name("WE Chat Suggestions")
@IFMLLoadingPlugin.MCVersion("1.7.10")
@IFMLLoadingPlugin.TransformerExclusions({"dev.whitejpn.wechat.ClientLoadingPlugin", "com.sun.jna."})
public final class ClientLoadingPlugin implements IFMLLoadingPlugin, IEarlyMixinLoader {
    @Override
    public String getMixinConfig() {
        return "mixins.wechatsuggestions.json";
    }

    @Override
    public List<String> getMixins(Set<String> loadedCoreMods) {
        if (!FMLLaunchHandler.side().isClient()) {
            return Collections.emptyList();
        }
        if (System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows")) {
            return Arrays.asList("GuiChatMixin", "GuiOptionsMixin", "WhiteChatScreenMixin", "CommandTextColorMixin",
                    "GuiChatEmojiMixin", "EmojiFontMixin",
                    "EditorScreenMixin", "TextFieldPreviewMixin",
                    "SignEditorPreviewMixin", "SignTextPreviewMixin", "ScreenTextInputMixin", "TextInputScreenChangeMixin");
        }
        return Arrays.asList("GuiChatMixin", "GuiOptionsMixin", "WhiteChatScreenMixin", "CommandTextColorMixin",
                    "GuiChatEmojiMixin", "EmojiFontMixin");
    }

    @Override
    public String[] getASMTransformerClass() {
        return new String[0];
    }

    @Override
    public String getModContainerClass() {
        return null;
    }

    @Override
    public String getSetupClass() {
        return null;
    }

    @Override
    public void injectData(Map<String, Object> data) {
        if (FMLLaunchHandler.side().isClient() && data.get("mcLocation") instanceof File) {
            File directory = (File) data.get("mcLocation");
            WhiteChatSettings.setGameDirectory(directory);
        }
    }

    @Override
    public String getAccessTransformerClass() {
        return null;
    }
}
