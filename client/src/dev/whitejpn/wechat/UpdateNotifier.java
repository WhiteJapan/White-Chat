package dev.whitejpn.wechat;

import cpw.mods.fml.common.FMLCommonHandler;
import java.io.*;
import java.lang.reflect.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/** Read public release metadata asynchronously; send a local, clickable chat notice. */
public final class UpdateNotifier {
    private static final long INTERVAL = TimeUnit.HOURS.toNanos(1);
    private static final int MAX_RESPONSE = 512 * 1024;
    private static final String CURRENT = readVersion();
    private static volatile ReleaseInfo available;
    private static volatile boolean running;
    private static String notified;
    private static long nextCheck;
    private static boolean checked, unavailable;
    private static Access access;

    private UpdateNotifier() {}

    public static String version() { return CURRENT; }

    public static void tick(Object minecraft) {
        if (unavailable || CURRENT.isEmpty()) return;
        try {
            if (access == null) access = new Access(minecraft.getClass());
            if (access.player.get(minecraft) == null) return;
            WhiteChatSettings.load();
            if (!WhiteChatSettings.updateNotifications()) return;
            long now = System.nanoTime();
            if (!running && (!checked || now - nextCheck >= 0)) {
                checked = true;
                nextCheck = now + INTERVAL;
                running = true;
                Thread worker = new Thread(UpdateNotifier::check, "WhiteChat release check");
                worker.setDaemon(true);
                worker.start();
            }
            ReleaseInfo release = available;
            if (release != null && (notified == null || ReleaseInfo.newer(release.version, notified))) {
                Object ingame = access.ingame.get(minecraft);
                if (ingame == null) return;
                Object chat = access.chat.invoke(ingame);
                if (chat == null) return;
                boolean ja = "ja_JP".equalsIgnoreCase(FMLCommonHandler.instance().getCurrentLanguage());
                String message = ja
                        ? "[WhiteChat] \u65b0\u3057\u3044\u30d0\u30fc\u30b8\u30e7\u30f3 v" + release.version + " \u304c\u516c\u958b\u3055\u308c\u307e\u3057\u305f\u3002\u30af\u30ea\u30c3\u30af\u3067\u78ba\u8a8d"
                        : "[WhiteChat] Version " + release.version + " is available. Click to view release.";
                Object component = access.text.newInstance(message);
                Object style = access.style.invoke(component);
                Object event = access.click.newInstance(access.openUrl, release.url());
                access.clickStyle.invoke(style, event);
                access.print.invoke(chat, component);
                notified = release.version;
            }
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            unavailable = true;
            System.err.println("[WhiteChat] Update notification unavailable: " + failure);
        }
    }

    private static void check() {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(ReleaseInfo.API).openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(5000);
            connection.setRequestProperty("User-Agent", "WhiteChat/" + CURRENT);
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            if (connection.getResponseCode() != 200) return;
            try (InputStream input = connection.getInputStream()) {
                ByteArrayOutputStream response = new ByteArrayOutputStream();
                byte[] bytes = new byte[4096];
                for (int count; (count = input.read(bytes)) != -1;) {
                    if (response.size() + count > MAX_RESPONSE) return;
                    response.write(bytes, 0, count);
                }
                ReleaseInfo release = ReleaseInfo.parse(new String(response.toByteArray(), StandardCharsets.UTF_8));
                available = release != null && ReleaseInfo.newer(release.version, CURRENT) ? release : null;
            }
        } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            // Offline, rate-limited, or unsupported runtime: never interrupt gameplay.
        } finally {
            if (connection != null) connection.disconnect();
            running = false;
        }
    }

    private static String readVersion() {
        try (InputStream input = UpdateNotifier.class.getResourceAsStream("/META-INF/whitechat-version.txt")) {
            if (input == null) return "";
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.US_ASCII))) {
                String version = reader.readLine();
                ReleaseInfo info = ReleaseInfo.of(version, false, false);
                return info == null ? "" : info.version;
            }
        } catch (IOException failure) { return ""; }
    }

    private static final class Access {
        final Field player, ingame;
        final Method chat, style, clickStyle, print;
        final Constructor<?> text, click;
        final Object openUrl;

        @SuppressWarnings({"unchecked","rawtypes"})
        Access(Class<?> minecraft) throws ReflectiveOperationException {
            player = ChatBridge.field(minecraft, "field_71439_g");
            ingame = ChatBridge.field(minecraft, "field_71456_v");
            chat = ChatBridge.method(ingame.getType(), "func_146158_b");
            Class<?> component = Class.forName("net.minecraft.util.IChatComponent");
            Class<?> textType = Class.forName("net.minecraft.util.ChatComponentText");
            Class<?> clickType = Class.forName("net.minecraft.event.ClickEvent");
            Class<?> action = Class.forName("net.minecraft.event.ClickEvent$Action");
            text = textType.getConstructor(String.class);
            click = clickType.getConstructor(action, String.class);
            openUrl = Enum.valueOf((Class) action, "OPEN_URL");
            style = ChatBridge.method(component, "func_150256_b");
            clickStyle = ChatBridge.method(style.getReturnType(), "func_150241_a", clickType);
            print = ChatBridge.method(chat.getReturnType(), "func_146227_a", component);
        }
    }
}
