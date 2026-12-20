package bd.hscsolution.student.ui;

import android.util.Log;

import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

final class ReaderHtml {
    private static final String TAG = "ReaderHtml";

    private static final Pattern POWER = compileSafe(
            "(?<![A-Za-z0-9_$])([A-Za-z0-9]+|[)\\]])\\s*\\^\\s*(\\{[^}]+\\}|[+-]?[0-9]+|[A-Za-z])"
    );
    private static final Pattern SUBSCRIPT = compileSafe(
            "(?<![A-Za-z0-9_$])([A-Za-z][A-Za-z0-9]*)\\s*_\\s*(\\{[^}]+\\}|[0-9]+|[A-Za-z])"
    );
    private static final Pattern PARALLEL = compileSafe(
            "(?<![A-Za-z0-9_])([A-Za-z]{1,4})\\s*//\\s*([A-Za-z]{1,4})(?![A-Za-z0-9_])"
    );
    private static final Pattern EXPLICIT_MATH = compileSafe(
            "\\$\\$.*?\\$\\$|\\$[^$]*?\\$|\\\\\\(.*?\\\\\\)|\\\\\\[.*?\\\\\\]",
            Pattern.DOTALL
    );
    private static final Pattern RAW_TEX = compileSafe(
            "\\\\(?:(?:text|frac|dfrac|tfrac|sqrt)\\s*\\{|(?:times|cdot|div|pi|alpha|beta|theta|mu|Delta|sum|int)\\b)"
    );

    private ReaderHtml() {}

    private static Pattern compileSafe(String regex) {
        return compileSafe(regex, 0);
    }

    private static Pattern compileSafe(String regex, int flags) {
        try {
            return Pattern.compile(regex, flags);
        } catch (PatternSyntaxException e) {
            Log.e(TAG, "Invalid regex pattern: " + regex, e);
            return null;
        }
    }

    static String escapeAndFormat(String raw) {
        if (raw == null) return "";
        String normalized = normalizeMath(raw);
        String s = normalized
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");

        // Only a small Markdown policy is supported. Raw HTML and links remain inert.
        s = s.replaceAll("(?m)^###\\s+(.+)$", "<b>$1</b>")
                .replaceAll("(?m)^##\\s+(.+)$", "<b>$1</b>")
                .replaceAll("(?m)^#\\s+(.+)$", "<b>$1</b>")
                .replaceAll("\\*\\*(.+?)\\*\\*", "<b>$1</b>")
                .replaceAll("(?m)^[-*]\\s+(.+)$", "• $1");

        s = s.replace("\r\n", "\n").replace("\r", "\n").replace("\n", "<br>");
        return s;
    }

    private static String normalizeMath(String raw) {
        String s = raw.replace("\r\n", "\n").replace("\r", "\n");
        boolean explicitMath = hasMathDelimiters(s);

        // Render raw textbook powers/subscripts outside already-delimited LaTeX expressions.
        s = wrapOutsideExplicitMath(s, POWER, "^");
        s = wrapOutsideExplicitMath(s, SUBSCRIPT, "_");

        // In common geometry notation AB // CD means AB is parallel to CD.
        if (PARALLEL != null) {
            Matcher parallel = PARALLEL.matcher(s);
            StringBuffer parallelOut = new StringBuffer();
            while (parallel.find()) {
                parallel.appendReplacement(
                        parallelOut,
                        Matcher.quoteReplacement("\\(" + parallel.group(1) + " \\parallel " + parallel.group(2) + "\\)")
                );
            }
            parallel.appendTail(parallelOut);
            s = parallelOut.toString();
        }

        // A bare TeX command (for example \text{g}) is math content, not literal source.
        if (!explicitMath && !hasMathDelimiters(s) && matches(RAW_TEX, s) && !s.contains("\n")) {
            s = "\\(" + s.trim() + "\\)";
        }
        return s;
    }

    private static String wrapOutsideExplicitMath(String source, Pattern pattern, String operator) {
        if (pattern == null) return source;
        if (EXPLICIT_MATH == null) return wrapSimplePattern(source, pattern, operator);

        Matcher explicit = EXPLICIT_MATH.matcher(source);
        StringBuilder result = new StringBuilder();
        int cursor = 0;
        while (explicit.find()) {
            result.append(wrapSimplePattern(source.substring(cursor, explicit.start()), pattern, operator));
            result.append(explicit.group());
            cursor = explicit.end();
        }
        result.append(wrapSimplePattern(source.substring(cursor), pattern, operator));
        return result.toString();
    }

    private static String wrapSimplePattern(String source, Pattern pattern, String operator) {
        if (pattern == null) return source;
        Matcher matcher = pattern.matcher(source);
        StringBuffer out = new StringBuffer();
        while (matcher.find()) {
            String base = matcher.group(1);
            String exponent = matcher.group(2);
            if (!exponent.startsWith("{")) {
                exponent = "{" + exponent + "}";
            }
            String replacement = "\\(" + base + operator + exponent + "\\)";
            matcher.appendReplacement(out, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    private static boolean hasMathDelimiters(String text) {
        return text.contains("$$")
                || text.contains("$")
                || text.contains("\\(")
                || text.contains("\\[");
    }

    private static boolean matches(Pattern pattern, String text) {
        return pattern != null && pattern.matcher(text).find();
    }

    static boolean containsMath(String text) {
        if (text == null) return false;
        return text.contains("$$")
                || text.contains("$")
                || text.contains("\\(")
                || text.contains("\\[")
                || matches(RAW_TEX, text)
                || matches(POWER, text)
                || matches(SUBSCRIPT, text)
                || matches(PARALLEL, text);
    }
}