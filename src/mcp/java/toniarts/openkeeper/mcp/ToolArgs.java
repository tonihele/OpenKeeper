/*
 * Copyright (C) 2014-2026 OpenKeeper
 *
 * OpenKeeper is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * OpenKeeper is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with OpenKeeper.  If not, see <http://www.gnu.org/licenses/>.
 */
package toniarts.openkeeper.mcp;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Map;
import java.util.Set;

/**
 * The checked arguments of a tool call. Every problem is a {@link ToolException} with a message for the caller.
 */
final class ToolArgs {

    private final Map<String, Object> values;

    private final Set<String> known;
    private final String usage;

    ToolArgs(Map<String, Object> values, Set<String> known) {
        this(values, known, "");
    }

    /**
     * @param usage the arguments of the tool as {@link ToolRegistry#usage}, added to every problem with an argument
     */
    ToolArgs(Map<String, Object> values, Set<String> known, String usage) {
        this.values = values == null ? Map.of() : values;
        this.known = known;
        this.usage = usage;
        for (String name : this.values.keySet()) {
            if (!known.contains(name)) {
                throw problem("unknown argument '" + name + "'" + (known.isEmpty() ? ", this tool takes none" : ", expected one of " + known));
            }
        }
    }

    private ToolException problem(String message) {
        return new ToolException(usage.isEmpty() ? message : message + ". Arguments: " + usage);
    }

    /** A tool may only read arguments that its schema declares, so that the schema tells the caller all of them */
    private void declared(String name) {
        if (!known.contains(name)) {
            throw new IllegalStateException("the tool reads the argument '" + name + "' but its schema does not declare it, declared: " + known);
        }
    }

    /** Whether the tool's schema has the argument at all, for code that several argument sets call */
    boolean declares(String name) {
        return known.contains(name);
    }

    /** Whether the argument was given, also with the value null (that is how a tool is told to end something) */
    boolean given(String name) {
        declared(name);
        return values.containsKey(name);
    }

    boolean has(String name) {
        declared(name);
        return values.get(name) != null;
    }

    /** The argument as it was given, for a tool that checks a structure itself */
    Object value(String name) {
        declared(name);
        return values.get(name);
    }

    long integer(String name, long min, long max) {
        declared(name);
        Object value = values.get(name);
        if (value == null) {
            throw problem("missing argument '" + name + "'");
        }
        long result = toLong(name, value);
        if (result < min || result > max) {
            throw problem("'" + name + "' must be from " + min + " to " + max + ", was " + result);
        }
        return result;
    }

    long integer(String name, long min, long max, long defaultValue) {
        return has(name) ? integer(name, min, max) : defaultValue;
    }

    /** A non-empty array of whole numbers */
    java.util.List<Long> integers(String name) {
        declared(name);
        Object value = values.get(name);
        if (value == null) {
            throw problem("missing argument '" + name + "'");
        }
        if (!(value instanceof java.util.List<?> list) || list.isEmpty()) {
            throw problem("'" + name + "' must be a non-empty array of whole numbers");
        }
        return list.stream().map(v -> toLong(name, v)).toList();
    }

    double number(String name, double min, double max) {
        declared(name);
        Object value = values.get(name);
        if (value == null) {
            throw problem("missing argument '" + name + "'");
        }
        if (!(value instanceof Number number)) {
            throw problem("'" + name + "' must be a number");
        }
        double result = number.doubleValue();
        if (!(result >= min && result <= max)) {
            throw problem("'" + name + "' must be from " + min + " to " + max + ", was " + result);
        }
        return result;
    }

    boolean bool(String name) {
        declared(name);
        Object value = values.get(name);
        if (!(value instanceof Boolean flag)) {
            throw problem("'" + name + "' must be true or false");
        }
        return flag;
    }

    String string(String name) {
        declared(name);
        Object value = values.get(name);
        if (value == null) {
            throw problem("missing argument '" + name + "'");
        }
        if (!(value instanceof String text) || text.isBlank()) {
            throw problem("'" + name + "' must be a non-empty string");
        }
        return text.trim();
    }

    /** An argument that may be a text or a whole number, as text */
    String text(String name) {
        declared(name);
        Object value = values.get(name);
        return value instanceof Number ? String.valueOf(toLong(name, value)) : string(name);
    }

    /** The text of an argument as it was given, not trimmed and not checked for blanks: a name or value matches exactly */
    String exact(String name) {
        declared(name);
        if (!(values.get(name) instanceof String text)) {
            throw problem("'" + name + "' must be a text");
        }
        return text;
    }

    private long toLong(String name, Object value) {
        if (value instanceof Integer || value instanceof Long || value instanceof Short || value instanceof Byte) {
            return ((Number) value).longValue();
        }
        try {
            if (value instanceof BigInteger big) {
                return big.longValueExact();
            }
            if (value instanceof Number number) {
                return new BigDecimal(number.toString()).longValueExact();
            }
        } catch (ArithmeticException | NumberFormatException e) {
            throw problem("'" + name + "' must be a whole number, was " + value);
        }
        throw problem("'" + name + "' must be a whole number");
    }
}
