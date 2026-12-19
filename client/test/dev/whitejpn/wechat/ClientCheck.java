package dev.whitejpn.wechat;

public final class ClientCheck {
    public static void main(String[] args) throws java.io.IOException {
        assert ReleaseInfo.newer("v2.3.10", "2.3.9");
        assert ReleaseInfo.newer("3.0", "2.99.99");
        assert !ReleaseInfo.newer("v2.3", "2.3.0");
        assert !ReleaseInfo.newer("2.3", "2.3.8");
        assert !ReleaseInfo.newer("2.3.9-beta", "2.3.8");
        assert ReleaseInfo.of("v2.3.9", false, false).url().equals("https://github.com/WhiteJapan/White-Chat/releases/tag/v2.3.9");
        assert ReleaseInfo.of("v2.3.9", true, false) == null;
        assert ReleaseInfo.of("v2.3.9", false, true) == null;
        assert ReleaseInfo.of("https://bad.example", false, false) == null;
        try {
            Class<?> windowIme = Class.forName("dev.whitejpn.chatime.WindowIme", false, ClientCheck.class.getClassLoader());
            java.lang.reflect.Field shadow = windowIme.getDeclaredField("getWindow");
            assert shadow.getType() == java.lang.reflect.Method.class;
            assert java.lang.reflect.Modifier.isFinal(shadow.getModifiers());
            assert windowIme.getDeclaredMethod("attach").getReturnType() == boolean.class;
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError("CrossTie Beta1 WindowIme contract missing", failure);
        }
        assert TomImeCompat.isPrintableSdlKey('a', 0, 0x100);
        assert TomImeCompat.isPrintableSdlKey(' ', 0, 0x100);
        assert !TomImeCompat.isPrintableSdlKey('a', 0x100, 0x100);
        assert !TomImeCompat.isPrintableSdlKey(13, 0, 0x100);
        assert !TomImeCompat.rejectRawCharacter('a', 30); // no TOM native session
        assert ImeProvider.resolve("", true, true, true, true, true) == ImeProvider.WHITECHAT;
        assert ImeProvider.resolve("", false, false, true, true, true) == ImeProvider.TOM;
        assert ImeProvider.resolve("", false, true, false, true, true) == ImeProvider.LWJGL3IFY;
        assert ImeProvider.resolve("", false, true, true, true, true) == ImeProvider.NONE;
        assert ImeProvider.resolve("TOM", true, true, false, false, true) == ImeProvider.NONE;
        assert ImeProvider.resolve("LWJGL3IFY", true, true, false, true, false) == ImeProvider.NONE;
        assert ImeProvider.WHITECHAT.whiteChat() && ImeProvider.WHITECHAT.suppressSdl() && ImeProvider.WHITECHAT.suppressTom();
        assert !ImeProvider.TOM.whiteChat() && ImeProvider.TOM.suppressSdl() && !ImeProvider.TOM.suppressTom();
        assert !ImeProvider.LWJGL3IFY.whiteChat() && !ImeProvider.LWJGL3IFY.suppressSdl() && ImeProvider.LWJGL3IFY.suppressTom();
        assert !ImeProvider.NONE.whiteChat() && ImeProvider.NONE.suppressSdl() && ImeProvider.NONE.suppressTom();
        assert KeyboardTextRestriction.rawText('A').equals("A");
        assert KeyboardTextRestriction.rawText('/').equals("/");
        assert KeyboardTextRestriction.rawText(' ').equals(" ");
        assert KeyboardTextRestriction.rawText((char) 0x65e5).isEmpty();
        assert KeyboardTextRestriction.rawText((char) 22).isEmpty();
        KeyboardTextRestriction.setEnabled(true);
        String japanese = "\u65e5\u672c\u8a9e";
        assert KeyboardTextRestriction.filterWrite(japanese).equals(japanese); // programmatic text
        KeyboardTextRestriction.Scope previous = KeyboardTextRestriction.enter('a');
        try {
            assert KeyboardTextRestriction.filterWrite("A" + japanese + "1").equals("A1");
            assert KeyboardTextRestriction.filterWrite(japanese).isEmpty();
            KeyboardTextRestriction.Scope nativeCommit = KeyboardTextRestriction.enterNativeCommit();
            try { assert KeyboardTextRestriction.filterWrite(japanese).equals(japanese); }
            finally { KeyboardTextRestriction.exit(nativeCommit); }
            KeyboardTextRestriction.Scope paste = KeyboardTextRestriction.enter((char) 22);
            try {
                assert KeyboardTextRestriction.filterWrite(japanese).equals(japanese);
                KeyboardTextRestriction.Scope nested = KeyboardTextRestriction.enter('v');
                try { assert KeyboardTextRestriction.filterWrite(japanese).equals(japanese); }
                finally { KeyboardTextRestriction.exit(nested); }
            } finally { KeyboardTextRestriction.exit(paste); }
            assert KeyboardTextRestriction.filterWrite(japanese).isEmpty();
        } finally { KeyboardTextRestriction.exit(previous); }
        assert KeyboardTextRestriction.filterWrite(japanese).equals(japanese);
        KeyboardTextRestriction.setEnabled(false);
        previous = KeyboardTextRestriction.enter('a');
        try { assert KeyboardTextRestriction.filterWrite(japanese).equals(japanese); }
        finally { KeyboardTextRestriction.exit(previous); }


        try (java.io.BufferedReader index = new java.io.BufferedReader(new java.io.InputStreamReader(
                ClientCheck.class.getResourceAsStream("/META-INF/whitechat-emoji-index.txt"),
                java.nio.charset.StandardCharsets.US_ASCII))) {
            int count = 0;
            for (String file = index.readLine(); file != null; file = index.readLine()) {
                StringBuilder unicode = new StringBuilder();
                for (String codepoint : file.split("-")) {
                    unicode.appendCodePoint(Integer.parseInt(codepoint, 16));
                }
                String mapped = ChatEmoji.glyphs(unicode.toString());
                assert mapped.length() == 1 && ChatEmoji.isGlyph(mapped.charAt(0)) : file;
                assert ChatEmoji.assetName(mapped.charAt(0)).equals(file) : file;
                count++;
            }
            assert count == 4009;
        }
        String plainChat = "\u00a7aTest chat";
        assert ChatEmoji.glyphs(plainChat) == plainChat;
        String thumb = ChatEmoji.glyphs("\ud83d\udc4d");
        String joy = ChatEmoji.glyphs("\ud83d\ude02");
        String heart = ChatEmoji.glyphs("\u2764\ufe0f");
        assert ChatEmoji.glyphs("\u00a7a\ud83d\udc4d\ud83d\ude02\u2764\ufe0f").equals("\u00a7a" + thumb + joy + heart);
        assert ChatEmoji.assetName(thumb.charAt(0)).equals("1f44d");
        assert ChatEmoji.assetName(ChatEmoji.glyphs("\ud83d\ude22").charAt(0)).equals("1f622");
        assert ChatEmoji.assetName(ChatEmoji.glyphs("\ud83e\udd14").charAt(0)).equals("1f914");
        assert ChatEmoji.assetName(ChatEmoji.glyphs("\ud83d\udc4d\ud83c\udffd").charAt(0)).equals("1f44d-1f3fd");
        assert ChatEmoji.assetName(ChatEmoji.glyphs("\ud83c\uddef\ud83c\uddf5").charAt(0)).equals("1f1ef-1f1f5");
        assert ChatEmoji.assetName(ChatEmoji.glyphs("1\ufe0f\u20e3").charAt(0)).equals("31-20e3");
        String astronaut = "\ud83d\udc69\u200d\ud83d\ude80";
        String astronautGlyph = ChatEmoji.glyphs(astronaut);
        assert astronautGlyph.length() == 1;
        assert ChatEmoji.assetName(astronautGlyph.charAt(0)).equals("1f469-200d-1f680");
        assert ChatEmoji.trimInput("X" + astronaut + "Z", value -> value.substring(0, 2)).equals("X" + astronaut);
        assert ChatEmoji.glyphs("\u2764\ufe0e").equals("\u2764\ufe0e");
        assert ChatEmoji.glyphs(":thumbsup::joy: :+1:", true).equals(thumb + joy + " " + thumb);
        assert ChatEmoji.glyphs(":+1:", true).equals(thumb);
        assert ChatEmoji.assetName(ChatEmoji.glyphs(":wave:", true).charAt(0)).equals("1f44b");
        assert ChatEmoji.assetName(ChatEmoji.glyphs(":jp:", true).charAt(0)).equals("1f1ef-1f1f5");
        assert ChatEmoji.glyphs("https://site/:joy: <:joy:123>", true).equals("https://site/:joy: <:joy:123>");
        assert ChatEmoji.glyphs("<:train_1:123456789012345678>").equals("<:train_1:123456789012345678>");
        assert ChatEmoji.glyphs("\u00a77[\u00a79Discord\u00a77] Test :+1:", true).equals("\u00a77[\u00a79Discord\u00a77] Test " + thumb);
        assert ChatEmoji.drawAlpha(0x00e0e0e0) == 1f;
        assert ChatEmoji.drawAlpha(0x80ffffff) == 128f / 255f;
        assert ChatEmoji.fallbackNames("X" + thumb + joy).equals("X:thumbsup::joy:");
        ChatCompletionCore state = new ChatCompletionCore();
        ChatCompletionCore emoji = new ChatCompletionCore();
        emoji.update("hi :cry", 7, 0, true);
        assert emoji.candidates().contains(":cry:");
        assert emoji.request(0, true) == null;
        emoji.select(emoji.candidates().indexOf(":cry:"));
        assert emoji.accept(0, false).text.equals("hi \ud83d\ude22");
        emoji.update("hi :cry", 7, 1, true);
        emoji.update("hi :cry", 7, 2, false);
        assert emoji.candidates().isEmpty();
        emoji.update("//set sto", 9, 3, false);
        assert emoji.isActive() && !emoji.completingEmoji();
        state.update("hello", 5, 0);
        assert state.request(500, true) == null;
        state.update("//set bla", 9, 600);
        assert state.request(600, false).equals("//set bla");

        state.update("//set black", 11, 800);
        assert state.request(1000, false) == null;
        assert state.receive(new String[] {"blackstone"});
        assert state.candidates().isEmpty();
        assert state.request(1025, false).equals("//set black");
        assert state.receive(new String[] {"WhiteJPN", "black_concrete", "black_wool", "black_wool"});
        assert state.candidates().size() == 2;
        state.move(1);
        ChatCompletionCore.Replacement wool = state.accept(1050, false);
        assert wool.text.equals("//set black_wool") && wool.cursor == 16;
        state.update(wool.text, wool.cursor, 1060);
        assert state.request(1500, false) == null;
        ChatCompletionCore.Replacement concrete = state.accept(1501, false);
        assert concrete.text.equals("//set black_concrete");
        state.update(concrete.text, concrete.cursor, 1502);
        assert state.accept(1503, true).text.equals("//set black_wool");

        String replace = "//replace blxack stone";
        state.update(replace, 12, 1600);
        assert state.request(1800, false).equals("//replace bl");
        assert state.receive(new String[] {"black_wool"});
        assert state.accept(1801, false).text.equals("//replace black_wool stone");

        state.update("//paste -am !birch_slab[type=", 29, 1900);
        assert state.request(2150, false).equals("//paste -am !birch_slab[type=");
        assert state.receive(new String[] {"!birch_slab[type=top]", "!birch_slab[type=bottom]"});
        state.dismiss();
        assert state.candidates().isEmpty();

        state.update("//set h10", 9, 2600);
        assert state.request(2800, false).equals("//set h10");
        assert state.receive(new String[] {"h10bm:"});
        ChatCompletionCore.Replacement namespace = state.accept(2801, false);
        assert namespace.text.equals("//set h10bm:");
        assert state.request(3050, false).equals("//set h10bm:");

        ChatCompletionCore syntax = new ChatCompletionCore();
        syntax.update("//se", 4, 0);
        assert syntax.request(175, false).equals("//se");
        assert syntax.receive(new String[] {"/set"});
        assert syntax.accept(176, false).text.equals("//set ");
        syntax.update("//paste -", 9, 250);
        assert syntax.request(425, false).equals("//paste -");
        assert syntax.receive(new String[] {"-e", "-m"});
        ChatCompletionCore.Replacement mask = syntax.accept(426, true);
        assert mask.text.equals("//paste -m ");
        syntax.update(mask.text, mask.cursor, 430);
        assert syntax.request(510, false).equals("//paste -m ");
        assert syntax.receive(new String[] {"#existing", "oak_log", "birch_log"});
        assert syntax.candidates().contains("birch_log");
        syntax.update("//paste -m black", 16, 500);
        assert syntax.request(675, false).equals("//paste -m black");

        MockScreen screen = new MockScreen();
        ChatCompletionCore bridged = new ChatCompletionCore();
        ChatBridge bridge = ChatBridge.forScreen(screen);
        bridge.sync(screen, bridged, 0);
        bridge.send(screen, bridged.request(175, false));
        assert screen.received.equals("//set black~wechat");
        assert bridged.receive(new String[] {"black_concrete", "black_wool"});
        bridge.draw(screen, bridged);
        assert screen.field_146289_q.rows == 3;
        assert bridge.candidateAt(screen, bridged, 40, 199) == 0;
        assert bridge.candidateAt(screen, bridged, 40, 212) == 1;
        assert bridge.candidateAt(screen, bridged, 2, 212) == -1;
        bridge.apply(screen, bridged.accept(220, bridge.isShiftDown()));
        assert screen.field_146415_a.text.equals("//set black_concrete");
        assert screen.field_146415_a.cursor == 20;
        bridge.sync(screen, bridged, 230);
        bridge.apply(screen, bridged.accept(240, false));
        assert screen.field_146415_a.text.equals("//set black_wool");
        bridged.dismiss();
        bridge.sync(screen, bridged, 250);
        assert bridged.candidates().isEmpty() && bridged.request(500, false) == null;

        ChatCompletionCore singleSlash = new ChatCompletionCore();
        singleSlash.update("/gam", 4, 0);
        assert singleSlash.request(175, false).equals("/gam");
        assert singleSlash.receive(new String[] {"/gamemode", "/gamerule"});
        assert singleSlash.inlineSuffix().equals("emode");
        assert singleSlash.accept(176, false).text.equals("/gamemode ");

        ChatCompletionCore mod = new ChatCompletionCore();
        mod.update("/", 1, 0);
        assert mod.request(0, false).equals("/");
        mod.receiveClientMatches(new String[] {"\u00a7e/rtm:train\u00a7r", "\u00a7e/railmap\u00a7r"});
        assert mod.candidates().contains("/rtm:train");
        assert mod.receive(new String[] {"/rtm:train", "/railserver"});
        assert mod.candidates().size() == 3;
        mod.update("/rtm:t", 6, 100);
        assert mod.inlineSuffix().equals("rain");
        assert mod.accept(101, false).text.equals("/rtm:train ");
        assert mod.candidates().isEmpty();
        assert mod.request(102, false).equals("/rtm:train ");
        mod.receiveClientMatches(new String[] {"\u00a7elocalarg\u00a7r"});
        assert mod.candidates().contains("localarg");
        assert mod.receive(new String[] {"serverarg"});
        assert mod.candidates().contains("localarg") && mod.candidates().contains("serverarg");
        mod.update("/rtm:train localarg ", 20, 200);
        assert mod.candidates().isEmpty();

        ChatCompletionCore scroll = new ChatCompletionCore();
        scroll.update("/give player it", 15, 0);
        assert scroll.request(175, false).equals("/give player it");
        assert scroll.receive(new String[] {"it1", "it2", "it3", "it4", "it5", "it6", "it7", "it8", "it9", "it10", "it11", "it12"});
        assert scroll.candidates().size() == 12;
        scroll.scroll(2);
        assert scroll.firstVisible() == 2;
        scroll.select(11);
        assert scroll.accept(180, false).text.equals("/give player it12");
        scroll.move(1);
        assert scroll.selected() == 0 && scroll.firstVisible() == 0;
        checkStableSuggestions();
        checkSlabSuggestions();
        checkVanillaSyntax();
        checkCommandHistory();
        checkCaseInsensitiveCompletion();
        assert WhiteChatSettings.parseColor("#315A65", 0) == 0xff315a65;
        assert WhiteChatSettings.parseColor("#80315A65", 0) == 0x80315a65;
        assert WhiteChatSettings.parseColor("#00315A65", 0) == 0x00315a65;
        assert WhiteChatSettings.parseColor("oops", 17) == 17;
        System.out.println("Client completion and GUI bridge checks passed.");
    }

