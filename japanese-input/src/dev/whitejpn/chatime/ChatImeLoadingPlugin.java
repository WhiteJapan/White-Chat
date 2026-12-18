package dev.whitejpn.chatime;

import com.gtnewhorizon.gtnhmixins.IEarlyMixinLoader;
import cpw.mods.fml.relauncher.FMLLaunchHandler;
import cpw.mods.fml.relauncher.IFMLLoadingPlugin;

import java.util.Collections;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@IFMLLoadingPlugin.Name("Japanese Chat Input")
@IFMLLoadingPlugin.MCVersion("1.7.10")
@IFMLLoadingPlugin.TransformerExclusions({"dev.whitejpn.chatime.ChatImeLoadingPlugin", "com.sun.jna."})
public final class ChatImeLoadingPlugin implements IFMLLoadingPlugin, IEarlyMixinLoader {
    @Override
    public String getMixinConfig() {
        return "mixins.japanesechatinput.json";
    }

    @Override
    public List<String> getMixins(Set<String> loadedCoreMods) {
        if (FMLLaunchHandler.side().isClient()
                && System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows")) {
            return Arrays.asList("EditorScreenMixin", "TextFieldPreviewMixin",
                    "SignEditorPreviewMixin", "SignTextPreviewMixin", "ScreenTextInputMixin", "TextInputScreenChangeMixin");
        }
        return Collections.emptyList();
    }

    @Override public String[] getASMTransformerClass() { return new String[0]; }
    @Override public String getModContainerClass() { return null; }
    @Override public String getSetupClass() { return null; }
    @Override public void injectData(Map<String, Object> data) { }
    @Override public String getAccessTransformerClass() { return null; }
}
