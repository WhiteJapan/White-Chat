package dev.whitejpn.wechat;

import java.lang.reflect.Method;
import java.util.regex.Pattern;

/** Strict numeric release comparison; never trust a URL taken from the API response. */
final class ReleaseInfo {
    static final String RELEASES = "https://github.com/WhiteJapan/White-Chat/releases";
    static final String API = "https://api.github.com/repos/WhiteJapan/White-Chat/releases/latest";
    private static final Pattern VERSION = Pattern.compile("v?[0-9]{1,9}\\.[0-9]{1,9}(?:\\.[0-9]{1,9})?");
    final String tag;
    final String version;

    private ReleaseInfo(String tag) {
        this.tag = tag;
        this.version = tag.startsWith("v") ? tag.substring(1) : tag;
    }

    String url() { return RELEASES + "/tag/" + tag; }

    static ReleaseInfo of(String tag, boolean draft, boolean prerelease) {
        return !draft && !prerelease && tag != null && VERSION.matcher(tag).matches() ? new ReleaseInfo(tag) : null;
    }

    static int compare(String left, String right) {
        int[] a = parts(left), b = parts(right);
        if (a == null || b == null) return 0;
        for (int i = 0; i < 3; i++) {
            int c = Integer.compare(a[i], b[i]);
            if (c != 0) return c;
        }
        return 0;
    }

    static boolean newer(String candidate, String current) {
        return parts(candidate) != null && parts(current) != null && compare(candidate, current) > 0;
    }

    private static int[] parts(String version) {
        if (version == null || !VERSION.matcher(version).matches()) return null;
        String[] values = version.replaceFirst("^v", "").split("\\.");
        int[] result = new int[3];
        for (int i = 0; i < values.length; i++) result[i] = Integer.parseInt(values[i]);
        return result;
    }

    static ReleaseInfo parse(String json) throws ReflectiveOperationException {
        // Minecraft 1.7.10 already includes Gson; avoid bundling or pinning another version.
        Class<?> parser = Class.forName("com.google.gson.JsonParser");
        Object element = parser.getMethod("parse", String.class).invoke(parser.getConstructor().newInstance(), json);
        Object object = element.getClass().getMethod("getAsJsonObject").invoke(element);
        Method get = object.getClass().getMethod("get", String.class);
        Object tag = get.invoke(object, "tag_name");
        Object draft = get.invoke(object, "draft");
        Object pre = get.invoke(object, "prerelease");
        if (tag == null || draft == null || pre == null) return null;
        return of((String) tag.getClass().getMethod("getAsString").invoke(tag),
                (Boolean) draft.getClass().getMethod("getAsBoolean").invoke(draft),
                (Boolean) pre.getClass().getMethod("getAsBoolean").invoke(pre));
    }
}
