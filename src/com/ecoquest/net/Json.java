package com.ecoquest.net;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Minimal JSON reader and writer shared by the game and the EcoQuest server, so neither needs a
 * library. Objects read as {@code Map<String, Object>}, arrays as {@code List<Object>}, numbers
 * as {@code Long} (or {@code Double} when they have a fraction or exponent), plus String,
 * Boolean and null.
 */
public final class Json {
    private static final int MAX_DEPTH = 32;

    private Json() { }

    // ------------------------------------------------------------------ reading

    /** Parses one JSON value. Throws IllegalArgumentException on malformed input. */
    public static Object parse(String text) {
        Parser parser = new Parser(text);
        parser.skipWhitespace();
        Object value = parser.readValue(0);
        parser.skipWhitespace();
        if (parser.pos != text.length()) throw parser.error("Unexpected text after the JSON value");
        return value;
    }

    /** Parses text that must be a JSON object. */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> parseObject(String text) {
        Object value = parse(text);
        if (!(value instanceof Map)) throw new IllegalArgumentException("Expected a JSON object");
        return (Map<String, Object>) value;
    }

    /** The object stored under {@code key}, or an empty map when it is missing or not an object. */
    @SuppressWarnings("unchecked")
    public static Map<String, Object> object(Map<String, Object> map, String key) {
        Object value = map.get(key);
        return value instanceof Map ? (Map<String, Object>) value : Map.of();
    }

    /** The array stored under {@code key}, or an empty list when it is missing or not an array. */
    @SuppressWarnings("unchecked")
    public static List<Object> array(Map<String, Object> map, String key) {
        Object value = map.get(key);
        return value instanceof List ? (List<Object>) value : List.of();
    }

    /** The string stored under {@code key}, or {@code fallback} when it is missing or not a string. */
    public static String string(Map<String, Object> map, String key, String fallback) {
        Object value = map.get(key);
        return value instanceof String ? (String) value : fallback;
    }

    /** The whole number stored under {@code key}, or {@code fallback} when missing or not an int. */
    public static int integer(Map<String, Object> map, String key, int fallback) {
        Object value = map.get(key);
        if (value instanceof Long) {
            long n = (Long) value;
            if (n >= Integer.MIN_VALUE && n <= Integer.MAX_VALUE) return (int) n;
        }
        return fallback;
    }

    private static final class Parser {
        private final String text;
        private int pos;

        Parser(String text) {
            if (text == null) throw new IllegalArgumentException("No JSON text");
            this.text = text;
        }

        IllegalArgumentException error(String message) {
            return new IllegalArgumentException(message + " at character " + pos);
        }

        void skipWhitespace() {
            while (pos < text.length()) {
                char c = text.charAt(pos);
                if (c != ' ' && c != '\t' && c != '\n' && c != '\r') return;
                pos++;
            }
        }

        Object readValue(int depth) {
            if (depth > MAX_DEPTH) throw error("JSON nested too deeply");
            if (pos >= text.length()) throw error("Unexpected end of JSON");
            char c = text.charAt(pos);
            switch (c) {
                case '{': return readObject(depth);
                case '[': return readArray(depth);
                case '"': return readString();
                case 't': expectWord("true"); return Boolean.TRUE;
                case 'f': expectWord("false"); return Boolean.FALSE;
                case 'n': expectWord("null"); return null;
                default:
                    if (c == '-' || (c >= '0' && c <= '9')) return readNumber();
                    throw error("Unexpected character '" + c + "'");
            }
        }

        private void expectWord(String word) {
            if (!text.startsWith(word, pos)) throw error("Expected " + word);
            pos += word.length();
        }

        private Map<String, Object> readObject(int depth) {
            Map<String, Object> map = new LinkedHashMap<>();
            pos++;   // {
            skipWhitespace();
            if (peek() == '}') { pos++; return map; }
            while (true) {
                skipWhitespace();
                if (peek() != '"') throw error("Expected a quoted key");
                String key = readString();
                skipWhitespace();
                if (peek() != ':') throw error("Expected ':'");
                pos++;
                skipWhitespace();
                map.put(key, readValue(depth + 1));
                skipWhitespace();
                char c = peek();
                pos++;
                if (c == '}') return map;
                if (c != ',') throw error("Expected ',' or '}'");
            }
        }

        private List<Object> readArray(int depth) {
            List<Object> list = new ArrayList<>();
            pos++;   // [
            skipWhitespace();
            if (peek() == ']') { pos++; return list; }
            while (true) {
                skipWhitespace();
                list.add(readValue(depth + 1));
                skipWhitespace();
                char c = peek();
                pos++;
                if (c == ']') return list;
                if (c != ',') throw error("Expected ',' or ']'");
            }
        }

