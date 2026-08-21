package com.interview.backend.coding;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

@Component
public class JavaScriptAdapter implements LanguageAdapter {

    @Override
    public String id() {
        return "javascript";
    }

    @Override
    public int judge0LanguageId() {
        return 63; // Node.js 12
    }

    @Override
    public String starterCode(FunctionSignature signature) {
        String params = signature.params().stream()
                .map(FunctionSignature.Param::name)
                .collect(Collectors.joining(", "));
        return "/**\n"
                + " * " + describe(signature) + "\n"
                + " */\n"
                + "var " + signature.functionName() + " = function(" + params + ") {\n"
                + "    // Write your solution here\n"
                + "    \n"
                + "};\n";
    }

    private String describe(FunctionSignature signature) {
        String params = signature.params().stream()
                .map(p -> p.name() + ": " + p.type().wireName())
                .collect(Collectors.joining(", "));
        return "@param " + params + " @return " + signature.returnType().wireName();
    }

    @Override
    public String buildProgram(FunctionSignature signature, String userCode, List<JsonNode> testArgs) {
        StringBuilder out = new StringBuilder();
        out.append(userCode).append("\n\n");

        // Accept either a bare function or one hung off a Solution class/object, so a
        // candidate switching languages is not caught out by the wrapper style.
        out.append("const __fn = (typeof ").append(signature.functionName())
                .append(" === 'function') ? ").append(signature.functionName())
                .append(" : (typeof Solution !== 'undefined'\n")
                .append("    ? (Solution.prototype && Solution.prototype.")
                .append(signature.functionName())
                .append(" ? new Solution().").append(signature.functionName())
                .append(".bind(new Solution()) : Solution.").append(signature.functionName())
                .append(")\n    : null);\n");
        out.append("if (typeof __fn !== 'function') {\n")
                .append("    console.error('Function ").append(signature.functionName())
                .append(" is not defined');\n    process.exit(1);\n}\n\n");

        out.append("function __emit(i, value) {\n")
                .append("    process.stdout.write('").append(CASE_PREFIX)
                .append("' + i + '").append(CASE_SEPARATOR)
                .append("' + JSON.stringify(value === undefined ? null : value) + '\\n');\n")
                .append("}\n\n");

        out.append("function __err(i, e) {\n")
                .append("    const __m = (e && e.stack) ? String(e).split('\\n')[0] : String(e);\n")
                .append("    process.stdout.write('").append(CASE_PREFIX)
                .append("' + i + '").append(CASE_SEPARATOR).append("' + '")
                .append(ERROR_MARKER).append("' + __m + '\\n');\n")
                .append("}\n\n");

        // One case per try block: a throw is charged to that case and the rest run.
        for (int i = 0; i < testArgs.size(); i++) {
            out.append("try { __emit(").append(i).append(", __fn(")
                    .append(jsArgs(testArgs.get(i)))
                    .append(")); } catch (__e) { __err(").append(i).append(", __e); }\n");
        }
        return out.toString();
    }

    /** JSON literals are already valid JavaScript. */
    private String jsArgs(JsonNode argsArray) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < argsArray.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(argsArray.get(i).toString());
        }
        return sb.toString();
    }
}
