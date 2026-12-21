// Copyright (c) Microsoft Corporation.
// Licensed under the MIT license.

package com.microsoft.copilot.eclipse.ui.chat.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;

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
          {"id":"vision-chat","object":"model","type":"image-text-to-text"},
          {"id":"flux","object":"model","type":"image-generation"},
          {"id":"bge-reranker","object":"model","type":"reranker"},
          {"id":"plain-model","object":"model"}
        ]}
        """;

    assertEquals(List.of("Qwen4-35B-A3B-4bit", "qwen3-4b", "vision-chat", "plain-model"),
        OpenAiCompatibleModelDiscovery.parseModelIds(json));
  }

  @Test
  void testParseModelIds_rejectsUnexpectedResponse() {
    assertThrows(IllegalStateException.class, () -> OpenAiCompatibleModelDiscovery.parseModelIds("{\"error\":1}"));
  }

  @ParameterizedTest
  @CsvSource({ "http://localhost:8000/v1, false", "http://127.0.0.1:8000/v1, false",
      "https://models.example.com/v1, false", "http://models.example.com/v1, true" })
  void testSendsKeyInPlainText(String url, boolean expected) {
    assertEquals(expected, OpenAiCompatibleModelDiscovery.sendsKeyInPlainText(URI.create(url)));
  }

  @Test
  void testIsChatModel_keepsMultimodalChatTypes() {
    assertFalse(OpenAiCompatibleModelDiscovery.isChatModel("text-to-speech"));
    assertTrue(OpenAiCompatibleModelDiscovery.isChatModel("audio-text-to-text"));
  }
}
