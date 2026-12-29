package com.simpchatcensor.detection;

import com.simpchatcensor.config.DetectionAction;
import com.simpchatcensor.config.PluginConfig;

import java.net.InetAddress;
import java.util.ArrayList;
import java.util.Collections;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

public final class BannedWordManager implements AutoCloseable {
    private static final String FILTERED_PLACEHOLDER = "[内容已过滤]";
    private static final Pattern TEXT_TOKEN = Pattern.compile("[\\p{L}\\p{N}]+");
    private static final Set<String> AMBIGUOUS_RULES = Set.of("嘛的", "麻的", "马的", "妈德", "马德", "垃圾", "作弊");
    private static final Set<String> GENERAL_TERMS = Set.of("垃圾", "作弊");
    private final Logger logger;
    private final PinyinConverter pinyinConverter = new PinyinConverter();
    private final EmojiDetector emojiDetector = new EmojiDetector();
    private final ReentrantReadWriteLock lifecycle = new ReentrantReadWriteLock();
    private volatile State state;

    private record State(PluginConfig config, Map<String, Pattern> literalWords, Map<String, String> normalizedWords,
                         List<Pattern> regexPatterns, Map<String, Set<String>> pinyinIndex,
                         List<String> levenshteinWords, GeoIpService geoIpService, IpDomainDetector ipDomainDetector) { }

    public BannedWordManager(Logger logger) {
        this.logger = logger;
    }

    public synchronized void reload(PluginConfig newConfig) {
        GeoIpService geo = new GeoIpService();
        geo.reload(newConfig, logger);
        State next = new State(newConfig, compileLiteralWords(newConfig.bannedWords()),
                compileNormalizedWords(newConfig.bannedWords()), compileRegexPatterns(newConfig),
                compilePinyinIndex(newConfig), compileLevenshteinWords(newConfig), geo,
                new IpDomainDetector(newConfig.ipDomain(), geo));
        lifecycle.writeLock().lock();
        try {
            State previous = state;
            state = next;
            if (previous != null) previous.geoIpService().close();
        } finally {
            lifecycle.writeLock().unlock();
        }
    }

    public Optional<DetectionResult> scan(String message) {
        lifecycle.readLock().lock();
        try {
            return scan(message, state);
        } finally {
            lifecycle.readLock().unlock();
        }
    }

    private Optional<DetectionResult> scan(String message, State rules) {
        if (rules == null || message == null || message.isBlank()) return Optional.empty();
        PluginConfig snapshot = rules.config();
        Optional<DetectionResult> result = scanBasic(message, snapshot, rules);
        if (result.isPresent()) return result;
        result = rules.ipDomainDetector().detectInMessage(message);
        if (result.isPresent()) return result;
        result = scanPinyin(message, snapshot, rules);
        if (result.isPresent()) return result;
        result = scanLevenshtein(message, snapshot, rules);
        if (result.isPresent()) return result;
        return emojiDetector.detect(message).map(match -> DetectionResult.of(
                DetectionType.EMOJI, match.detectedText(), match.rule(), DetectionAction.CANCEL, "emoji character"));
    }

    public Optional<DetectionResult> scanRemoteAddress(InetAddress address) {
        lifecycle.readLock().lock();
        try {
            State snapshot = state;
            return snapshot == null ? Optional.empty() : snapshot.ipDomainDetector().detectRemoteAddress(address);
        } finally {
            lifecycle.readLock().unlock();
        }
    }

    public boolean containsEmoji(String message) {
        return emojiDetector.detect(message).isPresent();
    }

    public String censor(String message, DetectionResult result) {
        return filter(message, result).orElse(FILTERED_PLACEHOLDER);
    }

    /**
     * Attempts to replace every remaining match using the filter action's
     * semantics. Returns empty when the original text cannot be safely
     * forwarded; the caller must then cancel the content.
     */
    public Optional<String> filter(String message, DetectionResult result) {
        if (message == null || result == null) return Optional.empty();
        lifecycle.readLock().lock();
        try {
            // Emoji remains a mandatory cancellation even when an earlier rule matched.
            if (emojiDetector.detect(message).isPresent()) return Optional.empty();
            String filtered = message;
            DetectionResult current = result;
            for (int i = 0; i < 128; i++) {
                String next = replaceCaseInsensitive(filtered, current.detectedText());
                if (next.equals(filtered)) return Optional.empty();
                filtered = next;
                Optional<DetectionResult> remaining = scan(filtered, state);
                if (remaining.isEmpty()) return Optional.of(filtered);
                current = remaining.orElseThrow();
                if (current.action() != DetectionAction.FILTER) return Optional.empty();
            }
            return Optional.empty();
        } finally {
            lifecycle.readLock().unlock();
        }
    }

    public List<String> bannedWords() {
        State snapshot = state;
        return snapshot == null ? List.of() : snapshot.config().bannedWords();
    }

