// Copyright (c) Microsoft Corporation.
// Licensed under the MIT license.

package com.microsoft.copilot.eclipse.ui.chat.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.microsoft.copilot.eclipse.core.lsp.CopilotLanguageServerConnection;
import com.microsoft.copilot.eclipse.core.lsp.protocol.byok.ByokApiKey;
import com.microsoft.copilot.eclipse.core.lsp.protocol.byok.ByokCustomProviderConfig;
import com.microsoft.copilot.eclipse.core.lsp.protocol.byok.ByokListApiKeyResponse;
import com.microsoft.copilot.eclipse.core.lsp.protocol.byok.ByokListModelParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.byok.ByokListModelResponse;
import com.microsoft.copilot.eclipse.core.lsp.protocol.byok.ByokListProviderConfigParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.byok.ByokListProviderConfigResponse;
import com.microsoft.copilot.eclipse.core.lsp.protocol.byok.ByokModel;
import com.microsoft.copilot.eclipse.core.lsp.protocol.byok.ByokModelCapabilities;
import com.microsoft.copilot.eclipse.core.lsp.protocol.byok.ByokModelProvider;
import com.microsoft.copilot.eclipse.core.lsp.protocol.byok.ByokProviderConfig;
import com.microsoft.copilot.eclipse.core.lsp.protocol.byok.ByokStatusResponse;
import com.microsoft.copilot.eclipse.ui.preferences.ByokPreferencePage;

@ExtendWith(MockitoExtension.class)
class ByokServiceTests {

  private static final long WAIT_TIMEOUT_MS = 5000;
  private static final String OLLAMA_ENDPOINT = "http://localhost:11434";
  private static final String OLLAMA_PROVIDER = ByokModelProvider.OLLAMA.getDisplayName();
  private static final String OPENAI_COMPATIBLE_URL = "http://localhost:8000/v1";
  private static final String OPENAI_COMPATIBLE_PROVIDER = ByokModelProvider.OPENAI_COMPATIBLE.getDisplayName();

  @Mock
  private CopilotLanguageServerConnection lsConnection;

  @Mock
  private ByokPreferencePage preferencePage;

  private ByokService byokService;

  @BeforeEach
  void setUp() {
    byokService = new ByokService(lsConnection);
    byokService.bindByokPreferencePage(preferencePage);
    clearInvocations(preferencePage);
  }

  @AfterEach
  void tearDown() {
    byokService.ensureRealm(byokService::dispose);
  }

