package com.interview.backend.coding;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * C has no vectors, so arrays follow the convention candidates already know from
 * LeetCode: an array parameter becomes a pointer plus its length, a matrix becomes
 * a pointer-to-pointer plus its row count and per-row column sizes, and a function
 * returning either takes trailing out-parameters for the sizes.
 */
@Component
public class CAdapter implements LanguageAdapter {

    @Override
    public String id() {
        return "c";
    }

    @Override
    public int judge0LanguageId() {
        return 50; // C (GCC 9.2.0)
    }

    /** Arrays of strings inside a matrix would need char*** bookkeeping to no real gain. */
    public boolean supports(FunctionSignature signature) {
        if (signature.returnType() == SignatureType.STRING_MATRIX) {
            return false;
        }
        return signature.params().stream()
                .noneMatch(p -> p.type() == SignatureType.STRING_MATRIX);
    }

    @Override
    public String starterCode(FunctionSignature signature) {
        return "#include <stdio.h>\n"
                + "#include <stdlib.h>\n"
                + "#include <string.h>\n"
                + "#include <stdbool.h>\n\n"
                + cType(signature.returnType()) + " " + signature.functionName()
                + "(" + paramList(signature) + ") {\n"
                + "    // Write your solution here\n"
                + "    \n"
                + "}\n";
    }

    private String paramList(FunctionSignature signature) {
        List<String> parts = new ArrayList<>();
        for (FunctionSignature.Param p : signature.params()) {
            if (p.type().isMatrix()) {
                parts.add(cType(p.type().elementType()) + "* " + p.name());
                parts.add("int " + p.name() + "Size");
                parts.add("int* " + p.name() + "ColSize");
            } else if (p.type().isArray()) {
                parts.add(cType(p.type().elementType()) + "* " + p.name());
                parts.add("int " + p.name() + "Size");
            } else {
                parts.add(cType(p.type()) + " " + p.name());
            }
        }
        if (signature.returnType().isMatrix()) {
            parts.add("int* returnSize");
            parts.add("int** returnColumnSizes");
        } else if (signature.returnType().isArray()) {
            parts.add("int* returnSize");
        }
        return String.join(", ", parts);
    }

    private String cType(SignatureType type) {
        return switch (type) {
            case INT -> "int";
            case LONG -> "long long";
            case DOUBLE -> "double";
            case BOOLEAN -> "bool";
            case STRING -> "char*";
            case INT_ARRAY -> "int*";
            case LONG_ARRAY -> "long long*";
            case DOUBLE_ARRAY -> "double*";
            case BOOLEAN_ARRAY -> "bool*";
            case STRING_ARRAY -> "char**";
            case INT_MATRIX -> "int**";
            case STRING_MATRIX -> "char***";
            case VOID -> "void";
        };
    }

    @Override
    public String buildProgram(FunctionSignature signature, String userCode, List<JsonNode> testArgs) {
        StringBuilder out = new StringBuilder();
        out.append("#include <stdio.h>\n#include <stdlib.h>\n#include <string.h>\n")
                .append("#include <stdbool.h>\n#include <setjmp.h>\n#include <signal.h>\n\n")
                .append(faultGuard())
                .append(userCode).append("\n\n")
                .append("int main() {\n")
                .append("    __installGuard();\n");

        for (int i = 0; i < testArgs.size(); i++) {
            JsonNode args = testArgs.get(i);
            out.append("    {\n")
                    .append("        __signal = 0;\n")
                    .append("        if (sigsetjmp(__jump, 1) == 0) {\n");

            List<String> callArgs = new ArrayList<>();
            for (int p = 0; p < signature.params().size(); p++) {
                FunctionSignature.Param param = signature.params().get(p);
                JsonNode value = p < args.size() ? args.get(p) : null;
                SignatureType type = param.type();

                if (type.isMatrix()) {
                    out.append(matrixLocals(p, type, value));
                    callArgs.add("__a" + p);
                    callArgs.add(String.valueOf(value == null ? 0 : value.size()));
                    callArgs.add("__a" + p + "_cols");
                } else if (type.isArray()) {
                    out.append("            ").append(cType(type.elementType()))
                            .append(" __a").append(p)
                            .append("[] = ").append(arrayLiteral(type, value)).append(";\n");
                    callArgs.add("__a" + p);
                    callArgs.add(String.valueOf(value == null ? 0 : value.size()));
                } else {
                    out.append("            ").append(cType(type)).append(" __a").append(p)
                            .append(" = ").append(scalarLiteral(type, value)).append(";\n");
                    callArgs.add("__a" + p);
                }
            }

            SignatureType ret = signature.returnType();
            if (ret.isMatrix()) {
                out.append("            int __rs = 0;\n")
                        .append("            int* __rcs = NULL;\n");
                callArgs.add("&__rs");
                callArgs.add("&__rcs");
            } else if (ret.isArray()) {
                out.append("            int __rs = 0;\n");
                callArgs.add("&__rs");
            }

            String call = signature.functionName() + "(" + String.join(", ", callArgs) + ")";
            out.append(emit(i, ret, call));

            out.append("        } else {\n")
                    .append("            printf(\"").append(CASE_PREFIX).append("%d")
                    .append(CASE_SEPARATOR).append(ERROR_MARKER)
                    .append("Runtime error (%s)\\n\", ").append(i)
                    .append(", __signalName(__signal));\n")
                    .append("            fflush(stdout);\n")
                    .append("        }\n")
                    .append("    }\n");
        }
        out.append("    return 0;\n}\n");
        return out.toString();
    }

