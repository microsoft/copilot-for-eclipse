// Copyright (c) Microsoft Corporation.
// Licensed under the MIT license.

package com.microsoft.copilot.eclipse.core.lsp.protocol;

import java.io.IOException;

import com.google.gson.TypeAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import com.google.gson.stream.JsonWriter;

/**
 * Reads a JSON Schema type, a string or an array of strings, as its first non-null type. Never fails, because a parse
 * error drops the tool lists of all MCP servers.
 */
public class JsonSchemaTypeAdapter extends TypeAdapter<String> {

  private static final String NULL_TYPE = "null";

  @Override
  public String read(JsonReader in) throws IOException {
    if (in.peek() == JsonToken.BEGIN_ARRAY) {
      return readTypeArray(in);
    }
    return readType(in);
  }

  @Override
  public void write(JsonWriter out, String value) throws IOException {
    out.value(value);
  }

  private String readTypeArray(JsonReader in) throws IOException {
    String result = null;
    in.beginArray();
    while (in.hasNext()) {
      String type = readType(in);
      if (type != null && (result == null || NULL_TYPE.equals(result))) {
        result = type;
      }
    }
    in.endArray();
    return result;
  }

  private String readType(JsonReader in) throws IOException {
    if (in.peek() == JsonToken.STRING) {
      return in.nextString();
    }
    in.skipValue();
    return null;
  }
}