    private static void checkCaseInsensitiveCompletion() {
        ChatCompletionCore state = new ChatCompletionCore();
        String lower = "/rtm flys";
        state.update(lower, lower.length(), 0);
        assert state.request(0, false).equals(lower);
        assert state.receive(new String[0]);
        assert state.request(75, false).equals("/rtm ");
        String mixed = "/rtm FLYsP";
        state.update(mixed, mixed.length(), 80);
        assert state.receive(new String[] {"flySpeed", "summon"});
        assert state.candidates().equals(java.util.Collections.singletonList("flySpeed"));
        assert state.inlineSuffix().equals("eed");
        assert state.accept(81, false).text.equals("/rtm flySpeed");

        ChatCompletionCore fromEmpty = new ChatCompletionCore();
        fromEmpty.update("/rtm ", 5, 0);
        assert fromEmpty.request(0, false).equals("/rtm ");
        assert fromEmpty.receive(new String[] {"flySpeed", "summon"});
        fromEmpty.update(lower, lower.length(), 20);
        assert fromEmpty.candidates().contains("flySpeed");
    }

    private static void checkCommandHistory() {
        java.util.List<String> history = java.util.Arrays.asList(
                "old chat", "/say one", "other chat", "//wand", "recent chat");
        assert ChatHistory.commandStep(history, 5, -1) == -2;
        assert ChatHistory.commandStep(history, 3, -1) == -2;
        assert ChatHistory.commandStep(history, 1, -1) == 0;
        assert ChatHistory.commandStep(history, 1, 1) == 2;
        assert ChatHistory.commandStep(history, 3, 1) == 2;
        assert ChatHistory.commandStep(history, 5, 1) == 0;
        assert ChatHistory.commandStep(java.util.Collections.singletonList("chat"), 1, -1) == 0;
    }

