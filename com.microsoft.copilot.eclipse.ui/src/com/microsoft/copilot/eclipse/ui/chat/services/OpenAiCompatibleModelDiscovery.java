// Copyright (c) Microsoft Corporation.
// Licensed under the MIT license.

package com.microsoft.copilot.eclipse.ui.chat.services;

import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.apache.commons.lang3.StringUtils;

import com.microsoft.copilot.eclipse.core.CopilotCore;

/**
 * Lists the chat models an OpenAI-compatible server offers through {@code GET /models}.
 */
public class OpenAiCompatibleModelDiscovery {

  private static final Duration TIMEOUT = Duration.ofSeconds(30);
  private static final Pattern VERSION_SEGMENT = Pattern.compile("/v\\d+$");
  private static final String[] API_SUFFIXES = { "/v1/messages", "/chat/completions", "/responses", "/messages" };
  private static final Pattern TYPE_SEPARATOR = Pattern.compile("[-_/ ]+");
  /**
   * Words of a model type that mark it as unable to chat, such as {@code embeddings} or {@code audio_tts}. Multimodal
   * chat types such as {@code image-text-to-text} contain none of them.
   */
  private static final Set<String> NON_CHAT_TYPE_WORDS = Set.of("embed", "embedding", "embeddings", "tts", "whisper",
      "asr", "speech", "transcription", "rerank", "reranker", "reranking");
  /**
   * Whole model types that cannot chat.
   */
  private static final Set<String> NON_CHAT_TYPES = Set.of("audio", "image", "image-generation", "image_generation",
      "text-to-image", "diffusion");
  private static final Set<String> LOCAL_HOSTS = Set.of("localhost", "127.0.0.1", "::1", "[::1]");

  // Follows the proxy that Eclipse publishes through the system properties, as the language server does.
  private final HttpClient client = HttpClient.newBuilder().connectTimeout(TIMEOUT)
      .proxy(ProxySelector.getDefault()).followRedirects(HttpClient.Redirect.NORMAL).build();

  /**
   * Fetches the ids of the chat models served at the given base URL.
   *
   * @param apiKey bearer token, or {@code null} when the server needs none
   */
  public CompletableFuture<List<String>> listModelIds(String baseUrl, String apiKey) {
    URI uri = URI.create(toApiBaseUrl(baseUrl) + "/models");
    HttpRequest.Builder request = HttpRequest.newBuilder(uri).timeout(TIMEOUT).header("Accept", "application/json")
        .GET();
    if (StringUtils.isNotBlank(apiKey)) {
      if (sendsKeyInPlainText(uri)) {
        CopilotCore.LOGGER.info("The API key for " + uri.getHost() + " is sent over unencrypted HTTP");
      }
      request.header("Authorization", "Bearer " + apiKey);
    }
    return client.sendAsync(request.build(), HttpResponse.BodyHandlers.ofString()).thenApply(response -> {
      if (response.statusCode() / 100 != 2) {
        throw new IllegalStateException("Listing models failed with HTTP " + response.statusCode());
      }
      return parseModelIds(response.body());
    });
  }

  /**
   * Returns the API base URL the language server derives from a configured URL, such as {@code http://host:8000/v1}.
   */
  static String toApiBaseUrl(String baseUrl) {
    String url = StringUtils.removeEnd(baseUrl.trim(), "/");
    for (String suffix : API_SUFFIXES) {
      if (url.endsWith(suffix)) {
        url = url.substring(0, url.length() - suffix.length());
        break;
      }
    }
    return VERSION_SEGMENT.matcher(url).find() ? url : url + "/v1";
  }

  /**
   * Extracts the chat model ids from an OpenAI {@code /models} response.
   */
  static List<String> parseModelIds(String json) {
    JsonElement root = JsonParser.parseString(json);
    if (!root.isJsonObject() || !root.getAsJsonObject().has("data")) {
      throw new IllegalStateException("Unexpected response from the models endpoint");
    }
    JsonArray data = root.getAsJsonObject().getAsJsonArray("data");
    List<String> ids = new ArrayList<>();
    for (JsonElement element : data) {
      if (!element.isJsonObject()) {
        continue;
      }
      JsonObject model = element.getAsJsonObject();
      String id = getString(model, "id");
      if (StringUtils.isNotBlank(id) && isChatModel(getString(model, "model_type"), getString(model, "type"))) {
        ids.add(id);
      }
    }
    return ids;
  }

  /**
   * Returns whether the API key would travel unencrypted to another machine.
   */
  static boolean sendsKeyInPlainText(URI uri) {
    return "http".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
        && !LOCAL_HOSTS.contains(uri.getHost().toLowerCase(Locale.ROOT));
  }

  // Servers such as oMLX or LM Studio also list embedding and speech models, which cannot chat.
  static boolean isChatModel(String... types) {
    for (String type : types) {
      if (StringUtils.isBlank(type)) {
        continue;
      }
      String lower = type.trim().toLowerCase(Locale.ROOT);
      if (NON_CHAT_TYPES.contains(lower)) {
        return false;
      }
      for (String word : TYPE_SEPARATOR.split(lower)) {
        if (NON_CHAT_TYPE_WORDS.contains(word)) {
          return false;
        }
      }
    }
    return true;
  }

  private static String getString(JsonObject object, String member) {
    JsonElement value = object.get(member);
    return value != null && value.isJsonPrimitive() ? value.getAsString() : null;
  }
}
