// Copyright (c) Microsoft Corporation.
// Licensed under the MIT license.

package com.microsoft.copilot.eclipse.core.lsp.protocol.byok;

/**
 * Enum representing BYOK model providers.
 */
public enum ByokModelProvider {
  AZURE("Azure"),
  OPENAI("OpenAI"),
  GEMINI("Gemini"),
  GROQ("Groq"),
  OPENROUTER("OpenRouter"),
  ANTHROPIC("Anthropic"),
  OLLAMA("Ollama");


  private final String displayName;

  ByokModelProvider(String displayName) {
    this.displayName = displayName;
  }

  public String getDisplayName() {
    return displayName;
  }

  /**
   * Utility to check if a provider display name corresponds to AZURE.
   * This avoids scattering direct enum displayName comparisons across UI code.
   *
   * @param providerDisplayName the provider display name to check.
   * @return whether the provider display name corresponds to Azure.
   */
  public static boolean isAzure(String providerDisplayName) {
    return AZURE.getDisplayName().equals(providerDisplayName);
  }

  /**
   * Utility to check if a provider display name corresponds to Ollama.
   *
   * @param providerDisplayName the provider display name to check.
   * @return {@code true} if the provider is Ollama.
   */
  public static boolean isOllama(String providerDisplayName) {
    return OLLAMA.getDisplayName().equals(providerDisplayName);
  }

  /**
   * Returns whether the provider requires a provider-level API key.
   *
   * @param providerDisplayName the provider display name to check.
   * @return {@code true} if the provider requires a provider-level API key.
   */
  public static boolean requiresApiKey(String providerDisplayName) {
    return !isAzure(providerDisplayName) && !isOllama(providerDisplayName);
  }

  @Override
  public String toString() {
    return displayName;
  }
}
