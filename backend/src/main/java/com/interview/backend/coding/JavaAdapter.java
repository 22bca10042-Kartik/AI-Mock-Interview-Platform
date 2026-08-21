package com.interview.backend.coding;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

@Component
public class JavaAdapter implements LanguageAdapter {

    @Override
    public String id() {
        return "java";
    }

    @Override
    public int judge0LanguageId() {
        return 62; // Java (OpenJDK 13)
    }

    @Override
    public String starterCode(FunctionSignature signature) {
        String params = signature.params().stream()
                .map(p -> javaType(p.type()) + " " + p.name())
                .collect(Collectors.joining(", "));
        return "class Solution {\n"
                + "    public " + javaType(signature.returnType()) + " "
                + signature.functionName() + "(" + params + ") {\n"
                + "        // Write your solution here\n"
                + "        \n"
                + "    }\n"
                + "}\n";
    }

    private String javaType(SignatureType type) {
        return switch (type) {
            case INT -> "int";
            case LONG -> "long";
            case DOUBLE -> "double";
            case BOOLEAN -> "boolean";
            case STRING -> "String";
            case INT_ARRAY -> "int[]";
            case LONG_ARRAY -> "long[]";
            case DOUBLE_ARRAY -> "double[]";
            case BOOLEAN_ARRAY -> "boolean[]";
            case STRING_ARRAY -> "String[]";
            case INT_MATRIX -> "int[][]";
            case STRING_MATRIX -> "String[][]";
            case VOID -> "void";
        };
    }

    @Override
    public String buildProgram(FunctionSignature signature, String userCode, List<JsonNode> testArgs) {
        StringBuilder out = new StringBuilder();
        // Judge0 compiles Java as Main.java, so the driver must be the public class
        // and the candidate's Solution stays package-private alongside it.
        out.append("import java.util.*;\n\n")
                .append(stripPublic(userCode)).append("\n\n")
                .append("public class Main {\n")
                .append(serialisers());

        out.append("    public static void main(String[] args) {\n");
        for (int i = 0; i < testArgs.size(); i++) {
            JsonNode args_ = testArgs.get(i);
            out.append("        {\n            Solution __sol = new Solution();\n");
            for (int p = 0; p < signature.params().size(); p++) {
                FunctionSignature.Param param = signature.params().get(p);
                JsonNode value = p < args_.size() ? args_.get(p) : null;
                out.append("            ").append(javaType(param.type())).append(" __a").append(p)
                        .append(" = ").append(literal(param.type(), value)).append(";\n");
            }
            String call = "__sol." + signature.functionName() + "("
                    + IntStream.range(0, signature.params().size())
                    .mapToObj(p -> "__a" + p).collect(Collectors.joining(", ")) + ")";

            // One case per try block, so a case that throws is charged to itself
            // and the remaining cases still run.
            out.append("            try {\n");
            if (signature.returnType() == SignatureType.VOID) {
                out.append("                ").append(call).append(";\n")
                        .append("                __emit(").append(i).append(", \"null\");\n");
            } else {
                out.append("                __emit(").append(i).append(", __ser(")
                        .append(call).append("));\n");
            }
            out.append("            } catch (Throwable __t) {\n")
                    .append("                __err(").append(i).append(", __t);\n")
                    .append("            }\n");
            out.append("        }\n");
        }
        out.append("    }\n}\n");
        return out.toString();
    }

    /** A public Solution class would clash with the public driver class. */
    private String stripPublic(String userCode) {
        return userCode.replaceAll("(?m)^\\s*public\\s+class\\s+Solution", "class Solution");
    }

