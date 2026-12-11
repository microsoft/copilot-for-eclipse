// Copyright (c) Microsoft Corporation.
// Licensed under the MIT license.

package com.microsoft.copilot.eclipse.ui.chat.services;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.apache.commons.lang3.StringUtils;

/**
 * Lists the chat models an OpenAI-compatible server offers through {@code GET /models}.
 */
public class OpenAiCompatibleModelDiscovery {

  private static final Duration TIMEOUT = Duration.ofSeconds(30);
  private static final Pattern VERSION_SEGMENT = Pattern.compile("/v\\d+$");
  private static final String[] API_SUFFIXES = { "/v1/messages", "/chat/completions", "/responses", "/messages" };
  private static final String[] NON_CHAT_TYPES = { "embed", "tts", "audio", "whisper", "rerank", "image" };

  /**
   * Fetches the ids of the chat models served at the given base URL.
   *
   * @param apiKey bearer token, or {@code null} when the server needs none
   */
  public CompletableFuture<List<String>> listModelIds(String baseUrl, String apiKey) {
    HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(toApiBaseUrl(baseUrl) + "/models"))
        .timeout(TIMEOUT).header("Accept", "application/json").GET();
    if (StringUtils.isNotBlank(apiKey)) {
      request.header("Authorization", "Bearer " + apiKey);
    }
    HttpClient client = HttpClient.newBuilder().connectTimeout(TIMEOUT).build();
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

  // Servers such as oMLX or LM Studio also list embedding and speech models, which cannot chat.
  private static boolean isChatModel(String... types) {
    for (String type : types) {
      if (type == null) {
        continue;
      }
      String lower = type.toLowerCase(Locale.ROOT);
      for (String nonChat : NON_CHAT_TYPES) {
        if (lower.contains(nonChat)) {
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
