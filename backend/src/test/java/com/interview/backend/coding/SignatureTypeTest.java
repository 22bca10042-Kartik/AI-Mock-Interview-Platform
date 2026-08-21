package com.interview.backend.coding;

import org.junit.jupiter.api.Test;

import static com.interview.backend.coding.SignatureType.*;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Offline. A generated problem may spell a type in any of these ways. */
class SignatureTypeTest {

    @Test
    void scalarSpellings() {
        assertEquals(INT, from("int"));
        assertEquals(INT, from("Integer"));
        assertEquals(LONG, from("long"));
        assertEquals(DOUBLE, from("float"));
        assertEquals(BOOLEAN, from("bool"));
        assertEquals(STRING, from("string"));
        assertEquals(VOID, from("void"));
    }

    @Test
    void oneDimensionStaysOneDimension() {
        assertEquals(INT_ARRAY, from("int[]"));
        assertEquals(INT_ARRAY, from("List[int]"));
        assertEquals(INT_ARRAY, from("vector<int>"));
        assertEquals(INT_ARRAY, from("Array<Integer>"));
        assertEquals(STRING_ARRAY, from("string[]"));
        assertEquals(DOUBLE_ARRAY, from("double[]"));
        assertEquals(BOOLEAN_ARRAY, from("boolean[]"));
        assertEquals(LONG_ARRAY, from("long[]"));
    }

    @Test
    void twoDimensionsAreDetected() {
        assertEquals(INT_MATRIX, from("int[][]"));
        assertEquals(INT_MATRIX, from("List[List[int]]"));
        assertEquals(INT_MATRIX, from("vector<vector<int>>"));
        assertEquals(STRING_MATRIX, from("string[][]"));
    }

    @Test
    void unknownSpellingsFallBackToText() {
        assertEquals(STRING, from("TreeNode"));
        assertEquals(STRING, from(""));
        assertEquals(STRING, from(null));
    }

    @Test
    void elementTypesUnwrapOneLevel() {
        assertEquals(INT, INT_ARRAY.elementType());
        assertEquals(INT_ARRAY, INT_MATRIX.elementType());
        assertEquals(INT, INT.elementType());
    }
}
