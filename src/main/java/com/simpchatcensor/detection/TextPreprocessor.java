package com.simpchatcensor.detection;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public final class TextPreprocessor {
    private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{M}+");

    private TextPreprocessor() {
    }

    public static String basicLower(String input) {
        return input == null ? "" : input.toLowerCase(Locale.ROOT);
    }

    public static String advanced(String input) {
        return advancedMapped(input).text();
    }

    /** Every normalized UTF-16 unit retains its source interval for exact filtering. */
    public record NormalizedText(String text, List<Integer> starts, List<Integer> ends) {
        public String originalSlice(String original, int start, int end) {
            return original.substring(starts.get(start), ends.get(end - 1));
        }
    }

    public static NormalizedText advancedMapped(String input) {
        if (input == null || input.isEmpty()) {
            return new NormalizedText("", List.of(), List.of());
        }
        StringBuilder source = new StringBuilder();
        List<Integer> starts = new ArrayList<>();
        List<Integer> ends = new ArrayList<>();
        for (int offset = 0; offset < input.length();) {
            int begin = offset;
            int cp = input.codePointAt(offset);
            offset += Character.charCount(cp);
            String part = Normalizer.normalize(new String(Character.toChars(cp)), Normalizer.Form.NFKD);
            part = COMBINING_MARKS.matcher(part).replaceAll("").toLowerCase(Locale.ROOT);
            for (int i = 0; i < part.length(); i++) {
                source.append(part.charAt(i));
                starts.add(begin);
                ends.add(offset);
            }
        }
        StringBuilder output = new StringBuilder();
        List<Integer> mappedStarts = new ArrayList<>();
        List<Integer> mappedEnds = new ArrayList<>();
        int preserveUntil = 0;
        for (int offset = 0; offset < source.length();) {
            int begin = offset;
            int cp = source.codePointAt(offset);
            offset += Character.charCount(cp);
            if (Character.isWhitespace(cp) || Character.isSpaceChar(cp) || Character.getType(cp) == Character.FORMAT) {
                continue;
            }
            if (begin >= preserveUntil && isSeparator(cp) && hasWordBefore(output)) {
                int next = offset;
                while (next < source.length()) {
                    int following = source.codePointAt(next);
                    if (!isSeparator(following) && !Character.isWhitespace(following)
                            && !Character.isSpaceChar(following) && Character.getType(following) != Character.FORMAT) {
                        break;
                    }
                    next += Character.charCount(following);
                }
                if (next < source.length() && Character.isLetterOrDigit(source.codePointAt(next))) {
                    offset = next;
                    continue;
                }
                // Do not rescan a trailing separator run for every character.
                preserveUntil = next;
            }
            String restored = new String(Character.toChars(restoreLeet(cp)));
            output.append(restored);
            for (int i = 0; i < restored.length(); i++) {
                mappedStarts.add(starts.get(begin));
                mappedEnds.add(ends.get(offset - 1));
            }
        }
        return new NormalizedText(output.toString(), List.copyOf(mappedStarts), List.copyOf(mappedEnds));
    }

    private static boolean hasWordBefore(StringBuilder builder) {
        return !builder.isEmpty() && Character.isLetterOrDigit(builder.codePointBefore(builder.length()));
    }

    private static boolean isSeparator(int codePoint) {
        int type = Character.getType(codePoint);
        return type == Character.CONNECTOR_PUNCTUATION
                || type == Character.DASH_PUNCTUATION
                || type == Character.START_PUNCTUATION
                || type == Character.END_PUNCTUATION
                || type == Character.INITIAL_QUOTE_PUNCTUATION
                || type == Character.FINAL_QUOTE_PUNCTUATION
                || type == Character.OTHER_PUNCTUATION
                || type == Character.MATH_SYMBOL
                || type == Character.CURRENCY_SYMBOL
                || type == Character.MODIFIER_SYMBOL
                || type == Character.OTHER_SYMBOL;
    }

    public static List<String> tokens(String input, boolean advanced) {
        String source = advanced ? advancedTokenSource(input) : basicLower(input);
        List<String> tokens = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (int offset = 0; offset < source.length(); ) {
            int codePoint = source.codePointAt(offset);
            offset += Character.charCount(codePoint);

            if (Character.isLetterOrDigit(codePoint)) {
                current.appendCodePoint(Character.toLowerCase(codePoint));
                continue;
            }

            if (!current.isEmpty()) {
                tokens.add(current.toString());
                current.setLength(0);
            }
        }

        if (!current.isEmpty()) {
            tokens.add(current.toString());
        }
        return tokens;
    }

    private static String advancedTokenSource(String input) {
        if (input == null || input.isBlank()) {
            return "";
        }

        StringBuilder builder = new StringBuilder(input.length());
        for (int offset = 0; offset < input.length(); ) {
            int codePoint = input.codePointAt(offset);
            int charIndex = offset;
            offset += Character.charCount(codePoint);

            if (Character.UnicodeScript.of(codePoint) == Character.UnicodeScript.HAN) {
                builder.appendCodePoint(codePoint);
                continue;
            }

            String normalized = Normalizer.normalize(
                    new String(Character.toChars(codePoint)),
                    Normalizer.Form.NFKD
            );
            normalized = COMBINING_MARKS.matcher(normalized).replaceAll("");
            for (int i = 0; i < normalized.length(); i++) {
                appendTokenSourceChar(builder, Character.toLowerCase(normalized.charAt(i)), input, charIndex);
            }
        }
        return builder.toString().toLowerCase(Locale.ROOT);
    }

    private static void appendTokenSourceChar(StringBuilder builder, char c, String original, int charIndex) {
        if (Character.isLetter(c)) {
            builder.append(c);
            return;
        }
        if (Character.isDigit(c)) {
            builder.append(restoreLeet(c));
            return;
        }
        if (isRestorableSymbol(c) && shouldRestoreSymbol(original, charIndex, c)) {
            builder.append(restoreLeet(c));
            return;
        }
        builder.append(' ');
    }

    private static boolean isRestorableSymbol(char c) {
        return c == '@' || c == '$' || c == '!' || c == '+';
    }

    private static boolean shouldRestoreSymbol(String input, int charIndex, char symbol) {
        boolean previousAscii = charIndex > 0 && isAsciiLetterOrDigit(input.charAt(charIndex - 1));
        int nextIndex = charIndex + 1;
        boolean nextAscii = nextIndex < input.length() && isAsciiLetterOrDigit(input.charAt(nextIndex));
        if (symbol == '!') {
            return previousAscii && nextAscii;
        }
        return previousAscii || nextAscii;
    }

    private static boolean isAsciiLetterOrDigit(char c) {
        return (c >= 'a' && c <= 'z')
                || (c >= 'A' && c <= 'Z')
                || (c >= '0' && c <= '9');
    }

    private static int restoreLeet(int c) {
        return switch (c) {
            case '4', '@' -> 'a';
            case '3' -> 'e';
            case '1', '!' -> 'i';
            case '0' -> 'o';
            case '$', '5' -> 's';
            case '7', '+' -> 't';
            default -> c;
        };
    }
}