    /**
     * A null dereference or a division by zero kills the whole process, which would
     * lose every test case after it. Catching the signal and jumping back lets the
     * crash be reported against the single case that caused it.
     *
     * Stack exhaustion from runaway recursion still ends the process - there is no
     * stack left to run a handler on - and the cases after it are reported as
     * producing no output.
     */
    private String faultGuard() {
        return """
                static sigjmp_buf __jump;
                static volatile sig_atomic_t __signal = 0;

                static const char* __signalName(int s) {
                    switch (s) {
                        case SIGSEGV: return "invalid memory access";
                        case SIGFPE:  return "division by zero";
                        case SIGABRT: return "aborted";
                        case SIGBUS:  return "bus error";
                        default:      return "signal";
                    }
                }

                static void __onSignal(int s) {
                    __signal = s;
                    siglongjmp(__jump, 1);
                }

                static void __installGuard(void) {
                    struct sigaction __sa;
                    memset(&__sa, 0, sizeof(__sa));
                    __sa.sa_handler = __onSignal;
                    __sa.sa_flags = SA_NODEFER;
                    sigemptyset(&__sa.sa_mask);
                    sigaction(SIGSEGV, &__sa, NULL);
                    sigaction(SIGFPE, &__sa, NULL);
                    sigaction(SIGABRT, &__sa, NULL);
                    sigaction(SIGBUS, &__sa, NULL);
                }

                """;
    }

    /** Rows as named arrays, then an array of pointers to them, plus the column sizes. */
    private String matrixLocals(int index, SignatureType type, JsonNode value) {
        SignatureType row = type.elementType();
        String element = cType(row.elementType());
        StringBuilder sb = new StringBuilder();
        int rows = value == null ? 0 : value.size();

        if (rows == 0) {
            sb.append("            ").append(element).append("* __a").append(index)
                    .append("[] = { NULL };\n");
            sb.append("            int __a").append(index).append("_cols[] = { 0 };\n");
            return sb.toString();
        }

        StringBuilder pointers = new StringBuilder();
        StringBuilder columns = new StringBuilder();
        for (int r = 0; r < rows; r++) {
            JsonNode rowNode = value.get(r);
            sb.append("            ").append(element).append(" __a").append(index)
                    .append("_r").append(r).append("[] = ")
                    .append(arrayLiteral(row, rowNode)).append(";\n");
            if (r > 0) {
                pointers.append(", ");
                columns.append(", ");
            }
            pointers.append("__a").append(index).append("_r").append(r);
            columns.append(rowNode == null ? 0 : rowNode.size());
        }
        sb.append("            ").append(element).append("* __a").append(index)
                .append("[] = { ").append(pointers).append(" };\n");
        sb.append("            int __a").append(index).append("_cols[] = { ")
                .append(columns).append(" };\n");
        return sb.toString();
    }

