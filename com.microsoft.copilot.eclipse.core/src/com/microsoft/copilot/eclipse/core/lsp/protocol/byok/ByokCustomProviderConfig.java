// Copyright (c) Microsoft Corporation.
// Licensed under the MIT license.

package com.microsoft.copilot.eclipse.core.lsp.protocol.byok;

/**
 * Configuration of a user-named BYOK provider whose models carry their own endpoint URL.
 *
 * @param providerName provider name, must not be one of the built-in providers
 * @param apiKey       API key sent as bearer token
 * @param groupName    name shown for the provider
 * @param apiType      wire format, for example {@code chatCompletions}
 */
public record ByokCustomProviderConfig(String providerName, String apiKey, String groupName, String apiType) {
}
