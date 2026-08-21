package com.interview.backend.coding;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.stream.Collectors;

@Component
public class PythonAdapter implements LanguageAdapter {

    @Override
    public String id() {
        return "python";
    }

    @Override
    public int judge0LanguageId() {
        return 71; // Python 3.8
    }

    @Override
    public String starterCode(FunctionSignature signature) {
        String params = signature.params().stream()
                .map(FunctionSignature.Param::name)
                .collect(Collectors.joining(", "));
        String separator = params.isEmpty() ? "" : ", ";
        return "class Solution:\n"
                + "    def " + signature.functionName() + "(self" + separator + params + "):\n"
                + "        # Write your solution here\n"
                + "        pass\n";
    }

    @Override
    public String buildProgram(FunctionSignature signature, String userCode, List<JsonNode> testArgs) {
        String fn = signature.functionName();
        StringBuilder out = new StringBuilder();
        out.append("import json, sys\n");
        // Recursive solutions are common and Python's default limit is low enough to
        // turn a correct answer into a RecursionError.
        out.append("sys.setrecursionlimit(20000)\n\n");
        out.append(userCode).append("\n\n");

        // Python's json module already produces the canonical form, so results only
        // need booleans lower-cased, which json.dumps does.
        out.append("def __emit(i, value):\n");
        out.append("    sys.stdout.write('").append(CASE_PREFIX).append("' + str(i) + '")
                .append(CASE_SEPARATOR).append("' + json.dumps(value) + '\\n')\n");
        out.append("    sys.stdout.flush()\n\n");

        out.append("def __err(i, message):\n");
        out.append("    sys.stdout.write('").append(CASE_PREFIX).append("' + str(i) + '")
                .append(CASE_SEPARATOR).append("' + '").append(ERROR_MARKER)
                .append("' + message.replace('\\n', ' ') + '\\n')\n");
        out.append("    sys.stdout.flush()\n\n");

        // Accept either a method on Solution or a bare function, so a candidate who
        // writes the plainer form still gets judged instead of a confusing crash.
        out.append("__target = None\n");
        out.append("if 'Solution' in globals():\n");
        out.append("    __instance = Solution()\n");
        out.append("    __target = getattr(__instance, '").append(fn).append("', None)\n");
        out.append("if __target is None:\n");
        out.append("    __target = globals().get('").append(fn).append("')\n");
        out.append("if not callable(__target):\n");
        out.append("    sys.stderr.write('Function ").append(fn)
                .append(" is not defined\\n')\n");
        out.append("    sys.exit(1)\n\n");

        for (int i = 0; i < testArgs.size(); i++) {
            String args = literalArgs(testArgs.get(i));
            out.append("try:\n");
            out.append("    __emit(").append(i).append(", __target(").append(args).append("))\n");
            out.append("except BaseException as __e:\n");
            out.append("    __err(").append(i)
                    .append(", type(__e).__name__ + ': ' + str(__e))\n");
        }
        return out.toString();
    }

    /** JSON is valid Python for these types apart from the literals below. */
    private String literalArgs(JsonNode argsArray) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < argsArray.size(); i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(toPython(argsArray.get(i)));
        }
        return sb.toString();
    }

    private String toPython(JsonNode node) {
        if (node.isBoolean()) {
            return node.asBoolean() ? "True" : "False";
        }
        if (node.isNull()) {
            return "None";
        }
        if (node.isArray()) {
            StringBuilder sb = new StringBuilder("[");
            for (int i = 0; i < node.size(); i++) {
                if (i > 0) {
                    sb.append(", ");
                }
                sb.append(toPython(node.get(i)));
            }
            return sb.append("]").toString();
        }
        return node.toString();
    }
}