        private char peek() {
            if (pos >= text.length()) throw error("Unexpected end of JSON");
            return text.charAt(pos);
        }

        private String readString() {
            pos++;   // opening quote
            StringBuilder out = new StringBuilder();
            while (true) {
                if (pos >= text.length()) throw error("Unterminated string");
                char c = text.charAt(pos++);
                if (c == '"') return out.toString();
                if (c < 0x20) throw error("Control character in string");
                if (c != '\\') { out.append(c); continue; }
                if (pos >= text.length()) throw error("Unterminated escape");
                char e = text.charAt(pos++);
                switch (e) {
                    case '"': out.append('"'); break;
                    case '\\': out.append('\\'); break;
                    case '/': out.append('/'); break;
                    case 'b': out.append('\b'); break;
                    case 'f': out.append('\f'); break;
                    case 'n': out.append('\n'); break;
                    case 'r': out.append('\r'); break;
                    case 't': out.append('\t'); break;
                    case 'u':
                        if (pos + 4 > text.length()) throw error("Bad \\u escape");
                        try {
                            out.append((char) Integer.parseInt(text.substring(pos, pos + 4), 16));
                        } catch (NumberFormatException ex) {
                            throw error("Bad \\u escape");
                        }
                        pos += 4;
                        break;
                    default: throw error("Bad escape \\" + e);
                }
            }
        }

        private Object readNumber() {
            int start = pos;
            if (peek() == '-') pos++;
            boolean fraction = false;
            while (pos < text.length()) {
                char c = text.charAt(pos);
                if (c >= '0' && c <= '9') { pos++; continue; }
                if (c == '.' || c == 'e' || c == 'E' || c == '+' || c == '-') { fraction = true; pos++; continue; }
                break;
            }
            String number = text.substring(start, pos);
            try {
                if (!fraction) {
                    try {
                        return Long.parseLong(number);
                    } catch (NumberFormatException tooBig) {
                        // falls through to a double
                    }
                }
                double d = Double.parseDouble(number);
                if (Double.isNaN(d) || Double.isInfinite(d)) throw error("Bad number");
                return d;
            } catch (NumberFormatException e) {
                throw error("Bad number '" + number + "'");
            }
        }
    }

    // ------------------------------------------------------------------ writing

    /**
     * Writes a value as JSON. Supports null, String, Number, Boolean, Map (String keys),
     * Collection, Object[] and int[].
     */
    public static String write(Object value) {
        StringBuilder out = new StringBuilder();
        writeValue(out, value);
        return out.toString();
    }

    private static void writeValue(StringBuilder out, Object value) {
        if (value == null) {
            out.append("null");
        } else if (value instanceof String) {
            writeString(out, (String) value);
        } else if (value instanceof Boolean) {
            out.append(value);
        } else if (value instanceof Double || value instanceof Float) {
            double d = ((Number) value).doubleValue();
            if (Double.isNaN(d) || Double.isInfinite(d)) throw new IllegalArgumentException("Not a JSON number: " + d);
            out.append(d);
        } else if (value instanceof Number) {
            out.append(((Number) value).longValue());
        } else if (value instanceof Map) {
            out.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> e : ((Map<?, ?>) value).entrySet()) {
                if (!first) out.append(',');
                first = false;
                writeString(out, String.valueOf(e.getKey()));
                out.append(':');
                writeValue(out, e.getValue());
            }
            out.append('}');
        } else if (value instanceof Collection) {
            writeArray(out, ((Collection<?>) value).toArray());
        } else if (value instanceof Object[]) {
            writeArray(out, (Object[]) value);
        } else if (value instanceof int[]) {
            int[] numbers = (int[]) value;
            out.append('[');
            for (int i = 0; i < numbers.length; i++) {
                if (i > 0) out.append(',');
                out.append(numbers[i]);
            }
            out.append(']');
        } else {
            throw new IllegalArgumentException("Cannot write " + value.getClass().getName() + " as JSON");
        }
    }

    private static void writeArray(StringBuilder out, Object[] values) {
        out.append('[');
        for (int i = 0; i < values.length; i++) {
            if (i > 0) out.append(',');
            writeValue(out, values[i]);
        }
        out.append(']');
    }

    private static void writeString(StringBuilder out, String s) {
        out.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': out.append("\\\""); break;
                case '\\': out.append("\\\\"); break;
                case '\n': out.append("\\n"); break;
                case '\r': out.append("\\r"); break;
                case '\t': out.append("\\t"); break;
                case '\b': out.append("\\b"); break;
                case '\f': out.append("\\f"); break;
                default:
                    if (c < 0x20) out.append(String.format("\\u%04x", (int) c));
                    else out.append(c);
            }
        }
        out.append('"');
    }
}