    private static void checkVanillaSyntax() {
        ChatCompletionCore state = new ChatCompletionCore();
        String input = "/setblock ";
        state.update(input, input.length(), 0);
        assert state.candidates().equals(java.util.Arrays.asList("~", "~ ~", "~ ~ ~"));
        assert state.request(0, false).equals(input);
        assert state.receive(new String[0]);
        state.select(2);
        assert state.accept(1, false).text.equals("/setblock ~ ~ ~ ");
        String suffix = "/setblock ~ ~ ~ stone 0 ";
        state.update(suffix, suffix.length(), 100);
        assert state.candidates().containsAll(java.util.Arrays.asList("replace", "destroy", "keep"));
        assert CommandSyntax.suggestions("/spawnpoint @p ", "~").isEmpty();
        assert CommandSyntax.suggestions("/setworldspawn ", "~").isEmpty();
        assert CommandSyntax.suggestions("/spreadplayers ", "~").isEmpty();
        assert CommandSyntax.suggestions("/tp @p ", "").contains("~ ~ ~");
        assert CommandSyntax.suggestions("/effect @p ", "c").contains("clear");
        assert CommandSyntax.suggestions("/effect @p ", "2").contains("23");
        assert CommandSyntax.suggestions("/effect @p 1 ", "").contains("30");
        assert CommandSyntax.suggestions("/effect @p clear ", "").isEmpty();
        assert CommandSyntax.suggestions("/enchant @p ", "6").contains("62");
        assert CommandSyntax.suggestions("/save-all ", "f").contains("flush");
        assert CommandSyntax.suggestions("/achievement give ", "*").contains("*");
        assert CommandSyntax.suggestions("/scoreboard TEAMS OPTION red color ", "bl").contains("blue");
        assert CommandSyntax.suggestions("/scoreboard teams option red color ", "bl").contains("blue");
        assert CommandSyntax.suggestions("/fill ", "").isEmpty();

        char[] placement = state.syntaxColors("/setblock ~ ~ nope stone");
        assert placement[10] == 'b' && placement[12] == 'e' && placement[14] == 'c';
        assert state.syntaxColors("/weather rai")[9] == 'b';
        assert state.syntaxColors("/weather rai ")[9] == 'c';
        assert state.syntaxColors("/weather RAIN")[9] == 'b';
        checkLastArgumentColor("/effect @p 1 30 255", 'd');
        checkLastArgumentColor("/effect @p 1 30 256", 'c');
        checkLastArgumentColor("/effect @p 1 1000001", 'c');
        checkLastArgumentColor("/effect @p minecraft:speed", 'c');
        checkLastArgumentColor("/effect @p 1 30 0 true", 'c');
        checkLastArgumentColor("/effect @e", 'c');
        checkLastArgumentColor("/effect @a[r=10]", 'b');
        checkLastArgumentColor("/spawnpoint @p 1 64 2", 'd');
        checkLastArgumentColor("/setworldspawn ~", 'c');
        checkLastArgumentColor("/give @p stone 65", 'c');
        checkLastArgumentColor("/testforblock ~ ~ ~ stone -1", '6');
        checkLastArgumentColor("/setblock ~ ~ ~ stone -1", 'c');
        checkLastArgumentColor("/spreadplayers 0 0 5 10 1 @a", 'b');
        checkLastArgumentColor("/xp -5L @p", 'e');
        checkLastArgumentColor("/xp -5 @p", 'c');
        state.update("/setblock ~ 64 2 stone", 11, 110);
        assert state.candidates().equals(java.util.Collections.singletonList("~"));
        assert state.syntaxColors("//copy [")[7] == 'b';
        assert state.syntaxColors("/modcommand extra")[12] == 0;
        state.update("//typo", 6, 1000);
        state.request(1000, false);
        state.receive(new String[0]);
        assert state.request(1075, false).equals("//");
        state.receive(new String[0]);
        assert state.syntaxColors("//typo")[2] == 'c';
        assert state.syntaxColors("//typo2")[2] == 0;
    }

