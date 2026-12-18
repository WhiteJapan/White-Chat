package dev.whitejpn.wechat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

public final class ChatCompletionCore {
    private static final long MIN_INTERVAL_MS = 75;
    private static final long TIMEOUT_MS = 3000;
    static final int VISIBLE_ROWS = 10;
    private static final int MAX_CANDIDATES = 4096;
    private static final Pattern EMOJI_PREFIX = Pattern.compile(":[a-z0-9_+-]{1,40}", Pattern.CASE_INSENSITIVE);
    private static final Pattern FORMAT_CODE = Pattern.compile("(?i)\u00a7[0-9a-fk-or]");
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_:/\\[\\]=.,!%#|+@*~\\-]+");
    private static final Pattern CASE_SENSITIVE_PREFIX = Pattern.compile("/*[a-z0-9_]+");
    private static final Pattern CLIPBOARD_COMMAND = Pattern.compile("//(?:copy|cut|paste)\\s+.*");

    private Query current;
    private Query pending;
    private boolean pendingBroad;
    private boolean retryWithoutPrefix;
    private boolean requestedWithoutPrefix;
    private long sentAt;
    private boolean sentBefore;
    private boolean requested;
    private boolean dismissed;
    private List<String> candidates = Collections.emptyList();
    private List<String> cachedCandidates = Collections.emptyList();
    private List<String> contextCandidates = Collections.emptyList();
    private List<String> clientCandidates = Collections.emptyList();
    private boolean waitingForMatches;
    private int selected;
    private int firstVisible;
    private Replacement applied;
    private boolean advanceOnTab;
    private String unmatchedCommand;

    public void update(String text, int cursor, long now) {
        update(text, cursor, now, false);
    }

    void update(String text, int cursor, long now, boolean emojiCompletion) {
        if (applied != null && applied.cursor == cursor && applied.text.equals(text)) {
            return;
        }
        Query next = Query.parse(text, cursor, emojiCompletion);
        if (applied == null && same(current, next)) {
            return;
        }
        boolean sameArgument = Query.sameArgument(current, next);
        applied = null;
        current = next;
        requested = false;
        dismissed = false;
        advanceOnTab = false;
        if (!sameArgument) {
            retryWithoutPrefix = false;
            requestedWithoutPrefix = false;
            contextCandidates = Collections.emptyList();
            clientCandidates = Collections.emptyList();
            clear();
            if (next != null) {
                show(localCandidates());
            }
            return;
        }
        List<String> matching = contextMatches();
        addMatching(matching, cachedCandidates);
        waitingForMatches = matching.isEmpty() && !candidates.isEmpty();
        if (!waitingForMatches) {
            show(matching);
        }
    }

    public String request(long now, boolean immediate) {
        if (pending != null) {
            if (now - sentAt < TIMEOUT_MS) {
                return null;
            }
            if (same(pending, current) && waitingForMatches) {
                clear();
            }
            pending = null;
        }
        if (immediate) {
            dismissed = false;
        }
        if (current == null || current.emoji || applied != null || dismissed || (requested && !immediate)
                || (sentBefore && now - sentAt < MIN_INTERVAL_MS)) {
            return null;
        }
        requested = true;
        pending = current;
        pendingBroad = retryWithoutPrefix || current.prefix.isEmpty();
        if (pendingBroad) {
            retryWithoutPrefix = false;
            requestedWithoutPrefix = true;
        }
        sentAt = now;
        sentBefore = true;
        return pendingBroad ? current.requestWithoutPrefix() : current.text.substring(0, current.cursor);
    }

    public void receiveClientMatches(String[] values) {
        if (pending == null || !same(pending, current) || dismissed || applied != null) {
            return;
        }
        List<String> matches = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        if (values != null) {
            for (String value : values) {
                if (matches.size() == MAX_CANDIDATES) {
                    break;
                }
                if (value == null) {
                    continue;
                }
                String plain = FORMAT_CODE.matcher(value).replaceAll("");
                if (plain.length() <= 100 && TOKEN.matcher(plain).matches()
                        && (current.start != 0 || plain.startsWith("/")) && seen.add(plain)) {
                    matches.add(plain);
                }
            }
        }
        clientCandidates = matches;
        List<String> combined = contextMatches();
        addMatching(combined, cachedCandidates);
        waitingForMatches = combined.isEmpty() && waitingForMatches;
        if (!waitingForMatches) {
            show(combined);
        }
    }

