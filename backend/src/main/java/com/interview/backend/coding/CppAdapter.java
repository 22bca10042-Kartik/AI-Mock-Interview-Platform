package com.interview.backend.coding;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

@Component
public class CppAdapter implements LanguageAdapter {

    @Override
    public String id() {
        return "cpp";
    }

    @Override
    public int judge0LanguageId() {
        return 54; // C++ (GCC 9.2.0)
    }

    @Override
    public String starterCode(FunctionSignature signature) {
        String params = signature.params().stream()
                .map(p -> declType(p.type()) + " " + p.name())
                .collect(Collectors.joining(", "));
        return "#include <bits/stdc++.h>\n"
                + "using namespace std;\n\n"
                + "class Solution {\n"
                + "public:\n"
                + "    " + returnType(signature.returnType()) + " "
                + signature.functionName() + "(" + params + ") {\n"
                + "        // Write your solution here\n"
                + "        \n"
                + "    }\n"
                + "};\n";
    }

    /** Arrays arrive by reference, matching what candidates expect from LeetCode. */
    private String declType(SignatureType type) {
        return switch (type) {
            case INT -> "int";
            case LONG -> "long long";
            case DOUBLE -> "double";
            case BOOLEAN -> "bool";
            case STRING -> "string";
            case INT_ARRAY -> "vector<int>&";
            case LONG_ARRAY -> "vector<long long>&";
            case DOUBLE_ARRAY -> "vector<double>&";
            case BOOLEAN_ARRAY -> "vector<bool>&";
            case STRING_ARRAY -> "vector<string>&";
            case INT_MATRIX -> "vector<vector<int>>&";
            case STRING_MATRIX -> "vector<vector<string>>&";
            case VOID -> "void";
        };
    }

    private String returnType(SignatureType type) {
        return declType(type).replace("&", "");
    }

    /** Value type without the reference, for declaring the local that gets passed in. */
    private String valueType(SignatureType type) {
        return returnType(type);
    }

    @Override
    public String buildProgram(FunctionSignature signature, String userCode, List<JsonNode> testArgs) {
        StringBuilder out = new StringBuilder();
        out.append("#include <bits/stdc++.h>\n")
                .append("#include <csetjmp>\n#include <csignal>\n#include <cstring>\n")
                .append("using namespace std;\n\n")
                .append(stripIncludes(userCode)).append("\n\n")
                .append(serialisers())
                .append(faultGuard())
                .append("int main() {\n")
                .append("    __installGuard();\n");

        for (int i = 0; i < testArgs.size(); i++) {
            JsonNode args = testArgs.get(i);
            String marker = "\"" + CASE_PREFIX + "\" << " + i + " << \"" + CASE_SEPARATOR + "\"";

            out.append("    {\n")
                    .append("        __signal = 0;\n")
                    .append("        if (sigsetjmp(__jump, 1) == 0) {\n")
                    .append("            try {\n")
                    .append("                Solution __sol;\n");

            for (int p = 0; p < signature.params().size(); p++) {
                FunctionSignature.Param param = signature.params().get(p);
                JsonNode value = p < args.size() ? args.get(p) : null;
                out.append("                ").append(valueType(param.type()))
                        .append(" __a").append(p)
                        .append(" = ").append(literal(param.type(), value)).append(";\n");
            }

            String call = "__sol." + signature.functionName() + "("
                    + java.util.stream.IntStream.range(0, signature.params().size())
                    .mapToObj(p -> "__a" + p)
                    .collect(Collectors.joining(", ")) + ")";

            if (signature.returnType() == SignatureType.VOID) {
                out.append("                ").append(call).append(";\n")
                        .append("                cout << ").append(marker)
                        .append(" << \"null\" << endl;\n");
            } else {
                out.append("                auto __r = ").append(call).append(";\n")
                        .append("                cout << ").append(marker)
                        .append(" << __ser(__r) << endl;\n");
            }

            // A throw is charged to this case only; the next case still runs.
            out.append("            } catch (const exception& __e) {\n")
                    .append("                cout << ").append(marker).append(" << \"")
                    .append(ERROR_MARKER).append("\" << __e.what() << endl;\n")
                    .append("            } catch (...) {\n")
                    .append("                cout << ").append(marker).append(" << \"")
                    .append(ERROR_MARKER).append("Unknown exception\" << endl;\n")
                    .append("            }\n")
                    .append("        } else {\n")
                    .append("            cout << ").append(marker).append(" << \"")
                    .append(ERROR_MARKER)
                    .append("Runtime error (\" << __signalName(__signal) << \")\" << endl;\n")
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

                static void __installGuard() {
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

    /**
     * The driver supplies its own includes; a duplicated #include or `using namespace`
     * from the candidate's editor is harmless but a duplicated one of some headers is
     * not, so they are dropped from the pasted code.
     */
    private String stripIncludes(String userCode) {
        return userCode.replaceAll("(?m)^\\s*#include\\s*<bits/stdc\\+\\+\\.h>\\s*$", "")
                .replaceAll("(?m)^\\s*using\\s+namespace\\s+std\\s*;\\s*$", "");
    }

    /** Overloads that render any supported return value in the shared output format. */
    private String serialisers() {
        return """
                static string __ser(const string& v) {
                    string o = "\\"";
                    for (char c : v) {
                        if (c == '"' || c == '\\\\') { o += '\\\\'; o += c; }
                        else if (c == '\\n') o += "\\\\n";
                        else o += c;
                    }
                    return o + "\\"";
                }
                static string __ser(bool v) { return v ? "true" : "false"; }
                static string __ser(int v) { return to_string(v); }
                static string __ser(long long v) { return to_string(v); }
                static string __ser(double v) {
                    ostringstream ss; ss << setprecision(10) << fixed << v; return ss.str();
                }
                template <typename T> static string __ser(const vector<T>& v) {
                    string o = "[";
                    for (size_t i = 0; i < v.size(); i++) {
                        if (i) o += ",";
                        o += __ser(v[i]);
                    }
                    return o + "]";
                }
                static string __ser(const vector<bool>& v) {
                    string o = "[";
                    for (size_t i = 0; i < v.size(); i++) {
                        if (i) o += ",";
                        o += (v[i] ? "true" : "false");
                    }
                    return o + "]";
                }

                """;
    }

    private String literal(SignatureType type, JsonNode value) {
        if (value == null || value.isNull()) {
            return type.isArray() ? "{}" : (type == SignatureType.STRING ? "\"\"" : "0");
        }
        return switch (type) {
            case INT, LONG -> value.asText();
            case DOUBLE -> value.asText();
            case BOOLEAN -> value.asBoolean() ? "true" : "false";
            case STRING -> cppString(value.asText());
            default -> arrayLiteral(type, value);
        };
    }

    private String arrayLiteral(SignatureType type, JsonNode value) {
        SignatureType element = type.elementType();
        StringBuilder sb = new StringBuilder("{");
        for (int i = 0; i < value.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(literal(element, value.get(i)));
        }
        return sb.append("}").toString();
    }

    private String cppString(String raw) {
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