    /**
     * Calls the solution first and only then writes the case marker.
     *
     * printf to a pipe is buffered, so a marker written before the call would still
     * be sitting in the buffer when a fault jumps to the error branch, and the case
     * would be reported twice on one line.
     */
    private String emit(int index, SignatureType ret, String call) {
        String marker = "            printf(\"" + CASE_PREFIX + "%d" + CASE_SEPARATOR
                + "\", " + index + ");\n";
        StringBuilder sb = new StringBuilder("            {\n");

        if (ret == SignatureType.VOID) {
            sb.append("            ").append(call).append(";\n")
                    .append(marker)
                    .append("            printf(\"null\\n\");\n");
            return sb.append("            }\n            fflush(stdout);\n").toString();
        }

        sb.append("            ").append(cType(ret)).append(" __r = ").append(call).append(";\n")
                .append(marker);

        switch (ret) {
            case INT -> sb.append("            printf(\"%d\\n\", __r);\n");
            case LONG -> sb.append("            printf(\"%lld\\n\", __r);\n");
            case DOUBLE -> sb.append("            printf(\"%.10f\\n\", __r);\n");
            case BOOLEAN -> sb.append("            printf(\"%s\\n\", __r ? \"true\" : \"false\");\n");
            case STRING -> sb.append("            printf(\"\\\"\");\n")
                    .append("            for (char* __p = __r; __p && *__p; __p++) {\n")
                    .append("                if (*__p == '\\\"' || *__p == '\\\\') printf(\"\\\\%c\", *__p);\n")
                    .append("                else if (*__p == '\\n') printf(\"\\\\n\");\n")
                    .append("                else putchar(*__p);\n")
                    .append("            }\n")
                    .append("            printf(\"\\\"\\n\");\n");
            case INT_MATRIX -> sb.append("            printf(\"[\");\n")
                    .append("            for (int __i = 0; __i < __rs; __i++) {\n")
                    .append("                if (__i) printf(\",\");\n")
                    .append("                int __n = __rcs ? __rcs[__i] : 0;\n")
                    .append("                printf(\"[\");\n")
                    .append("                for (int __j = 0; __j < __n; __j++) {\n")
                    .append("                    if (__j) printf(\",\");\n")
                    .append("                    printf(\"%d\", __r[__i][__j]);\n")
                    .append("                }\n")
                    .append("                printf(\"]\");\n")
                    .append("            }\n            printf(\"]\\n\");\n");
            default -> {
                String fmt = switch (ret) {
                    case LONG_ARRAY -> "%lld";
                    case DOUBLE_ARRAY -> "%.10f";
                    default -> "%d";
                };
                sb.append("            printf(\"[\");\n")
                        .append("            for (int __i = 0; __i < __rs; __i++) {\n")
                        .append("                if (__i) printf(\",\");\n");
                if (ret == SignatureType.BOOLEAN_ARRAY) {
                    sb.append("                printf(\"%s\", __r[__i] ? \"true\" : \"false\");\n");
                } else if (ret == SignatureType.STRING_ARRAY) {
                    sb.append("                printf(\"\\\"%s\\\"\", __r[__i]);\n");
                } else {
                    sb.append("                printf(\"").append(fmt).append("\", __r[__i]);\n");
                }
                sb.append("            }\n            printf(\"]\\n\");\n");
            }
        }
        return sb.append("            }\n            fflush(stdout);\n").toString();
    }

    private String scalarLiteral(SignatureType type, JsonNode value) {
        if (value == null || value.isNull()) {
            return type == SignatureType.STRING ? "\"\"" : "0";
        }
        return switch (type) {
            case BOOLEAN -> value.asBoolean() ? "true" : "false";
            case STRING -> cString(value.asText());
            default -> value.asText();
        };
    }

    private String arrayLiteral(SignatureType type, JsonNode value) {
        SignatureType element = type.elementType();
        if (value == null || value.size() == 0) {
            // A zero-length array initialiser is not valid C.
            return element == SignatureType.STRING ? "{ \"\" }" : "{ 0 }";
        }
        StringBuilder sb = new StringBuilder("{");
        for (int i = 0; i < value.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(scalarLiteral(element, value.get(i)));
        }
        return sb.append("}").toString();
    }

    private String cString(String raw) {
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