    public boolean receive(String[] values) {
        Query replyFor = pending;
        pending = null;
        if (replyFor == null) {
            return false;
        }
        boolean broad = pendingBroad;
        if (dismissed || applied != null || !(broad ? Query.sameArgument(replyFor, current) : same(replyFor, current))) {
            return true;
        }
        List<String> matches = broad ? new ArrayList<>() : contextMatches();
        Set<String> seen = new HashSet<>(matches);
        for (String value : values) {
            if (matches.size() == MAX_CANDIDATES) {
                break;
            }
            if (value != null && current.start == 0) {
                if (!value.startsWith("/")) {
                    continue;
                }
                value = (current.text.startsWith("//") ? "//" : "/") + value.replaceFirst("^/+", "");
            }
            if (value != null && value.length() > 0 && value.length() <= 100
                    && (broad || value.toLowerCase(Locale.ROOT).startsWith(current.prefix))
                    && TOKEN.matcher(value).matches() && seen.add(value)) {
                matches.add(value);
            }
        }
        if (broad) {
            contextCandidates = matches;
            matches = contextMatches();
        } else if (matches.isEmpty() && !requestedWithoutPrefix
                && CASE_SENSITIVE_PREFIX.matcher(current.prefix).matches()) {
            // Some servers filter case-sensitively. Ask for this argument again without a prefix.
            retryWithoutPrefix = true;
            requested = false;
            return true;
        }
        if (current.start == 0 && current.prefix.length() > (current.text.startsWith("//") ? 2 : 1)) {
            unmatchedCommand = matches.isEmpty() ? current.prefix : null;
        }
        cachedCandidates = matches;
        waitingForMatches = false;
        show(matches);
        return true;
    }

    public boolean isActive() {
        return current != null;
    }

    public boolean completingEmoji() {
        return current != null && current.emoji;
    }

    private List<String> localCandidates() {
        if (current.emoji) return ChatEmoji.suggestions(current.prefix);
        List<String> suggestions = new ArrayList<>(
                CommandSyntax.suggestions(current.text.substring(0, current.start), current.prefix));
        if (!current.text.substring(current.end).trim().isEmpty()) {
            suggestions.removeIf(candidate -> candidate.startsWith("~ "));
        }
        return suggestions;
    }

    private List<String> contextMatches() {
        List<String> matches = localCandidates();
        addMatching(matches, clientCandidates);
        addMatching(matches, contextCandidates);
        return matches;
    }

    private void addMatching(List<String> matches, List<String> source) {
        Set<String> seen = new HashSet<>(matches);
        for (String candidate : source) {
            if (matches.size() == MAX_CANDIDATES) {
                break;
            }
            if (candidate.toLowerCase(Locale.ROOT).startsWith(current.prefix) && seen.add(candidate)) {
                matches.add(candidate);
            }
        }
    }

    public char[] syntaxColors(String text) {
        int end = 0;
        while (end < text.length() && !Character.isWhitespace(text.charAt(end))) {
            end++;
        }
        return CommandSyntax.colors(text, text.substring(0, end).equalsIgnoreCase(unmatchedCommand));
    }

    public List<String> candidates() {
        return candidates;
    }

    public boolean waitingForMatches() {
        return waitingForMatches;
    }

    public int selected() {
        return selected;
    }

    public void move(int offset) {
        select(Math.floorMod(selected + offset, candidates.size()));
    }

    public void select(int index) {
        selected = index;
        firstVisible = Math.max(selected - VISIBLE_ROWS + 1, Math.min(firstVisible, selected));
        advanceOnTab = false;
    }

    public int firstVisible() {
        return firstVisible;
    }

    public void scroll(int offset) {
        firstVisible = Math.max(0, Math.min(firstVisible + offset, candidates.size() - VISIBLE_ROWS));
    }

    public String inlineSuffix() {
        if (completingEmoji() || candidates.isEmpty() || waitingForMatches || applied != null || current.cursor != current.text.length()) {
            return "";
        }
        String candidate = candidates.get(selected);
        return candidate.substring(current.cursor - current.start);
    }

    public String textBeforeArgument() {
        return current == null ? "" : current.text.substring(0, current.start);
    }

    public void dismiss() {
        if (applied != null) {
            current = Query.parse(applied.text, applied.cursor, false);
            applied = null;
        }
        dismissed = true;
        clear();
    }

