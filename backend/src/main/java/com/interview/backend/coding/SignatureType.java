package com.interview.backend.coding;

/**
 * The value types a coding problem's parameters and return value may use.
 *
 * Deliberately small. Every type here can be written as a literal in all five
 * supported languages and compared unambiguously, which is what lets one problem
 * definition drive C, C++, Java, Python and JavaScript without per-language rules
 * in the problem itself.
 */
public enum SignatureType {

    INT("int"),
    LONG("long"),
    DOUBLE("double"),
    BOOLEAN("boolean"),
    STRING("string"),
    INT_ARRAY("int[]"),
    LONG_ARRAY("long[]"),
    DOUBLE_ARRAY("double[]"),
    BOOLEAN_ARRAY("boolean[]"),
    STRING_ARRAY("string[]"),
    INT_MATRIX("int[][]"),
    STRING_MATRIX("string[][]"),
    VOID("void");

    private final String wireName;

    SignatureType(String wireName) {
        this.wireName = wireName;
    }

    public String wireName() {
        return wireName;
    }

    public boolean isArray() {
        return this == INT_ARRAY || this == LONG_ARRAY || this == DOUBLE_ARRAY
                || this == BOOLEAN_ARRAY || this == STRING_ARRAY
                || this == INT_MATRIX || this == STRING_MATRIX;
    }

    public boolean isMatrix() {
        return this == INT_MATRIX || this == STRING_MATRIX;
    }

    /** Element type of an array type; the type itself when it is already scalar. */
    public SignatureType elementType() {
        return switch (this) {
            case INT_ARRAY -> INT;
            case LONG_ARRAY -> LONG;
            case DOUBLE_ARRAY -> DOUBLE;
            case BOOLEAN_ARRAY -> BOOLEAN;
            case STRING_ARRAY -> STRING;
            case INT_MATRIX -> INT_ARRAY;
            case STRING_MATRIX -> STRING_ARRAY;
            default -> this;
        };
    }

    /**
     * Accepts the spellings a model is likely to produce ("integer", "List[int]",
     * "vector&lt;int&gt;") rather than only the canonical name, so a generated problem
     * does not fail on a cosmetic mismatch.
     */
    public static SignatureType from(String raw) {
        if (raw == null || raw.isBlank()) {
            return STRING;
        }
        String s = raw.trim().toLowerCase().replace(" ", "");

        // Peel one collection layer at a time and count how deep it went, so that
        // "int[]", "List[int]" and "vector<int>" all land on one dimension while
        // "int[][]" and "List[List[int]]" land on two.
        int depth = 0;
        boolean peeled = true;
        while (peeled && depth < 4) {
            peeled = false;
            for (String wrapper : WRAPPERS) {
                if (s.startsWith(wrapper) && s.length() > wrapper.length()) {
                    s = s.substring(wrapper.length());
                    if (s.endsWith("]") || s.endsWith(">")) {
                        s = s.substring(0, s.length() - 1);
                    }
                    depth++;
                    peeled = true;
                    break;
                }
            }
            if (!peeled && s.endsWith("[]")) {
                s = s.substring(0, s.length() - 2);
                depth++;
                peeled = true;
            }
        }

        SignatureType scalar = scalarFor(s);

        if (depth == 0) {
            return scalar;
        }
        if (depth >= 2) {
            return scalar == STRING ? STRING_MATRIX : INT_MATRIX;
        }
        return switch (scalar) {
            case INT -> INT_ARRAY;
            case LONG -> LONG_ARRAY;
            case DOUBLE -> DOUBLE_ARRAY;
            case BOOLEAN -> BOOLEAN_ARRAY;
            default -> STRING_ARRAY;
        };
    }

    private static final String[] WRAPPERS = {
            "list[", "list<", "vector<", "array<", "arraylist<", "set<", "tuple[", "sequence["
    };

    private static SignatureType scalarFor(String base) {
        return switch (base) {
            case "int", "integer", "number", "num" -> INT;
            case "long", "int64", "bigint" -> LONG;
            case "double", "float", "decimal", "real" -> DOUBLE;
            case "bool", "boolean" -> BOOLEAN;
            case "void", "none", "null" -> VOID;
            default -> STRING;
        };
    }

    /** The spellings that map to a real type rather than falling back to text. */
    private static final java.util.Set<String> KNOWN_BASES = java.util.Set.of(
            "int", "integer", "number", "num",
            "long", "int64", "bigint",
            "double", "float", "decimal", "real",
            "bool", "boolean",
            "void", "none", "null",
            "string", "str", "text", "char");

    /**
     * Whether this type is one the judge can actually build, call and compare.
     *
     * A generated problem asking for a TreeNode or a ListNode would otherwise be
     * silently treated as text and become unsolvable, so problems that use one are
     * rejected before they ever reach a candidate.
     */
    public static boolean isKnown(String raw) {
        if (raw == null || raw.isBlank()) {
            return false;
        }
        String s = raw.trim().toLowerCase().replace(" ", "");
        int depth = 0;
        boolean peeled = true;
        while (peeled && depth < 4) {
            peeled = false;
            for (String wrapper : WRAPPERS) {
                if (s.startsWith(wrapper) && s.length() > wrapper.length()) {
                    s = s.substring(wrapper.length());
                    if (s.endsWith("]") || s.endsWith(">")) {
                        s = s.substring(0, s.length() - 1);
                    }
                    depth++;
                    peeled = true;
                    break;
                }
            }
            if (!peeled && s.endsWith("[]")) {
                s = s.substring(0, s.length() - 2);
                depth++;
                peeled = true;
            }
        }
        if (depth > 2) {
            return false;
        }
        if (depth == 2 && scalarFor(s) != STRING && scalarFor(s) != INT) {
            // Only int and string matrices have a representation in every language.
            return false;
        }
        return KNOWN_BASES.contains(s);
    }
}
