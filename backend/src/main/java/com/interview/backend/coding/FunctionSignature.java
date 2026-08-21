package com.interview.backend.coding;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;

/**
 * What a problem asks the candidate to implement: one method, its parameters and
 * its return type. Everything else — starter code, the driver that runs hidden
 * tests, how results are compared — is derived from this, so adding a problem
 * never means adding code.
 */
public class FunctionSignature {

    public record Param(String name, SignatureType type) {}

    private final String functionName;
    private final SignatureType returnType;
    private final List<Param> params;

    public FunctionSignature(String functionName, SignatureType returnType, List<Param> params) {
        this.functionName = functionName;
        this.returnType = returnType;
        this.params = List.copyOf(params);
    }

    public String functionName() {
        return functionName;
    }

    public SignatureType returnType() {
        return returnType;
    }

    public List<Param> params() {
        return params;
    }

    /** Reads the signature a generated problem carries, falling back to something usable. */
    public static FunctionSignature from(JsonNode problem) {
        String name = text(problem, "functionName", "solve");
        // A model occasionally emits "int solve(...)" instead of a bare name.
        if (name.contains("(")) {
            name = name.substring(0, name.indexOf('(')).trim();
            if (name.contains(" ")) {
                name = name.substring(name.lastIndexOf(' ') + 1);
            }
        }
        name = name.replaceAll("[^A-Za-z0-9_]", "");
        if (name.isBlank()) {
            name = "solve";
        }

        SignatureType returnType = SignatureType.from(text(problem, "returnType", "int"));

        List<Param> params = new ArrayList<>();
        JsonNode paramsNode = problem.get("params");
        if (paramsNode != null && paramsNode.isArray()) {
            int index = 0;
            for (JsonNode p : paramsNode) {
                String pName = p.has("name") ? p.get("name").asText() : ("arg" + index);
                pName = pName.replaceAll("[^A-Za-z0-9_]", "");
                if (pName.isBlank()) {
                    pName = "arg" + index;
                }
                SignatureType pType = SignatureType.from(
                        p.has("type") ? p.get("type").asText() : "int");
                params.add(new Param(pName, pType));
                index++;
            }
        }
        return new FunctionSignature(name, returnType, params);
    }

    private static String text(JsonNode node, String field, String fallback) {
        JsonNode v = node.get(field);
        return v == null || v.isNull() || v.asText().isBlank() ? fallback : v.asText().trim();
    }
}