    @Override
    public synchronized void close() {
        lifecycle.writeLock().lock();
        try {
            State previous = state;
            state = null;
            if (previous != null) previous.geoIpService().close();
        } finally {
            lifecycle.writeLock().unlock();
        }
    }

    private Optional<DetectionResult> scanBasic(String message, PluginConfig snapshot, State rules) {
        DetectionAction action = snapshot.defaultAction();
        if (snapshot.useRegex()) {
            for (Pattern pattern : rules.regexPatterns()) {
                Matcher matcher = pattern.matcher(message);
                if (matcher.find()) {
                    return Optional.of(DetectionResult.of(
                            DetectionType.REGEX,
                            matcher.group(),
                            pattern.pattern(),
                            action,
                            "regex"
                    ));
                }
            }
            return Optional.empty();
        }

        for (var literal : rules.literalWords().entrySet()) {
            String word = literal.getKey();
            Matcher matcher = literal.getValue().matcher(message);
            while (matcher.find()) {
                if (contextAllows(message, matcher.start(), matcher.end(), word)) {
                    return Optional.of(DetectionResult.of(DetectionType.LITERAL, matcher.group(), word, action, "literal"));
                }
            }
        }
        if (snapshot.advancedPreprocess()) {
            var normalized = TextPreprocessor.advancedMapped(message);
            for (var entry : rules.normalizedWords().entrySet()) {
                int from = 0;
                int index;
                while ((index = normalized.text().indexOf(entry.getKey(), from)) >= 0) {
                    int end = index + entry.getKey().length();
                    if (contextAllows(normalized.text(), index, end, entry.getValue())) {
                        String raw = normalized.originalSlice(message, index, end);
                        return Optional.of(DetectionResult.of(DetectionType.LITERAL, raw, entry.getValue(), action, "advanced preprocess"));
                    }
                    from = index + 1;
                }
            }
        }
        return Optional.empty();
    }

    // These homophones are also ordinary noun particles/place names. Match a standalone
    // token or a directed expletive, never an arbitrary substring such as 斑马的颜色.
    private static boolean contextAllows(String text, int start, int end, String rule) {
        if (!AMBIGUOUS_RULES.contains(rule)) return true;
        boolean leftBoundary = start == 0 || !Character.isLetterOrDigit(text.codePointBefore(start));
        boolean rightBoundary = end == text.length() || !Character.isLetterOrDigit(text.codePointAt(end));
        if (leftBoundary && rightBoundary) return true;
        if (GENERAL_TERMS.contains(rule)) {
            String prefix = text.substring(Math.max(0, start - 3), start);
            return prefix.endsWith("你") || prefix.endsWith("你是") || prefix.endsWith("你个")
                    || prefix.endsWith("他") || prefix.endsWith("他是");
        }
        return start > 0 && "你他她它妳".indexOf(text.codePointBefore(start)) >= 0;
    }

    private Optional<DetectionResult> scanPinyin(String message, PluginConfig snapshot, State rules) {
        if (!snapshot.pinyin().enabled() || rules.pinyinIndex().isEmpty()) {
            return Optional.empty();
        }

        Matcher tokens = TEXT_TOKEN.matcher(message);
        int checks = 0;
        while (tokens.find()) {
            String raw = tokens.group();
            String token = TextPreprocessor.basicLower(raw);
            Set<String> variants = pinyinConverter.combinations(token, snapshot.pinyin().maxCombinations());
            for (String variant : variants) {
                Set<String> originals = rules.pinyinIndex().get(variant);
                if (originals != null && !originals.isEmpty()) {
                    String original = originals.iterator().next();
                    if (contextAllows(message, tokens.start(), tokens.end(), original)) {
                        return pinyinResult(raw, variant, original, snapshot);
                    }
                }
            }
            if (!containsHan(token)) continue;
            // Only strongly marked insults may match inside a longer Chinese token.
            // Ordinary short homophones keep whole-token semantics.
            int[] points = raw.codePoints().toArray();
            for (int start = 0; start < points.length; start++) {
                for (int length = 2; length <= 8 && start + length <= points.length; length++) {
                    if (++checks > 256) return Optional.empty();
                    String fragment = new String(points, start, length);
                    for (String variant : pinyinConverter.combinations(fragment, snapshot.pinyin().maxCombinations())) {
                        Set<String> originals = rules.pinyinIndex().get(variant);
                        if (originals == null) continue;
                        for (String original : originals) {
                            if (original.codePoints().anyMatch(cp -> "逼屄肏操艹".indexOf(cp) >= 0)) {
                                int rawStart = raw.offsetByCodePoints(0, start);
                                int rawEnd = raw.offsetByCodePoints(rawStart, length);
                                return pinyinResult(raw.substring(rawStart, rawEnd), variant, original, snapshot);
                            }
                        }
                    }
                }
            }
        }
        return Optional.empty();
    }

