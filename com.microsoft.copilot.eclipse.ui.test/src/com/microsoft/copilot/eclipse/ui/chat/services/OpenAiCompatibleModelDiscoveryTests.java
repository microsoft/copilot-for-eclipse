// Copyright (c) Microsoft Corporation.
// Licensed under the MIT license.

package com.microsoft.copilot.eclipse.ui.chat.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class OpenAiCompatibleModelDiscoveryTests {

  @ParameterizedTest
  @CsvSource({ "http://localhost:8000/v1, http://localhost:8000/v1",
      "http://localhost:8000/v1/, http://localhost:8000/v1",
      "http://localhost:1234, http://localhost:1234/v1",
      "http://localhost:8000/v1/chat/completions, http://localhost:8000/v1",
      "https://host/openai/v2, https://host/openai/v2" })
  void testToApiBaseUrl(String configured, String expected) {
    assertEquals(expected, OpenAiCompatibleModelDiscovery.toApiBaseUrl(configured));
  }

  @Test
  void testParseModelIds_skipsNonChatModels() {
    String json = """
        {"object":"list","data":[
          {"id":"Qwen4-35B-A3B-4bit","object":"model","model_type":"vlm"},
          {"id":"Chatterbox-TTS","object":"model","model_type":"audio_tts"},
          {"id":"qwen3-4b","object":"model","model_type":"llm"},
          {"id":"nomic-embed","object":"model","type":"embeddings"},
          {"id":"plain-model","object":"model"}
        ]}
        """;

    assertEquals(List.of("Qwen4-35B-A3B-4bit", "qwen3-4b", "plain-model"),
        OpenAiCompatibleModelDiscovery.parseModelIds(json));
  }

  @Test
  void testParseModelIds_rejectsUnexpectedResponse() {
    assertThrows(IllegalStateException.class, () -> OpenAiCompatibleModelDiscovery.parseModelIds("{\"error\":1}"));
  }
}