  @Test
  void testConfigureOllama_discoveryFailureKeepsSavedEndpointVisible() {
    when(lsConnection.saveByokProviderConfig(any())).thenReturn(completedStatus());
    when(lsConnection.listByokModels(any()))
        .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("Ollama is unavailable")));

    assertThrows(CompletionException.class, () -> byokService.configureOllama(OLLAMA_ENDPOINT).join());

    verify(preferencePage, timeout(WAIT_TIMEOUT_MS)).updateProviderUrlsDisplay(argThat(
        providerUrls -> OLLAMA_ENDPOINT.equals(providerUrls.get(OLLAMA_PROVIDER))));
  }

  @Test
  void testLoadProviderUrls_ignoresBlankUrlsAndKeepsFirstDuplicate() {
    String duplicateEndpoint = "http://localhost:11435";
    when(lsConnection.listByokProviderConfigs(any(ByokListProviderConfigParams.class)))
        .thenReturn(CompletableFuture.completedFuture(new ByokListProviderConfigResponse(List.of(
            new ByokProviderConfig(OLLAMA_PROVIDER, " "),
            new ByokProviderConfig(OLLAMA_PROVIDER, OLLAMA_ENDPOINT),
            new ByokProviderConfig(OLLAMA_PROVIDER, duplicateEndpoint)))));
    when(lsConnection.listByokModels(any())).thenReturn(modelsResponse(List.of()));

    byokService.loadProviderUrls().join();

    verify(preferencePage, timeout(WAIT_TIMEOUT_MS))
        .updateProviderUrlsDisplay(Map.of(OLLAMA_PROVIDER, OLLAMA_ENDPOINT));
  }

  @Test
  void testConfigureOllama_emptyDiscoveryRefreshesLocalModels() {
    when(lsConnection.saveByokProviderConfig(any())).thenReturn(completedStatus());
    configureRefreshResponses(List.of());

    byokService.configureOllama(OLLAMA_ENDPOINT).join();

    verify(lsConnection).listByokModels(argThat(params -> OLLAMA_PROVIDER.equals(params.getProviderName())
        && Boolean.TRUE.equals(params.getEnableFetchUrl())));
    verify(lsConnection).listByokModels(
        argThat(params -> params.getProviderName() == null && Boolean.FALSE.equals(params.getEnableFetchUrl())));
  }

  @Test
  void testConfigureOllama_discoveredModelsAreRegistered() {
    ByokModel discoveredModel = new ByokModel();
    discoveredModel.setProviderName(OLLAMA_PROVIDER);
    discoveredModel.setModelId("qwen3.5:0.8b");
    discoveredModel.setRegistered(false);
    when(lsConnection.saveByokProviderConfig(any())).thenReturn(completedStatus());
    configureRefreshResponses(List.of(discoveredModel));
    when(lsConnection.saveByokModel(any())).thenReturn(completedStatus());

    byokService.configureOllama(OLLAMA_ENDPOINT).join();

    ArgumentCaptor<ByokModel> modelCaptor = ArgumentCaptor.forClass(ByokModel.class);
    verify(lsConnection).saveByokModel(modelCaptor.capture());
    assertTrue(modelCaptor.getValue().isRegistered());
  }

  @Test
  void testDeleteOllamaConfig_removesEndpointBeforeRefresh() {
    when(lsConnection.deleteByokProviderConfig(any())).thenReturn(completedStatus());
    configureRefreshResponses(List.of());
    byokService.loadProviderUrls().join();
    clearInvocations(preferencePage);

    byokService.deleteOllamaConfig().join();

    verify(preferencePage, timeout(WAIT_TIMEOUT_MS)).updateProviderUrlsDisplay(argThat(Map::isEmpty));
  }

  private void configureRefreshResponses(List<ByokModel> discoveredModels) {
    configureRefreshResponses(discoveredModels, List.of());
  }

  private void configureRefreshResponses(List<ByokModel> models, List<ByokApiKey> apiKeys) {
    when(lsConnection.listByokModels(any())).thenAnswer(invocation -> {
      ByokListModelParams params = invocation.getArgument(0);
      ByokListModelResponse response = new ByokListModelResponse();
      response.setModels(models.stream().filter(
          model -> params.getProviderName() == null || params.getProviderName().equals(model.getProviderName()))
          .toList());
      return CompletableFuture.completedFuture(response);
    });
    when(lsConnection.listByokApiKeys(any(ByokApiKey.class)))
        .thenReturn(CompletableFuture.completedFuture(new ByokListApiKeyResponse(apiKeys)));
    when(lsConnection.listByokProviderConfigs(any(ByokListProviderConfigParams.class)))
        .thenReturn(CompletableFuture.completedFuture(new ByokListProviderConfigResponse(
            List.of(new ByokProviderConfig(OLLAMA_PROVIDER, OLLAMA_ENDPOINT)))));
  }

  private static CompletableFuture<ByokListModelResponse> modelsResponse(List<ByokModel> models) {
    ByokListModelResponse response = new ByokListModelResponse();
    response.setModels(models);
    return CompletableFuture.completedFuture(response);
  }

  private CompletableFuture<ByokStatusResponse> completedStatus() {
    ByokStatusResponse response = new ByokStatusResponse();
    response.setSuccess(true);
    return CompletableFuture.completedFuture(response);
  }

  @Test
  void testConfigureOpenAiCompatible_registersDiscoveredModelsWithBaseUrl() {
    OpenAiCompatibleModelDiscovery discovery = mock(OpenAiCompatibleModelDiscovery.class);
    ByokService service = new ByokService(lsConnection, discovery);
    try {
      when(lsConnection.saveByokCustomProviderConfig(any())).thenReturn(completedStatus());
      when(discovery.listModelIds(OPENAI_COMPATIBLE_URL, null))
          .thenReturn(CompletableFuture.completedFuture(List.of("local-model")));
      when(lsConnection.saveByokModel(any())).thenReturn(completedStatus());
      configureRefreshResponses(List.of());

      service.configureOpenAiCompatible(OPENAI_COMPATIBLE_URL, " ").join();

      verify(lsConnection).saveByokCustomProviderConfig(new ByokCustomProviderConfig(OPENAI_COMPATIBLE_PROVIDER,
          ByokService.NO_API_KEY, OPENAI_COMPATIBLE_PROVIDER, "chatCompletions"));
      verify(lsConnection).saveByokModel(argThat(model -> "local-model".equals(model.getModelId())
          && OPENAI_COMPATIBLE_PROVIDER.equals(model.getProviderName())
          && OPENAI_COMPATIBLE_URL.equals(model.getDeploymentUrl()) && model.isRegistered()
          && !model.isCustomModel() && !model.getModelCapabilities().isToolCalling()));
    } finally {
      service.ensureRealm(service::dispose);
    }
  }

  @Test
  void testConfigureOpenAiCompatible_discoveryFailureKeepsEndpoint() {
    OpenAiCompatibleModelDiscovery discovery = mock(OpenAiCompatibleModelDiscovery.class);
    ByokService service = new ByokService(lsConnection, discovery);
    try {
      when(lsConnection.saveByokCustomProviderConfig(any())).thenReturn(completedStatus());
      when(discovery.listModelIds(OPENAI_COMPATIBLE_URL, "secret"))
          .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("offline")));
      configureRefreshResponses(List.of());

      assertThrows(CompletionException.class,
          () -> service.configureOpenAiCompatible(OPENAI_COMPATIBLE_URL, "secret").join());

      verify(lsConnection).saveByokCustomProviderConfig(any());
      verify(lsConnection, never()).saveByokModel(any());
    } finally {
      service.ensureRealm(service::dispose);
    }
  }

  @Test
  void testConfigureOpenAiCompatible_changedEndpointMovesStoredModelsWithoutDiscovery() {
    String newUrl = "http://localhost:9000/v1";
    ByokModel storedModel = createOpenAiCompatibleModel("local-model", OPENAI_COMPATIBLE_URL);
    OpenAiCompatibleModelDiscovery discovery = mock(OpenAiCompatibleModelDiscovery.class);
    ByokService service = new ByokService(lsConnection, discovery);
    try {
      configureRefreshResponses(List.of(storedModel));
      when(lsConnection.saveByokCustomProviderConfig(any())).thenReturn(completedStatus());
      when(lsConnection.saveByokModel(any())).thenReturn(completedStatus());
      when(discovery.listModelIds(newUrl, null))
          .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("unsupported")));

      assertThrows(CompletionException.class, () -> service.configureOpenAiCompatible(newUrl, "").join());

      verify(lsConnection).saveByokModel(argThat(model -> "local-model".equals(model.getModelId())
          && newUrl.equals(model.getDeploymentUrl()) && "Local Model".equals(model.getModelCapabilities().getName())
          && model.getModelCapabilities().isToolCalling()));
      // The stored instance, which the UI may show, is only replaced once the save succeeded.
      assertEquals(OPENAI_COMPATIBLE_URL, storedModel.getDeploymentUrl());
    } finally {
      service.ensureRealm(service::dispose);
    }
  }

  @Test
  void testConfigureOpenAiCompatible_keepsStoredModelsUnknownToTheUi() {
    ByokModel storedModel = createOpenAiCompatibleModel("local-model", OPENAI_COMPATIBLE_URL);
    OpenAiCompatibleModelDiscovery discovery = mock(OpenAiCompatibleModelDiscovery.class);
    ByokService service = new ByokService(lsConnection, discovery);
    try {
      // The models were never loaded into the service, so only the language server knows them.
      configureRefreshResponses(List.of(storedModel));
      when(lsConnection.saveByokCustomProviderConfig(any())).thenReturn(completedStatus());
      when(discovery.listModelIds(OPENAI_COMPATIBLE_URL, null))
          .thenReturn(CompletableFuture.completedFuture(List.of("local-model")));

      service.configureOpenAiCompatible(OPENAI_COMPATIBLE_URL, "").join();

      verify(lsConnection, never()).saveByokModel(any());
    } finally {
      service.ensureRealm(service::dispose);
    }
  }

  @Test
  void testLoadProviderUrls_derivesOpenAiCompatibleUrlFromStoredModels() {
    when(lsConnection.listByokProviderConfigs(any(ByokListProviderConfigParams.class)))
        .thenReturn(CompletableFuture.completedFuture(new ByokListProviderConfigResponse(List.of())));
    when(lsConnection.listByokModels(any())).thenReturn(
        modelsResponse(List.of(createOpenAiCompatibleModel("local-model", OPENAI_COMPATIBLE_URL))));

    byokService.loadProviderUrls().join();

    assertEquals(OPENAI_COMPATIBLE_URL, byokService.getOpenAiCompatibleUrl());
  }

  @Test
  void testReloadAllProviders_offlineOpenAiCompatibleServerDoesNotStopOtherProviders() {
    String openAiProvider = ByokModelProvider.OPENAI.getDisplayName();
    OpenAiCompatibleModelDiscovery discovery = mock(OpenAiCompatibleModelDiscovery.class);
    ByokService service = new ByokService(lsConnection, discovery);
    try {
      ByokApiKey openAiCompatibleKey = new ByokApiKey(OPENAI_COMPATIBLE_PROVIDER, null);
      openAiCompatibleKey.setApiKey(ByokService.NO_API_KEY);
      ByokApiKey openAiKey = new ByokApiKey(openAiProvider, null);
      openAiKey.setApiKey("secret");
      configureRefreshResponses(List.of(createOpenAiCompatibleModel("local-model", OPENAI_COMPATIBLE_URL)),
          List.of(openAiCompatibleKey, openAiKey));
      when(discovery.listModelIds(OPENAI_COMPATIBLE_URL, null))
          .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("offline")));
      service.refreshData().join();

      service.reloadAllProviders().join();

      verify(lsConnection).listByokModels(argThat(params -> openAiProvider.equals(params.getProviderName())
          && Boolean.TRUE.equals(params.getEnableFetchUrl())));
    } finally {
      service.ensureRealm(service::dispose);
    }
  }

  private static ByokModel createOpenAiCompatibleModel(String modelId, String deploymentUrl) {
    ByokModel model = new ByokModel();
    model.setModelId(modelId);
    model.setProviderName(OPENAI_COMPATIBLE_PROVIDER);
    model.setDeploymentUrl(deploymentUrl);
    model.setRegistered(true);
    ByokModelCapabilities capabilities = new ByokModelCapabilities();
    capabilities.setName("Local Model");
    capabilities.setToolCalling(true);
    model.setModelCapabilities(capabilities);
    return model;
  }
}
