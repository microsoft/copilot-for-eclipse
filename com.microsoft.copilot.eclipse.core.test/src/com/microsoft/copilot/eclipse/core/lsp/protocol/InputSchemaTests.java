// Copyright (c) Microsoft Corporation.
// Licensed under the MIT license.

package com.microsoft.copilot.eclipse.core.lsp.protocol;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.google.gson.Gson;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.microsoft.copilot.eclipse.core.lsp.mcp.McpServerToolsCollection;

class InputSchemaTests {

  private final Gson gson = new Gson();

  @ParameterizedTest
  @CsvSource(delimiter = '|', value = {
      "\"string\" | string",
      "[\"string\",\"null\"] | string",
      "[\"null\",\"number\"] | number",
      "[\"integer\",\"string\"] | integer",
      "[\"null\"] | null",
      "[\"string\",123] | string" })
  void testFromJson_propertyType_readsFirstNonNullType(String json, String expected) {
    assertEquals(expected, parsePropertyType(json));
  }

  @ParameterizedTest
  @ValueSource(strings = { "null", "true", "123", "{}", "[]" })
  void testFromJson_propertyTypeWithoutTypeName_readsNoType(String json) {
    assertNull(parsePropertyType(json));
  }

  private String parsePropertyType(String type) {
    String json = """
        {"name":"server","tools":[{"name":"tool","inputSchema":{"type":["object","null"],
          "properties":{"arg":{"type":%s,"description":"An argument."}}}}]}
        """.formatted(type);
    InputSchema schema = gson.fromJson(json, McpServerToolsCollection.class).getTools().get(0).getInputSchema();
    assertEquals("object", schema.getType());
    InputSchemaPropertyValue arg = schema.getProperties().get("arg");
    assertEquals("An argument.", arg.getDescription());
    return arg.getType();
  }
}