    private static Optional<DetectionResult> pinyinResult(
            String token,
            String variant,
            String original,
            PluginConfig snapshot
    ) {
        return Optional.of(DetectionResult.of(
                DetectionType.FUZZY_PINYIN,
                token,
                original,
                snapshot.defaultAction(),
                variant
        ));
    }

    private static boolean containsHan(String value) {
        for (int offset = 0; offset < value.length(); ) {
            int codePoint = value.codePointAt(offset);
            offset += Character.charCount(codePoint);
            if (Character.UnicodeScript.of(codePoint) == Character.UnicodeScript.HAN) {
                return true;
            }
        }
        return false;
    }

    private Optional<DetectionResult> scanLevenshtein(String message, PluginConfig snapshot, State rules) {
        if (!snapshot.levenshtein().enabled() || rules.levenshteinWords().isEmpty()) {
            return Optional.empty();
        }

        int checks = 0;
        List<String> tokens = TextPreprocessor.tokens(message, snapshot.advancedPreprocess());
        for (String token : tokens) {
            if (token.length() < 3) {
                continue;
            }
            for (String word : rules.levenshteinWords()) {
                int threshold = Levenshtein.adaptiveThreshold(word, snapshot.levenshtein().globalThreshold());
                if (threshold <= 0 || token.equals(word) || Math.abs(token.length() - word.length()) > threshold) {
                    continue;
                }

                checks++;
                if (checks > snapshot.levenshtein().maxChecksPerMessage()) {
                    return Optional.empty();
                }

                if (Levenshtein.withinDistance(token, word, threshold)) {
                    return Optional.of(DetectionResult.of(
                            DetectionType.FUZZY_LEVENSHTEIN,
                            token,
                            word,
                            snapshot.defaultAction(),
                            "distance <= " + threshold
                    ));
                }
            }
        }
        return Optional.empty();
    }

    private List<Pattern> compileRegexPatterns(PluginConfig snapshot) {
        if (!snapshot.useRegex()) {
            return List.of();
        }

        List<Pattern> patterns = new ArrayList<>();
        for (String word : snapshot.bannedWords()) {
            try {
                patterns.add(Pattern.compile(word, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE));
            } catch (PatternSyntaxException exception) {
                logger.warning("Invalid banned regex ignored: " + word);
            }
        }
        return List.copyOf(patterns);
    }

    private Map<String, Pattern> compileLiteralWords(List<String> words) {
        LinkedHashMap<String, Pattern> compiled = new LinkedHashMap<>();
        for (String word : words) {
            String lower = TextPreprocessor.basicLower(word);
            if (!lower.isBlank()) {
                compiled.put(lower, Pattern.compile(Pattern.quote(lower), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE));
            }
        }
        return Collections.unmodifiableMap(compiled);
    }

    private Map<String, String> compileNormalizedWords(List<String> words) {
        LinkedHashMap<String, String> compiled = new LinkedHashMap<>();
        for (String word : words) {
            String normalized = TextPreprocessor.advanced(word);
            if (!normalized.isBlank()) {
                compiled.put(normalized, word.toLowerCase(Locale.ROOT));
            }
        }
        return Collections.unmodifiableMap(compiled);
    }

    private Map<String, Set<String>> compilePinyinIndex(PluginConfig snapshot) {
        if (!snapshot.pinyin().enabled()) {
            return Map.of();
        }

        LinkedHashMap<String, Set<String>> index = new LinkedHashMap<>();
        for (String word : snapshot.bannedWords()) {
            for (String pinyin : pinyinConverter.combinations(word, snapshot.pinyin().maxCombinations())) {
                index.computeIfAbsent(pinyin, ignored -> new LinkedHashSet<>()).add(word);
            }
        }
        return deepCopy(index);
    }

    private List<String> compileLevenshteinWords(PluginConfig snapshot) {
        if (!snapshot.levenshtein().enabled()) {
            return List.of();
        }

        List<String> words = new ArrayList<>();
        for (String word : snapshot.bannedWords()) {
            String comparable = snapshot.advancedPreprocess()
                    ? TextPreprocessor.advanced(word)
                    : TextPreprocessor.basicLower(word);
            if (comparable.length() >= 3) {
                words.add(comparable);
            }
        }
        return List.copyOf(words);
    }

    private static Map<String, Set<String>> deepCopy(Map<String, Set<String>> source) {
        LinkedHashMap<String, Set<String>> copy = new LinkedHashMap<>();
        for (Map.Entry<String, Set<String>> entry : source.entrySet()) {
            copy.put(entry.getKey(), Collections.unmodifiableSet(new LinkedHashSet<>(entry.getValue())));
        }
        return Collections.unmodifiableMap(copy);
    }

    private static String replaceCaseInsensitive(String message, String target) {
        if (target == null || target.isBlank()) {
            return message;
        }
        Pattern pattern = Pattern.compile(Pattern.quote(target), Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
        return pattern.matcher(message).replaceAll("***");
    }
}
