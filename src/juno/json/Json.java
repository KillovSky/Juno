package juno.json;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Valor JSON imutável sobre os tipos padrão do Java: Map, List, String, BigDecimal, Boolean e null.
 * Navegar por uma chave ausente devolve um valor nulo em vez de lançar exceção.
 */
public record Json(Object value) {
    private static final Json NULL = new Json(null);

    public static Json parse(String text) {
        var parser = new Parser(text);
        var result = parser.value();
        parser.end();
        return new Json(result);
    }

    public static String write(Object value) {
        var out = new StringBuilder();
        Writer.write(out, value);
        return out.toString();
    }

    public Json get(String key) {
        return value instanceof Map<?, ?> map ? new Json(map.get(key)) : NULL;
    }

    public Json at(int index) {
        return value instanceof List<?> list && index < list.size() ? new Json(list.get(index)) : NULL;
    }

    public String asString() {
        return value == null ? "" : value instanceof String text ? text : write(value);
    }

    public boolean asBoolean() {
        return Boolean.TRUE.equals(value);
    }

    public boolean isNull() {
        return value == null;
    }

    public List<String> asStrings() {
        return value instanceof List<?> list ? list.stream().map(item -> new Json(item).asString()).toList() : List.of();
    }

    /** Cópia mutável das entradas de um objeto; vazia para outros tipos. */
    public Map<String, Object> asMap() {
        var copy = new LinkedHashMap<String, Object>();
        if (value instanceof Map<?, ?> map) {
            map.forEach((key, item) -> copy.put((String) key, item));
        }
        return copy;
    }

    public boolean isObject() {
        return value instanceof Map<?, ?>;
    }

    @Override
    public String toString() {
        return write(value);
    }

    private static final class Parser {
        private final String text;
        private int position;
        private int depth;

        Parser(String text) {
            this.text = text;
        }

        Object value() {
            skipSpaces();
            if (++depth > 64) {
                throw error("aninhamento excessivo");
            }
            var result = switch (peek()) {
                case '{' -> object();
                case '[' -> array();
                case '"' -> string();
                case 't' -> literal("true", Boolean.TRUE);
                case 'f' -> literal("false", Boolean.FALSE);
                case 'n' -> literal("null", null);
                default -> number();
            };
            depth--;
            return result;
        }

        void end() {
            skipSpaces();
            if (position < text.length()) {
                throw error("conteúdo após o fim");
            }
        }

        private Map<String, Object> object() {
            var map = new LinkedHashMap<String, Object>();
            position++;
            if (consume('}')) {
                return map;
            }
            do {
                skipSpaces();
                var key = string();
                expect(':');
                map.put(key, value());
            } while (consume(','));
            expect('}');
            return map;
        }

        private List<Object> array() {
            var list = new ArrayList<>();
            position++;
            if (consume(']')) {
                return list;
            }
            do {
                list.add(value());
            } while (consume(','));
            expect(']');
            return list;
        }

        private String string() {
            if (peek() != '"') {
                throw error("texto esperado");
            }
            position++;
            var out = new StringBuilder();
            while (true) {
                char current = next();
                if (current == '"') {
                    return out.toString();
                }
                if (current != '\\') {
                    out.append(current);
                    continue;
                }
                char escape = next();
                switch (escape) {
                    case 'n' -> out.append('\n');
                    case 't' -> out.append('\t');
                    case 'r' -> out.append('\r');
                    case 'b' -> out.append('\b');
                    case 'f' -> out.append('\f');
                    case 'u' -> {
                        if (position + 4 > text.length()) {
                            throw error("escape incompleto");
                        }
                        out.append((char) Integer.parseInt(text.substring(position, position + 4), 16));
                        position += 4;
                    }
                    default -> out.append(escape);
                }
            }
        }

        private BigDecimal number() {
            int start = position;
            while (position < text.length() && "+-.eE0123456789".indexOf(text.charAt(position)) >= 0) {
                position++;
            }
            if (start == position) {
                throw error("valor inesperado");
            }
            return new BigDecimal(text.substring(start, position));
        }

        private Object literal(String word, Object result) {
            if (!text.startsWith(word, position)) {
                throw error("valor inesperado");
            }
            position += word.length();
            return result;
        }

        private void skipSpaces() {
            while (position < text.length() && Character.isWhitespace(text.charAt(position))) {
                position++;
            }
        }

        private char peek() {
            if (position >= text.length()) {
                throw error("fim inesperado");
            }
            return text.charAt(position);
        }

        private char next() {
            char current = peek();
            position++;
            return current;
        }

        private boolean consume(char expected) {
            skipSpaces();
            if (position < text.length() && text.charAt(position) == expected) {
                position++;
                return true;
            }
            return false;
        }

        private void expect(char expected) {
            if (!consume(expected)) {
                throw error("esperado '" + expected + "'");
            }
        }

        private IllegalArgumentException error(String reason) {
            return new IllegalArgumentException("JSON inválido na posição " + position + ": " + reason);
        }
    }

    private static final class Writer {
        static void write(StringBuilder out, Object value) {
            switch (value) {
                case null -> out.append("null");
                case Json json -> write(out, json.value);
                case String text -> quote(out, text);
                case Map<?, ?> map -> {
                    out.append('{');
                    var separator = "";
                    for (var entry : map.entrySet()) {
                        out.append(separator);
                        quote(out, String.valueOf(entry.getKey()));
                        out.append(':');
                        write(out, entry.getValue());
                        separator = ",";
                    }
                    out.append('}');
                }
                case List<?> list -> {
                    out.append('[');
                    var separator = "";
                    for (var item : list) {
                        out.append(separator);
                        write(out, item);
                        separator = ",";
                    }
                    out.append(']');
                }
                default -> out.append(value);
            }
        }

        private static void quote(StringBuilder out, String text) {
            out.append('"');
            for (int i = 0; i < text.length(); i++) {
                char current = text.charAt(i);
                switch (current) {
                    case '"' -> out.append("\\\"");
                    case '\\' -> out.append("\\\\");
                    case '\n' -> out.append("\\n");
                    case '\r' -> out.append("\\r");
                    case '\t' -> out.append("\\t");
                    default -> {
                        if (current < 0x20) {
                            out.append(String.format("\\u%04x", (int) current));
                        } else {
                            out.append(current);
                        }
                    }
                }
            }
            out.append('"');
        }
    }
}