    public Replacement accept(long now, boolean backwards) {
        if (candidates.isEmpty() || waitingForMatches) {
            return null;
        }
        if (advanceOnTab || (backwards && applied == null && selected == 0)) {
            move(backwards ? -1 : 1);
        }
        String match = candidates.get(selected);
        if (current.emoji) {
            String emoji = ChatEmoji.standardEmoji(match);
            String text = current.text.substring(0, current.start) + emoji + current.text.substring(current.end);
            if (text.length() > 100) return null;
            int cursor = current.start + emoji.length();
            update(text, cursor, now, true);
            return new Replacement(text, cursor);
        }
        int cursor = current.start + match.length();
        String suffix = current.text.substring(current.end);
        boolean relativeCoordinates = match.equals("~") || match.startsWith("~ ");
        if ((current.start == 0 || match.startsWith("-") || relativeCoordinates) && suffix.isEmpty()) {
            suffix = " ";
            cursor++;
        }
        String text = current.text.substring(0, current.start) + match + suffix;
        if (text.length() > 100) {
            return null;
        }
        Replacement replacement = new Replacement(text, cursor);
        boolean startsMask = cursor == text.length() && match.matches("-[a-z]*m[a-z]*")
                && CLIPBOARD_COMMAND.matcher(text.toLowerCase(Locale.ROOT)).matches();
        if (candidates.size() > 1 && !startsMask) {
            applied = replacement;
            advanceOnTab = true;
            return replacement;
        }
        update(text, cursor, now);
        // A namespace is an intermediate result. Let the next request fetch its blocks.
        if (!match.endsWith(":") && !match.startsWith("/") && !match.startsWith("-") && !relativeCoordinates) {
            dismiss();
        }
        return replacement;
    }

    private void clear() {
        cachedCandidates = Collections.emptyList();
        waitingForMatches = false;
        candidates = Collections.emptyList();
        selected = 0;
        firstVisible = 0;
        advanceOnTab = false;
    }

    private void show(List<String> matches) {
        String choice = candidates.isEmpty() ? null : candidates.get(selected);
        String anchor = candidates.isEmpty() ? null : candidates.get(firstVisible);
        candidates = matches;
        selected = Math.max(0, matches.indexOf(choice));
        firstVisible = Math.min(Math.max(0, matches.indexOf(anchor)), Math.max(0, matches.size() - VISIBLE_ROWS));
    }

    private static boolean same(Query left, Query right) {
        return left == null ? right == null : right != null && left.cursor == right.cursor && left.text.equals(right.text);
    }

    public static final class Replacement {
        public final String text;
        public final int cursor;

        private Replacement(String text, int cursor) {
            this.text = text;
            this.cursor = cursor;
        }
    }

    private static final class Query {
        private final String text;
        private final String prefix;
        private final int cursor;
        private final int start;
        private final int end;
        private final boolean emoji;

        private Query(String text, int cursor, int start, int end, boolean emoji) {
            this.text = text;
            this.prefix = text.substring(start, cursor).toLowerCase(Locale.ROOT);
            this.cursor = cursor;
            this.start = start;
            this.end = end;
            this.emoji = emoji;
        }

        private String requestWithoutPrefix() {
            return start == 0 ? (text.startsWith("//") ? "//" : "/") : text.substring(0, start);
        }

        private static boolean sameArgument(Query previous, Query next) {
            return previous != null && next != null && previous.emoji == next.emoji && previous.start == next.start
                    && previous.text.regionMatches(0, next.text, 0, next.start)
                    && previous.text.startsWith("//") == next.text.startsWith("//");
        }

        private static Query parse(String text, int cursor, boolean emojiCompletion) {
            if (cursor < 1 || cursor > text.length()) return null;
            boolean command = text.startsWith("/");
            if ((!command && !emojiCompletion) || (text.startsWith("//") && cursor < 2)) return null;
            int start = cursor;
            while (start > 0 && !Character.isWhitespace(text.charAt(start - 1))) {
                start--;
            }
            int end = cursor;
            while (end < text.length() && !Character.isWhitespace(text.charAt(end))) {
                end++;
            }
            if (!command) {
                if (!EMOJI_PREFIX.matcher(text.substring(start, cursor)).matches()
                        || text.substring(start, end).endsWith(":")) return null;
            }
            return new Query(text, cursor, start, end, !command);
        }
    }
}
