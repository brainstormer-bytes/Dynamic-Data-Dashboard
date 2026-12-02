package com.axlero.dashboard.Criteria_API.metric.query;

import com.axlero.dashboard.Criteria_API.metric.dto.FilterDto;
import com.axlero.dashboard.Criteria_API.metric.enums.FilterOperator;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads and writes WIDGET_CONFIGS.filters_json: a JSON array of {"field": text, "operator": text, "value": text | number |
 * array of text/number}. A tiny hand-written codec for exactly that shape, so the storage format does not depend on
 * which JSON library is on the compile path. The writer escapes everything that must be escaped; the reader accepts
 * only that shape and throws IllegalArgumentException for anything else (a stored value is never trusted blindly).
 */
public final class FiltersJson {

    private FiltersJson() {
    }

    // ------------------------------------------------------------ write

    public static String write(List<FilterDto> filters) {
        if (filters == null || filters.isEmpty()) {
            return "[]";
        }
        StringBuilder out = new StringBuilder("[");
        for (int i = 0; i < filters.size(); i++) {
            FilterDto filter = filters.get(i);
            if (i > 0) {
                out.append(',');
            }
            out.append("{\"field\":");
            string(out, filter.field());
            out.append(",\"operator\":");
            string(out, filter.operator().name());
            out.append(",\"value\":");
            value(out, filter.value());
            out.append('}');
        }
        return out.append(']').toString();
    }

    private static void value(StringBuilder out, Object value) {
        if (value instanceof String text) {
            string(out, text);
        } else if (value instanceof Number number) {
            out.append(number(number));
        } else if (value instanceof List<?> list) {
            out.append('[');
            for (int i = 0; i < list.size(); i++) {
                if (i > 0) {
                    out.append(',');
                }
                Object element = list.get(i);
                if (element instanceof String text) {
                    string(out, text);
                } else if (element instanceof Number number) {
                    out.append(number(number));
                } else {
                    throw new IllegalArgumentException("filter array values must be text or numbers");
                }
            }
            out.append(']');
        } else {
            throw new IllegalArgumentException("filter value must be text, a number or an array");
        }
    }

    private static String number(Number number) {
        if (number instanceof Double || number instanceof Float) {
            double d = number.doubleValue();
            if (Double.isNaN(d) || Double.isInfinite(d)) {
                throw new IllegalArgumentException("filter number must be finite");
            }
        }
        return number.toString();
    }

    private static void string(StringBuilder out, String text) {
        out.append('"');
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                default -> {
                    if (c < 0x20 || c == 0x2028 || c == 0x2029) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        out.append('"');
    }

    // ------------------------------------------------------------ read

    public static List<FilterDto> read(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        Reader reader = new Reader(json);
        Object parsed = reader.readValue();
        reader.expectEnd();
        if (!(parsed instanceof List<?> items)) {
            throw new IllegalArgumentException("filters_json must be an array");
        }
        List<FilterDto> filters = new ArrayList<>();
        for (Object item : items) {
            if (!(item instanceof Map<?, ?> map)) {
                throw new IllegalArgumentException("each filter must be an object");
            }
            Object field = map.get("field");
            Object operator = map.get("operator");
            if (!(field instanceof String f) || !(operator instanceof String o)) {
                throw new IllegalArgumentException("filter needs a text field and operator");
            }
            filters.add(new FilterDto(f, FilterOperator.valueOf(o), map.get("value")));
        }
        return filters;
    }

    private static final class Reader {
        private final String s;
        private int pos;
        private int depth;

        Reader(String s) {
            this.s = s;
        }

        void expectEnd() {
            skipWs();
            if (pos != s.length()) {
                throw new IllegalArgumentException("unexpected trailing characters");
            }
        }

        Object readValue() {
            skipWs();
            if (pos >= s.length()) {
                throw new IllegalArgumentException("unexpected end");
            }
            char c = s.charAt(pos);
            if (c == '[') {
                return readArray();
            }
            if (c == '{') {
                return readObject();
            }
            if (c == '"') {
                return readString();
            }
            if (c == '-' || (c >= '0' && c <= '9')) {
                return readNumber();
            }
            throw new IllegalArgumentException("unexpected character at " + pos);
        }

        private List<Object> readArray() {
            enter();
            pos++;
            List<Object> list = new ArrayList<>();
            skipWs();
            if (peek() == ']') {
                pos++;
                depth--;
                return list;
            }
            while (true) {
                list.add(readValue());
                skipWs();
                char c = next();
                if (c == ']') {
                    break;
                }
                if (c != ',') {
                    throw new IllegalArgumentException("expected , or ]");
                }
            }
            depth--;
            return list;
        }

        private Map<String, Object> readObject() {
            enter();
            pos++;
            Map<String, Object> map = new LinkedHashMap<>();
            skipWs();
            if (peek() == '}') {
                pos++;
                depth--;
                return map;
            }
            while (true) {
                skipWs();
                if (peek() != '"') {
                    throw new IllegalArgumentException("expected a key");
                }
                String key = readString();
                skipWs();
                if (next() != ':') {
                    throw new IllegalArgumentException("expected :");
                }
                map.put(key, readValue());
                skipWs();
                char c = next();
                if (c == '}') {
                    break;
                }
                if (c != ',') {
                    throw new IllegalArgumentException("expected , or }");
                }
            }
            depth--;
            return map;
        }

        private String readString() {
            pos++; // opening quote
            StringBuilder sb = new StringBuilder();
            while (true) {
                if (pos >= s.length()) {
                    throw new IllegalArgumentException("unterminated string");
                }
                char c = s.charAt(pos++);
                if (c == '"') {
                    return sb.toString();
                }
                if (c == '\\') {
                    if (pos >= s.length()) {
                        throw new IllegalArgumentException("bad escape");
                    }
                    char e = s.charAt(pos++);
                    switch (e) {
                        case '"' -> sb.append('"');
                        case '\\' -> sb.append('\\');
                        case '/' -> sb.append('/');
                        case 'n' -> sb.append('\n');
                        case 'r' -> sb.append('\r');
                        case 't' -> sb.append('\t');
                        case 'b' -> sb.append('\b');
                        case 'f' -> sb.append('\f');
                        case 'u' -> {
                            if (pos + 4 > s.length()) {
                                throw new IllegalArgumentException("bad unicode escape");
                            }
                            sb.append((char) Integer.parseInt(s.substring(pos, pos + 4), 16));
                            pos += 4;
                        }
                        default -> throw new IllegalArgumentException("bad escape");
                    }
                } else {
                    sb.append(c);
                }
            }
        }

        private Number readNumber() {
            int start = pos;
            if (peek() == '-') {
                pos++;
            }
            while (pos < s.length() && "0123456789.eE+-".indexOf(s.charAt(pos)) >= 0) {
                pos++;
            }
            String text = s.substring(start, pos);
            try {
                if (text.matches("-?\\d{1,18}")) {
                    return Long.parseLong(text);
                }
                return new BigDecimal(text);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("bad number");
            }
        }

        private void enter() {
            if (++depth > 8) {
                throw new IllegalArgumentException("nesting too deep");
            }
        }

        private char peek() {
            if (pos >= s.length()) {
                throw new IllegalArgumentException("unexpected end");
            }
            return s.charAt(pos);
        }

        private char next() {
            char c = peek();
            pos++;
            return c;
        }

        private void skipWs() {
            while (pos < s.length() && Character.isWhitespace(s.charAt(pos))) {
                pos++;
            }
        }
    }
}
