package dev.whitejpn.wechat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class CommandSyntax {
    private static final Pattern WORD = Pattern.compile("\\S+");
    private static final Pattern NUMBER = Pattern.compile("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?");
    private static final Pattern INTEGER = Pattern.compile("[+-]?[0-9]+");
    private static final Pattern SELECTOR = Pattern.compile("@[par](?:\\[[^\\]]*\\])?");
    private static final Pattern SELECTOR_PREFIX = Pattern.compile("@(?:[par](?:\\[[^\\]]*)?)?");
    private static final char[] COLORS = {'b', 'e', 'a', 'd', '6'};
    private static final String MODES = "@ci:survival|creative|adventure|s|c|a|0|1|2";
    private static final String RULES = "commandBlockOutput|doDaylightCycle|doFireTick|doMobLoot|doMobSpawning|doTileDrops|keepInventory|mobGriefing|naturalRegeneration";
    private static final String EFFECT_IDS = "1|2|3|4|5|6|7|8|9|10|11|12|13|14|15|16|17|18|19|20|21|22|23";
    private static final String ENCHANTMENT_IDS = "0|1|2|3|4|5|6|7|16|17|18|19|20|21|32|33|34|35|48|49|50|51|61|62";
    private static final String BOOLEAN = "true|false|1|0";
    private static final String COLORS_17 = "black|dark_blue|dark_green|dark_aqua|dark_red|dark_purple|gold|gray|dark_gray|blue|green|aqua|red|light_purple|yellow|white|reset";
    private static final Map<String, String[][]> COMMANDS = new HashMap<>();

    static {
        add("kill toggledownfall seed list publish stop save-off save-on", "");
        add("save-all", "flush");
        add("gamemode", MODES + " @player");
        add("defaultgamemode", MODES);
        add("difficulty", "@ci:peaceful|easy|normal|hard|p|e|n|h|0|1|2|3");
        add("time", "set day|night", "set|add @nonnegative");
        add("weather", "@ci:clear|rain|thunder @weatherSeconds");
        add("xp", "@xp @player");
        add("tp", "@player", "@player @player", "@coord @coord @coord", "@player @coord @coord @coord");
        add("give", "@player @id @stack @int @nbt...");
        add("clear", "@player @id @nonnegative");
        add("effect", "@player clear", "@player @effectId @effectSeconds @amplifier");
        add("enchant", "@player @enchantmentId @positive");
        add("me say", "@text...");
        add("tell msg w", "@player @text...");
        add("tellraw", "@player @nbt...");
        add("help ?", "@command");
        add("debug", "start|stop");
        add("spawnpoint", "@player @int @spawnY @int");
        add("setworldspawn", "@int @spawnY @int");
        add("gamerule", "@rule @ruleValue");
        add("testfor", "@player");
        add("spreadplayers", "@number @number @number @number " + BOOLEAN + " @player...");
        add("playsound", "@id @player @coord @coord @coord @number @number @number");
        add("achievement", "@ci:give @achievement @player");
        add("summon", "@id @coord @coord @coord @nbt...");
        add("setblock", "@coord @coord @coord @id @blockData replace|destroy|keep @nbt...");
        add("testforblock", "@coord @coord @coord @id @testBlockData @nbt...");
        add("op deop pardon", "@player");
        add("ban ban-ip kick", "@player @text...");
        add("pardon-ip", "@id");
        add("banlist", "ips|players");
        add("whitelist", "on|off|list|reload", "add|remove @player");
        add("setidletimeout", "@nonnegative");
        add("netstat", "hottest-read|hottest-write|most-read|most-write|total-read-count|total-write-count|read-count|write-count",
                "packet-read|packet-write @int");
        add("scoreboard", "@ci:objectives @ci:list", "@ci:objectives @ci:add @id @id @text...",
                "@ci:objectives @ci:remove @id", "@ci:objectives @ci:setdisplay @ci:list|sidebar|belowName @id",
                "@ci:players @ci:list @player", "@ci:players @ci:set @player @id @int",
                "@ci:players @ci:add|remove @player @id @nonnegative",
                "@ci:players @ci:reset @player", "@ci:teams @ci:list|remove|empty @id", "@ci:teams @ci:add @id @text...",
                "@ci:teams @ci:join @id @player...", "@ci:teams @ci:leave @player...",
                "@ci:teams @ci:option @id @ci:color @ci:" + COLORS_17,
                "@ci:teams @ci:option @id @ci:friendlyfire|seeFriendlyInvisibles @ci:true|false");
    }

    private static void add(String names, String... alternatives) {
        String[][] branches = new String[alternatives.length][];
        for (int i = 0; i < branches.length; i++) {
            branches[i] = alternatives[i].isEmpty() ? new String[0] : alternatives[i].split(" ");
        }
        for (String name : names.split(" ")) {
            COMMANDS.put(name, branches);
        }
    }

    static List<String> suggestions(String before, String prefix) {
        Matcher words = WORD.matcher(before);
        if (!words.find()) {
            return Collections.emptyList();
        }
        String[][] forms = forms(words.group());
        if (forms == null) {
            return Collections.emptyList();
        }
        List<String[]> branches = new ArrayList<>();
        Collections.addAll(branches, forms);
        int arg = 0;
        while (words.find()) {
            String value = words.group();
            int index = arg++;
            branches.removeIf(branch -> !matches(spec(branch, index), value, false));
        }
        Set<String> result = new LinkedHashSet<>();
        for (String[] branch : branches) {
            String type = spec(branch, arg);
            if ("@coord".equals(type)) {
                for (int i = arg; i < branch.length && "@coord".equals(branch[i]); i++) {
                    offer(result, prefix, i == arg ? "~" : String.join(" ", Collections.nCopies(i - arg + 1, "~")));
                }
            } else if (type != null) {
                for (String value : options(type).split("\\|")) {
                    if (value.isEmpty()) continue;
                    offer(result, prefix, value);
                }
            }
        }
        return new ArrayList<>(result);
    }

    private static String options(String type) {
        if (type.startsWith("@ci:")) {
            return type.substring(4);
        }
        switch (type) {
            case "@player":
            case "@player...": return "@p|@a|@r";
            case "@effectId": return EFFECT_IDS;
            case "@effectSeconds": return "0|10|30|60";
            case "@amplifier": return "0|1|2|3|4";
            case "@enchantmentId": return ENCHANTMENT_IDS;
            case "@achievement": return "*";
            case "@rule": return RULES;
            case "@ruleValue": return "true|false";
            default: return type.startsWith("@") ? "" : type;
        }
    }

    private static void offer(Set<String> result, String prefix, String value) {
        if (value.regionMatches(true, 0, prefix, 0, prefix.length())) {
            result.add(value);
        }
    }

    static char[] colors(String text, boolean unknownName) {
        char[] colors = new char[text.length()];
        Matcher words = WORD.matcher(text);
        if (!text.startsWith("/") || !words.find()) {
            return colors;
        }
        String[][] forms = forms(words.group());
        if (unknownName && forms == null) {
            paint(colors, words.start(), words.end(), 'c');
        }
        List<String[]> branches = new ArrayList<>();
        if (forms != null) {
            Collections.addAll(branches, forms);
        }
        int arg = 0;
        while (words.find()) {
            int index = arg++;
            String value = words.group();
            if (forms == null) {
                if (text.startsWith("//") && (value.startsWith("-") || value.indexOf('[') >= 0)) {
                    paint(colors, words.start(), words.end(), 'b');
                }
                continue;
            }
            boolean partial = words.end() == text.length();
            branches.removeIf(branch -> !matches(spec(branch, index), value, partial));
            paint(colors, words.start(), words.end(), branches.isEmpty() ? 'c' : COLORS[index % COLORS.length]);
        }
        return colors;
    }

    private static void paint(char[] colors, int start, int end, char color) {
        java.util.Arrays.fill(colors, start, end, color);
    }

    private static String[][] forms(String head) {
        if (!head.startsWith("/") || head.startsWith("//")) {
            return null;
        }
        String name = head.substring(1);
        if (name.startsWith("minecraft:")) {
            name = name.substring("minecraft:".length());
        }
        return COMMANDS.get(name);
    }

    private static String spec(String[] branch, int index) {
        if (index < branch.length) {
            return branch[index];
        }
        String last = branch.length == 0 ? "" : branch[branch.length - 1];
        return last.endsWith("...") ? last : null;
    }

    private static boolean matches(String type, String value, boolean partial) {
        if (type == null) {
            return false;
        }
        switch (type) {
            case "@coord":
                if (value.startsWith("~")) {
                    value = value.substring(1);
                    if (value.isEmpty()) return true;
                }
                // Fall through to numeric syntax.
            case "@number":
                return (NUMBER.matcher(value).matches() && Double.isFinite(Double.parseDouble(value)))
                        || (partial && value.matches("[+-]?\\.?|[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)[eE][+-]?"));
            case "@xp":
                boolean levels = value.endsWith("L") || value.endsWith("l");
                return integer(levels ? value.substring(0, value.length() - 1) : value,
                        levels || partial ? Integer.MIN_VALUE : 0, Integer.MAX_VALUE, partial && !levels);
            case "@int": return integer(value, Integer.MIN_VALUE, Integer.MAX_VALUE, partial);
            case "@nonnegative": return integer(value, 0, Integer.MAX_VALUE, partial);
            case "@positive": return integer(value, 1, Integer.MAX_VALUE, partial);
            case "@effectId": return integer(value, 1, Integer.MAX_VALUE, partial);
            case "@enchantmentId": return integer(value, 0, Integer.MAX_VALUE, partial);
            case "@effectSeconds": return integer(value, 0, 1000000, partial);
            case "@weatherSeconds": return integer(value, 1, 1000000, partial);
            case "@amplifier": return integer(value, 0, 255, partial);
            case "@stack": return integer(value, 1, 64, partial);
            case "@spawnY": return integer(value, 0, 256, partial);
            case "@blockData": return integer(value, 0, 15, partial);
            case "@testBlockData": return integer(value, -1, 15, partial);
            case "@player":
            case "@player...":
                return value.startsWith("@")
                        ? SELECTOR.matcher(value).matches() || (partial && SELECTOR_PREFIX.matcher(value).matches())
                        : !value.startsWith("~");
            case "@text...":
            case "@nbt...":
            case "@id":
            case "@command":
            case "@achievement":
            case "@rule":
            case "@ruleValue":
                return true;
            default:
                boolean ignoreCase = type.startsWith("@ci:");
                for (String choice : options(type).split("\\|")) {
                    if ((partial || choice.length() == value.length())
                            && choice.regionMatches(ignoreCase, 0, value, 0, value.length())) {
                        return true;
                    }
                }
                return false;
        }
    }

    private static boolean integer(String value, int min, int max, boolean partial) {
        if (!INTEGER.matcher(value).matches()) {
            return partial && (value.equals("+") || (min < 0 && value.equals("-")));
        }
        try {
            int number = Integer.parseInt(value);
            return number >= min && number <= max;
        } catch (NumberFormatException overflow) {
            return false;
        }
    }
}