    private static void checkLastArgumentColor(String text, char expected) {
        assert CommandSyntax.colors(text, false)[text.lastIndexOf(' ') + 1] == expected : text;
    }

    private static void checkSlabSuggestions() {
        ChatCompletionCore state = new ChatCompletionCore();
        state.update("//set stone_slab", 16, 0);
        assert state.request(0, false).equals("//set stone_slab");
        state.receive(new String[] {"stone_slab", "stone_slab[type=bottom]", "stone_slab[type=top]"});
        state.update("//set stone_slab[type=t", 23, 30);
        assert state.candidates().equals(java.util.Collections.singletonList("stone_slab[type=top]"));
        assert state.inlineSuffix().equals("op]");
        assert state.request(74, false) == null;
        assert state.request(75, false).equals("//set stone_slab[type=t");
    }

    private static void checkStableSuggestions() {
        ChatCompletionCore state = new ChatCompletionCore();
        state.update("//set bla", 9, 0);
        assert state.request(175, false) != null;
        assert state.receive(new String[] {"black_concrete", "black_wool", "blank_panel"});
        state.update("//set black", 11, 200);
        assert state.candidates().size() == 2;
        assert state.inlineSuffix().equals("_concrete");
        state.update("//set bla", 9, 220);
        assert state.candidates().size() == 3;
        state.update("//set blaz", 10, 225);
        assert state.waitingForMatches() && state.candidates().size() == 3;
        assert state.accept(230, false) == null && state.inlineSuffix().isEmpty();
        assert state.request(425, false).equals("//set blaz");
        state.update("//set blaze", 11, 450);
        assert state.receive(new String[] {"blazing_block"});
        assert state.waitingForMatches() && state.candidates().size() == 3;
        assert state.request(675, false).equals("//set blaze");
        assert state.receive(new String[] {"blaze_rod"});
        assert state.candidates().size() == 1 && !state.waitingForMatches();
        state.update("//set blazex", 12, 700);
        assert state.waitingForMatches();
        assert state.request(925, false).equals("//set blazex");
        assert state.receive(new String[0]);
        assert state.request(1000, false).equals("//set ");
        assert state.receive(new String[] {"blaze_rod", "black_wool"});
        assert state.candidates().isEmpty();
    }

    public static final class MockScreen {
        final MockText field_146415_a = new MockText();
        final MockFont field_146289_q = new MockFont();
        final int field_146294_l = 320;
        final int field_146295_m = 240;
        String received;

        private void func_146405_a(String request, String unused) {
            received = request;
        }

        static void func_73734_a(int x, int y, int right, int bottom, int color) {
            assert x < right && y < bottom;
        }

        static boolean func_146272_n() {
            return false;
        }
    }

    public static final class MockText {
        int field_146225_q;
        String text = "//set black";
        int cursor = 11;

        String func_146179_b() { return text; }
        int func_146198_h() { return cursor; }
        void func_146180_a(String value) { text = value; }
        void func_146190_e(int value) { cursor = value; }
    }

    public static final class MockFont {
        int rows;

        int func_78256_a(String value) { return value.length() * 5; }
        String func_78269_a(String value, int width) { return value.substring(0, Math.min(width / 5, value.length())); }
        int func_78276_b(String value, int x, int y, int color) { rows++; return value.length() * 5; }
    }
}