    private String serialisers() {
        return """
                    static void __emit(int i, String value) {
                        System.out.println("@@" + i + "@@" + value);
                        System.out.flush();
                    }
                    static void __err(int i, Throwable t) {
                        String m = t.getClass().getSimpleName();
                        if (t.getMessage() != null) m += ": " + t.getMessage().replace('\\n', ' ');
                        System.out.println("@@" + i + "@@!!" + m);
                        System.out.flush();
                    }
                    static String __ser(int v) { return String.valueOf(v); }
                    static String __ser(long v) { return String.valueOf(v); }
                    static String __ser(double v) { return String.format("%.10f", v); }
                    static String __ser(boolean v) { return v ? "true" : "false"; }
                    static String __ser(String v) {
                        if (v == null) return "null";
                        StringBuilder sb = new StringBuilder("\\"");
                        for (char c : v.toCharArray()) {
                            if (c == '"' || c == '\\\\') sb.append('\\\\').append(c);
                            else if (c == '\\n') sb.append("\\\\n");
                            else sb.append(c);
                        }
                        return sb.append('"').toString();
                    }
                    static String __ser(int[] v) {
                        if (v == null) return "null";
                        StringBuilder sb = new StringBuilder("[");
                        for (int i = 0; i < v.length; i++) { if (i > 0) sb.append(','); sb.append(v[i]); }
                        return sb.append(']').toString();
                    }
                    static String __ser(long[] v) {
                        if (v == null) return "null";
                        StringBuilder sb = new StringBuilder("[");
                        for (int i = 0; i < v.length; i++) { if (i > 0) sb.append(','); sb.append(v[i]); }
                        return sb.append(']').toString();
                    }
                    static String __ser(double[] v) {
                        if (v == null) return "null";
                        StringBuilder sb = new StringBuilder("[");
                        for (int i = 0; i < v.length; i++) { if (i > 0) sb.append(','); sb.append(__ser(v[i])); }
                        return sb.append(']').toString();
                    }
                    static String __ser(boolean[] v) {
                        if (v == null) return "null";
                        StringBuilder sb = new StringBuilder("[");
                        for (int i = 0; i < v.length; i++) { if (i > 0) sb.append(','); sb.append(v[i]); }
                        return sb.append(']').toString();
                    }
                    static String __ser(String[] v) {
                        if (v == null) return "null";
                        StringBuilder sb = new StringBuilder("[");
                        for (int i = 0; i < v.length; i++) { if (i > 0) sb.append(','); sb.append(__ser(v[i])); }
                        return sb.append(']').toString();
                    }
                    static String __ser(int[][] v) {
                        if (v == null) return "null";
                        StringBuilder sb = new StringBuilder("[");
                        for (int i = 0; i < v.length; i++) { if (i > 0) sb.append(','); sb.append(__ser(v[i])); }
                        return sb.append(']').toString();
                    }
                    static String __ser(String[][] v) {
                        if (v == null) return "null";
                        StringBuilder sb = new StringBuilder("[");
                        for (int i = 0; i < v.length; i++) { if (i > 0) sb.append(','); sb.append(__ser(v[i])); }
                        return sb.append(']').toString();
                    }

                """;
    }

    private String literal(SignatureType type, JsonNode value) {
        if (value == null || value.isNull()) {
            return type.isArray() ? "null" : (type == SignatureType.STRING ? "null" : "0");
        }
        return switch (type) {
            case INT -> value.asText();
            case LONG -> value.asText() + "L";
            case DOUBLE -> value.asText();
            case BOOLEAN -> value.asBoolean() ? "true" : "false";
            case STRING -> javaString(value.asText());
            default -> "new " + javaType(type) + arrayInit(type, value);
        };
    }

    private String arrayInit(SignatureType type, JsonNode value) {
        SignatureType element = type.elementType();
        StringBuilder sb = new StringBuilder("{");
        for (int i = 0; i < value.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            JsonNode item = value.get(i);
            // Nested arrays use a bare initialiser, not another `new T[]`.
            sb.append(element.isArray() ? arrayInit(element, item) : literal(element, item));
        }
        return sb.append("}").toString();
    }

    private String javaString(String raw) {
        StringBuilder sb = new StringBuilder("\"");
        for (char c : raw.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\t' -> sb.append("\\t");
                default -> sb.append(c);
            }
        }
        return sb.append("\"").toString();
    }
}
