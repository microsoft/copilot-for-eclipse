// Copyright (c) Microsoft Corporation.
// Licensed under the MIT license.

package com.microsoft.copilot.eclipse.ui.chat.services;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

import org.apache.commons.lang3.StringUtils;
import org.eclipse.core.databinding.observable.sideeffect.ISideEffect;
import org.eclipse.core.databinding.observable.value.IObservableValue;
import org.eclipse.core.databinding.observable.value.WritableValue;
import org.eclipse.e4.core.services.events.IEventBroker;
import org.eclipse.ui.PlatformUI;
import org.osgi.service.event.EventHandler;

import com.microsoft.copilot.eclipse.core.CopilotCore;
import com.microsoft.copilot.eclipse.core.events.CopilotEventConstants;
import com.microsoft.copilot.eclipse.core.lsp.CopilotLanguageServerConnection;
import com.microsoft.copilot.eclipse.core.lsp.protocol.DidChangeFeatureFlagsParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.byok.ByokApiKey;
import com.microsoft.copilot.eclipse.core.lsp.protocol.byok.ByokCustomProviderConfig;
import com.microsoft.copilot.eclipse.core.lsp.protocol.byok.ByokDeleteProviderConfigParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.byok.ByokListModelParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.byok.ByokListProviderConfigParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.byok.ByokModel;
import com.microsoft.copilot.eclipse.core.lsp.protocol.byok.ByokModelCapabilities;
import com.microsoft.copilot.eclipse.core.lsp.protocol.byok.ByokModelProvider;
import com.microsoft.copilot.eclipse.core.lsp.protocol.byok.ByokProviderConfig;
import com.microsoft.copilot.eclipse.ui.preferences.ByokPreferencePage;

/**
 * Service for managing BYOK (Bring Your Own Key) functionality. Handles API keys, models, and provider-specific
 * operations.
 */
public class ByokService extends ChatBaseService {

  /**
   * Stand-in key for OpenAI-compatible servers that need none; the language server requires a non-empty key.
   */
  public static final String NO_API_KEY = "no-api-key";
  private static final String CHAT_COMPLETIONS_API = "chatCompletions";

  private final OpenAiCompatibleModelDiscovery modelDiscovery;

  // Observable data for UI binding
  private IObservableValue<Map<String, List<ByokModel>>> byokModelsByProviderObservable;
  private IObservableValue<Map<String, String>> apiKeysObservable;
  private IObservableValue<Map<String, String>> providerUrlsObservable;
  // Feature flag observable (byokEnabled)
  private IObservableValue<Boolean> byokEnabledObservable;

  // Event broker for publishing model updates
  private IEventBroker eventBroker;
  private EventHandler featureFlagEventHandler;

  // UI binding
  private ISideEffect modelsSideEffect;
  private ISideEffect apiKeysSideEffect;
  private ISideEffect providerUrlsSideEffect;
  private ISideEffect byokFlagSideEffect;

  /**
   * Constructor.
   */
  public ByokService(CopilotLanguageServerConnection lsConnection) {
    this(lsConnection, new OpenAiCompatibleModelDiscovery());
  }

  ByokService(CopilotLanguageServerConnection lsConnection, OpenAiCompatibleModelDiscovery modelDiscovery) {
    super(lsConnection, null);
    this.modelDiscovery = modelDiscovery;

    this.eventBroker = PlatformUI.getWorkbench().getService(IEventBroker.class);

    ensureRealm(() -> {
      byokModelsByProviderObservable = new WritableValue<>(new HashMap<>(), HashMap.class);
      apiKeysObservable = new WritableValue<>(new HashMap<>(), HashMap.class);
      providerUrlsObservable = new WritableValue<>(new HashMap<>(), HashMap.class);
      byokEnabledObservable = new WritableValue<>(CopilotCore.getPlugin().getFeatureFlags().isByokEnabled(),
          Boolean.class);
    });

    // Subscribe to feature flag changes for BYOK
    if (eventBroker != null) {
      featureFlagEventHandler = event -> {
        Object params = event.getProperty(IEventBroker.DATA);
        if (params instanceof DidChangeFeatureFlagsParams featureFlagsParams) {
          ensureRealm(() -> byokEnabledObservable.setValue(featureFlagsParams.isByokEnabled()));
        }
      };
      eventBroker.subscribe(CopilotEventConstants.TOPIC_CHAT_DID_CHANGE_FEATURE_FLAGS, featureFlagEventHandler);
    }
  }

  /**
   * Bind a ByokPreferencePage to this service for automatic updates.
   */
  public void bindByokPreferencePage(ByokPreferencePage page) {
    ensureRealm(() -> {
      unbindByokPreferencePage();

      // Create side effect for model updates
      modelsSideEffect = ISideEffect.create(() -> {
        return byokModelsByProviderObservable.getValue();
      }, page::updateModelsDisplay);

      // Create side effect for API keys updates
      apiKeysSideEffect = ISideEffect.create(() -> {
        return apiKeysObservable.getValue();
      }, page::updateApiKeysDisplay);

      providerUrlsSideEffect = ISideEffect.create(() -> providerUrlsObservable.getValue(),
          page::updateProviderUrlsDisplay);

      // Create side effect for byok flag updates
      byokFlagSideEffect = ISideEffect.create(() -> byokEnabledObservable.getValue(),
          flagValue -> page.updatePageState());
    });
  }

  /**
   * dispose the binding to ByokPreferencePage.
   */
  public void unbindByokPreferencePage() {
    if (modelsSideEffect != null) {
      modelsSideEffect.dispose();
      modelsSideEffect = null;
    }

    if (apiKeysSideEffect != null) {
      apiKeysSideEffect.dispose();
      apiKeysSideEffect = null;
    }

    if (providerUrlsSideEffect != null) {
      providerUrlsSideEffect.dispose();
      providerUrlsSideEffect = null;
    }

    if (byokFlagSideEffect != null) {
      byokFlagSideEffect.dispose();
      byokFlagSideEffect = null;
    }
  }

  /**
   * Load API keys from persistent storage.
   */
  public CompletableFuture<Void> loadApiKeys() {
    return lsConnection.listByokApiKeys(new ByokApiKey(null, null)).thenAccept(response -> {
      if (response != null && response.getApiKeys() != null) {
        Map<String, String> apiKeysByProvider = response.getApiKeys().stream()
            .collect(Collectors.toMap(ByokApiKey::getProviderName, ByokApiKey::getApiKey, (k1, k2) -> k1));
        ensureRealm(() -> {
          apiKeysObservable.setValue(apiKeysByProvider);
        });
      }
    });
  }

  /**
   * Load provider-level endpoint URLs from persistent storage.
   */
  public CompletableFuture<Void> loadProviderUrls() {
    CompletableFuture<String> openAiCompatibleUrl = loadOpenAiCompatibleUrl();
    return lsConnection.listByokProviderConfigs(new ByokListProviderConfigParams(null))
        .thenCombine(openAiCompatibleUrl, (response, customUrl) -> {
          Map<String, String> providerUrls = response == null || response.providers() == null ? new HashMap<>()
              : response.providers().stream()
                  .filter(config -> config != null && StringUtils.isNotBlank(config.providerName())
                      && StringUtils.isNotBlank(config.url()))
                  .collect(Collectors.toMap(ByokProviderConfig::providerName, ByokProviderConfig::url,
                      (firstUrl, duplicateUrl) -> firstUrl, HashMap::new));
          if (StringUtils.isNotBlank(customUrl)) {
            providerUrls.put(ByokModelProvider.OPENAI_COMPATIBLE.getDisplayName(), customUrl);
          }
          return providerUrls;
        }).thenAccept(providerUrls -> ensureRealm(() -> providerUrlsObservable.setValue(providerUrls)));
  }

  /**
   * Derives the OpenAI-compatible base URL from the deployment URL of its stored models. The language server keeps
   * the URL only per model for user-named providers, so the stored models are the single source of truth.
   */
  private CompletableFuture<String> loadOpenAiCompatibleUrl() {
    return listStoredOpenAiCompatibleModels().thenApply(models -> models.stream().map(ByokModel::getDeploymentUrl)
        .filter(StringUtils::isNotBlank)
        .collect(Collectors.groupingBy(url -> url, LinkedHashMap::new, Collectors.counting())).entrySet().stream()
        .max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null)).exceptionally(ex -> {
          CopilotCore.LOGGER.error("Failed to load OpenAI-compatible models", ex);
          return null;
        });
  }

  private CompletableFuture<List<ByokModel>> listStoredOpenAiCompatibleModels() {
    String providerName = ByokModelProvider.OPENAI_COMPATIBLE.getDisplayName();
    return lsConnection.listByokModels(new ByokListModelParams(providerName, false))
        .thenApply(response -> response == null || response.getModels() == null ? List.<ByokModel>of()
            : response.getModels().stream()
                .filter(model -> model != null && providerName.equals(model.getProviderName())).toList());
  }

  /**
   * Load BYOK models from persistent storage.
   */
  public CompletableFuture<Void> loadLocalModels() {
    return lsConnection.listByokModels(new ByokListModelParams(null, false)).thenAccept(response -> {
      if (response != null && response.getModels() != null) {
        Map<String, List<ByokModel>> modelsByProvider = response.getModels().stream()
            .collect(Collectors.groupingBy(ByokModel::getProviderName));
        ensureRealm(() -> {
          byokModelsByProviderObservable.setValue(modelsByProvider);
          notifyModelUpdate(modelsByProvider);
        });
      }
    });
  }

  /**
   * Refresh BYOK data (including API keys and models).
   */
  public CompletableFuture<Void> refreshData() {
    return loadApiKeys().thenCompose(unused -> loadProviderUrls()).thenCompose(unused -> loadLocalModels());
  }

  /**
   * Save an Ollama endpoint, discover its models, and register them for model selection.
   */
  public CompletableFuture<Void> configureOllama(String endpointUrl) {
    String providerName = ByokModelProvider.OLLAMA.getDisplayName();
    ByokProviderConfig config = new ByokProviderConfig(providerName, endpointUrl);
    return lsConnection.saveByokProviderConfig(config).thenCompose(response -> {
      if (!response.isSuccess()) {
        String message = response.getMessage() != null ? response.getMessage() : "Failed to save Ollama endpoint";
        return CompletableFuture.failedFuture(new IllegalStateException(message));
      }
      updateProviderUrl(providerName, endpointUrl);
      return lsConnection.listByokModels(new ByokListModelParams(providerName, true));
    }).thenCompose(response -> {
      List<ByokModel> models = response.getModels();
      if (models == null || models.isEmpty()) {
        return refreshData();
      }
      models.forEach(model -> model.setRegistered(true));
      return batchSaveByokModels(models).thenCompose(unused -> refreshData());
    });
  }

  /**
   * Delete the Ollama URL configuration and all of its stored models.
   */
  public CompletableFuture<Void> deleteOllamaConfig() {
    String providerName = ByokModelProvider.OLLAMA.getDisplayName();
    return lsConnection.deleteByokProviderConfig(new ByokDeleteProviderConfigParams(providerName))
        .thenCompose(response -> {
          if (!response.isSuccess()) {
            String message = response.getMessage() != null ? response.getMessage() : "Failed to delete Ollama endpoint";
            return CompletableFuture.failedFuture(new IllegalStateException(message));
          }
          updateProviderUrl(providerName, null);
          return refreshData();
        });
  }

  /**
   * Save an OpenAI-compatible endpoint, discover its chat models and register them for model selection. When
   * discovery fails the endpoint stays configured so that models can be added manually.
   *
   * @param apiKey API key, or blank when the server needs none
   */
  public CompletableFuture<Void> configureOpenAiCompatible(String baseUrl, String apiKey) {
    String providerName = ByokModelProvider.OPENAI_COMPATIBLE.getDisplayName();
    String key = StringUtils.isBlank(apiKey) ? NO_API_KEY : apiKey.trim();
    ByokCustomProviderConfig config = new ByokCustomProviderConfig(providerName, key, providerName,
        CHAT_COMPLETIONS_API);
    return lsConnection.saveByokCustomProviderConfig(config).thenCompose(response -> {
      if (!response.isSuccess()) {
        String message = response.getMessage() != null ? response.getMessage()
            : "Failed to save OpenAI-compatible endpoint";
        return CompletableFuture.<Void>failedFuture(new IllegalStateException(message));
      }
      updateProviderUrl(providerName, baseUrl);
      return syncOpenAiCompatibleModels(baseUrl, NO_API_KEY.equals(key) ? null : key).<Void>thenApply(
          changed -> null);
    }).handle((unused, error) -> error).thenCompose(error -> refreshData().thenCompose(unused -> error == null
        ? CompletableFuture.<Void>completedFuture(null) : CompletableFuture.failedFuture(error)));
  }

  /**
   * Delete the OpenAI-compatible endpoint, its API key and all of its stored models.
   */
  public CompletableFuture<Void> deleteOpenAiCompatibleConfig() {
    String providerName = ByokModelProvider.OPENAI_COMPATIBLE.getDisplayName();
    return lsConnection.deleteByokApiKey(new ByokApiKey(providerName, null)).thenCompose(response -> {
      if (!response.isSuccess()) {
        String message = response.getMessage() != null ? response.getMessage()
            : "Failed to delete OpenAI-compatible endpoint";
        return CompletableFuture.failedFuture(new IllegalStateException(message));
      }
      updateProviderUrl(providerName, null);
      return refreshData();
    });
  }

  /**
   * Points the stored models of the provider at the given URL and registers newly discovered models. Returns true if
   * discovered models were added. Stored models are read from the language server, not from the possibly stale
   * observable, so user changes to existing models are never overwritten.
   */
  private CompletableFuture<Boolean> syncOpenAiCompatibleModels(String baseUrl, String apiKey) {
    return listStoredOpenAiCompatibleModels().thenCompose(storedModels -> {
      Set<String> storedIds = new HashSet<>();
      List<ByokModel> moved = new ArrayList<>();
      for (ByokModel storedModel : storedModels) {
        storedIds.add(storedModel.getModelId());
        if (!baseUrl.equals(storedModel.getDeploymentUrl())) {
          ByokModel copy = copyModel(storedModel);
          copy.setDeploymentUrl(baseUrl);
          moved.add(copy);
        }
      }
      // Stored models follow the endpoint even when the server cannot list its models.
      return batchSaveByokModels(moved).thenCompose(unused -> modelDiscovery.listModelIds(baseUrl, apiKey))
          .thenCompose(modelIds -> {
            List<ByokModel> added = modelIds.stream().filter(id -> !storedIds.contains(id)).distinct()
                .map(id -> createOpenAiCompatibleModel(id, baseUrl)).toList();
            return batchSaveByokModels(added).thenApply(unused -> !added.isEmpty());
          });
    });
  }

  /**
   * Creates a discovered model. Like Ollama models it is not a custom model, so it can be disabled but not removed,
   * which would only last until the next discovery. Tool calling is off because many local models do not support
   * it; users enable it per model.
   */
  private static ByokModel createOpenAiCompatibleModel(String modelId, String baseUrl) {
    ByokModel model = new ByokModel();
    model.setModelId(modelId);
    model.setProviderName(ByokModelProvider.OPENAI_COMPATIBLE.getDisplayName());
    model.setDeploymentUrl(baseUrl);
    model.setRegistered(true);
    model.setCustomModel(false);
    ByokModelCapabilities capabilities = new ByokModelCapabilities();
    capabilities.setName(modelId);
    capabilities.setToolCalling(false);
    model.setModelCapabilities(capabilities);
    return model;
  }

  private static ByokModel copyModel(ByokModel model) {
    ByokModel copy = new ByokModel();
    copy.setModelId(model.getModelId());
    copy.setProviderName(model.getProviderName());
    copy.setRegistered(model.isRegistered());
    copy.setCustomModel(model.isCustomModel());
    copy.setDeploymentUrl(model.getDeploymentUrl());
    copy.setApiKey(model.getApiKey());
    ByokModelCapabilities capabilities = model.getModelCapabilities();
    if (capabilities != null) {
      ByokModelCapabilities capabilitiesCopy = new ByokModelCapabilities();
      capabilitiesCopy.setName(capabilities.getName());
      capabilitiesCopy.setMaxInputTokens(capabilities.getMaxInputTokens());
      capabilitiesCopy.setMaxOutputTokens(capabilities.getMaxOutputTokens());
      capabilitiesCopy.setToolCalling(capabilities.isToolCalling());
      capabilitiesCopy.setVision(capabilities.isVision());
      copy.setModelCapabilities(capabilitiesCopy);
    }
    return copy;
  }

  /**
   * Returns the configured OpenAI-compatible base URL, or {@code null}.
   */
  public String getOpenAiCompatibleUrl() {
    AtomicReference<String> urlRef = new AtomicReference<>();
    ensureRealm(() -> urlRef.set(providerUrlsObservable.getValue() == null ? null
        : providerUrlsObservable.getValue().get(ByokModelProvider.OPENAI_COMPATIBLE.getDisplayName())));
    return urlRef.get();
  }

  private void updateProviderUrl(String providerName, String endpointUrl) {
    ensureRealm(() -> {
      Map<String, String> providerUrls = new HashMap<>(providerUrlsObservable.getValue());
      if (endpointUrl == null) {
        providerUrls.remove(providerName);
      } else {
        providerUrls.put(providerName, endpointUrl);
      }
      providerUrlsObservable.setValue(providerUrls);
    });
  }

  /**
   * Save a BYOK model. Sequence: saveModel() -> loadLocalModels(PROVIDER).
   */
  public CompletableFuture<Void> saveModel(ByokModel model) {
    return lsConnection.saveByokModel(model).thenCompose(response -> {
      if (!response.isSuccess()) {
        String errorMessage = response.getMessage() != null ? response.getMessage() : "Failed to save model";
        return CompletableFuture.failedFuture(new IllegalStateException(errorMessage));
      }
      return loadLocalModels();
    });
  }

  /**
   * Delete a BYOK model. Sequence: deleteModel() -> loadLocalModels(PROVIDER).
   */
  public CompletableFuture<Void> deleteModel(ByokModel model) {
    return lsConnection.deleteByokModel(model).thenCompose(response -> {
      if (!response.isSuccess()) {
        String errorMessage = response.getMessage() != null ? response.getMessage() : "Failed to delete model";
        return CompletableFuture.failedFuture(new IllegalStateException(errorMessage));
      }
      return loadLocalModels();
    });
  }

  /**
   * Add API key and register models. Flow: saveApiKey -> listRemoteModels(provider, true) -> batchSave(models
   * registered) -> refreshData(PROVIDER). rollbackOnListFailure=true means if list fails (e.g. invalid key) we delete
   * the just-saved key.
   */
  public CompletableFuture<Void> addApiKey(String providerName, String apiKey) {
    ByokApiKey key = new ByokApiKey(providerName, null);
    key.setApiKey(apiKey);

    return lsConnection.saveByokApiKey(key).thenCompose(saveResp -> {
      if (!saveResp.isSuccess()) {
        String errorMessage = saveResp.getMessage() != null ? saveResp.getMessage() : "Failed to save API key";
        return CompletableFuture.failedFuture(new IllegalStateException(errorMessage));
      }
      return lsConnection.listByokModels(new ByokListModelParams(providerName, true)).exceptionally(ex -> {
        lsConnection.deleteByokApiKey(new ByokApiKey(providerName, null));
        throw new IllegalStateException("Invalid API key", ex);
      }).thenCompose(listResp -> {
        if (listResp == null || listResp.getModels() == null || listResp.getModels().isEmpty()) {
          return refreshData();
        }
        // Special Case: OpenRouter has too many default models(about 180) so skip registration.
        List<ByokModel> fetched = listResp.getModels();
        boolean needRegister = !ByokModelProvider.OPENROUTER.getDisplayName().equals(providerName);
        fetched.forEach(m -> m.setRegistered(needRegister));
        return batchSaveByokModels(fetched).thenCompose(v -> refreshData());
      });
    });
  }

  /**
   * Change an existing API key. Flow: saveApiKey -> listRemoteModels(provider, true) -> mergeRemoteWithLocal()
   * ->refreshData(PROVIDER)
   */
  public CompletableFuture<Void> changeApiKey(String providerName, String newApiKey) {
    ByokApiKey key = new ByokApiKey(providerName, null);
    key.setApiKey(newApiKey);
    return lsConnection.saveByokApiKey(key).thenCompose(saveResp -> {
      if (!saveResp.isSuccess()) {
        String errorMessage = saveResp.getMessage() != null ? saveResp.getMessage() : "Failed to save API key";
        return CompletableFuture.failedFuture(new IllegalStateException(errorMessage));
      }
      return lsConnection.listByokModels(new ByokListModelParams(providerName, true));
    }).thenCompose(listResp -> {
      if (listResp == null || listResp.getModels() == null || listResp.getModels().isEmpty()) {
        return refreshData();
      }
      // Only add newly discovered models (unregistered). Existing model states preserved.
      return mergeRemoteModelsWithLocal(providerName, listResp.getModels()).thenCompose(changed -> refreshData());
    });
  }

  /**
   * Delete API key for a provider. Sequence: deleteApiKey() -> refreshData(PROVIDER)
   */
  public CompletableFuture<Void> deleteApiKey(String providerName) {
    ByokApiKey byokApiKey = new ByokApiKey(providerName, null);

    return lsConnection.deleteByokApiKey(byokApiKey).thenCompose(response -> {
      if (!response.isSuccess()) {
        String errorMessage = response.getMessage() != null ? response.getMessage() : "Failed to delete API key";
        return CompletableFuture.failedFuture(new IllegalStateException(errorMessage));
      }
      return refreshData();
    });
  }

  /**
   * Reload a single provider's complete data (API keys, local models, and remote models if applicable).
   */
  public CompletableFuture<Void> reloadProvider(String providerName) {
    if (ByokModelProvider.isAzure(providerName)) {
      return loadLocalModels();
    }

    if (ByokModelProvider.isOpenAiCompatible(providerName)) {
      String baseUrl = getOpenAiCompatibleUrl();
      if (baseUrl == null) {
        return CompletableFuture.completedFuture(null);
      }
      return syncOpenAiCompatibleModels(baseUrl, getOpenAiCompatibleApiKey())
          .thenCompose(unused -> loadLocalModels());
    }

    if (ByokModelProvider.isOllama(providerName)) {
      AtomicBoolean hasEndpoint = new AtomicBoolean(false);
      ensureRealm(() -> {
        Map<String, String> currentProviderUrls = providerUrlsObservable.getValue();
        hasEndpoint.set(currentProviderUrls != null && currentProviderUrls.containsKey(providerName));
      });
      if (!hasEndpoint.get()) {
        return CompletableFuture.completedFuture(null);
      }
      return fetchProviderModels(providerName).thenCompose(changed -> loadLocalModels());
    }

    final AtomicBoolean hasApiKey = new AtomicBoolean(false);
    ensureRealm(() -> {
      Map<String, String> currentKeys = apiKeysObservable != null ? apiKeysObservable.getValue() : null;
      if (currentKeys != null && currentKeys.containsKey(providerName)) {
        hasApiKey.set(true);
      }
    });
    // if there is no API key for this non-Azure provider, skip remote fetch.
    if (!hasApiKey.get()) {
      return CompletableFuture.completedFuture(null);
    }

    return fetchProviderModels(providerName).thenCompose(changed -> loadLocalModels());
  }

  /**
   * Reload all providers sequentially to avoid file write conflicts. Providers with API keys and Ollama with a
   * configured URL will fetch remote models; Azure only uses its locally stored model configurations.
   */
  public CompletableFuture<Void> reloadAllProviders() {
    return fetchAllProvidersSequentially().thenCompose(unused -> refreshData());
  }

  /**
   * Batch save BYOK models with CompletableFuture. Models are saved sequentially to avoid file write conflicts.
   */
  private CompletableFuture<Void> batchSaveByokModels(List<ByokModel> models) {
    if (models == null || models.isEmpty()) {
      return CompletableFuture.completedFuture(null);
    }

    List<ByokModel> validModels = models.stream().filter(m -> m != null).toList();
    if (validModels.isEmpty()) {
      return CompletableFuture.completedFuture(null);
    }

    CompletableFuture<Void> result = CompletableFuture.completedFuture(null);

    // need to save models sequentially to avoid file write conflicts from cls
    for (ByokModel model : validModels) {
      result = result.thenCompose(unused -> lsConnection.saveByokModel(model).thenAccept(response -> {
        if (!response.isSuccess()) {
          String errorMessage = response.getMessage() != null ? response.getMessage() : "Failed to save BYOK model";
          throw new IllegalStateException(errorMessage);
        }
      }));
    }

    return result;
  }

  /**
   * Merge remote models with local models, adding newly discovered remote models (unregistered) to storage. Returns
   * true if new models were persisted.
   */
  private CompletableFuture<Boolean> mergeRemoteModelsWithLocal(String providerName, List<ByokModel> remoteModels) {
    if (remoteModels == null || remoteModels.isEmpty()) {
      return CompletableFuture.completedFuture(false);
    }
    AtomicReference<Set<String>> localIdsRef = new AtomicReference<>(Collections.emptySet());
    ensureRealm(() -> {
      Map<String, List<ByokModel>> modelsFromAllProviders = byokModelsByProviderObservable.getValue();
      List<ByokModel> localModels = modelsFromAllProviders.getOrDefault(providerName, List.of());
      localIdsRef.set(localModels.stream().map(ByokModel::getModelId).collect(Collectors.toSet()));
    });
    Set<String> localIds = localIdsRef.get();
    List<ByokModel> toAdd = new ArrayList<>();
    for (ByokModel remoteModel : remoteModels) {
      if (!localIds.contains(remoteModel.getModelId())) {
        remoteModel.setRegistered(ByokModelProvider.isOllama(providerName));
        toAdd.add(remoteModel);
      }
    }
    if (toAdd.isEmpty()) {
      return CompletableFuture.completedFuture(false);
    }
    return batchSaveByokModels(toAdd).thenApply(v -> true).exceptionally(ex -> {
      CopilotCore.LOGGER.error("Failed to persist newly fetched remote models for provider: " + providerName, ex);
      return false; // treat as no applied change
    });
  }

  /**
   * Fetch remote models (remote=true) for a specific provider and merge new ones into local storage. Returns true if
   * new models were added (and saved), false otherwise.
   */
  public CompletableFuture<Boolean> fetchProviderModels(String providerName) {
    return lsConnection.listByokModels(new ByokListModelParams(providerName, true)).thenCompose(response -> {
      if (response == null || response.getModels() == null || response.getModels().isEmpty()) {
        return CompletableFuture.completedFuture(false);
      }
      return mergeRemoteModelsWithLocal(providerName, response.getModels());
    });
  }

  /**
   * Fetch remote models for all providers sequentially.
   */
  private CompletableFuture<Boolean> fetchAllProvidersSequentially() {
    AtomicReference<List<String>> providersRef = new AtomicReference<>(List.of());
    ensureRealm(() -> {
      Map<String, String> currentApiKeys = apiKeysObservable.getValue();
      Set<String> providers = currentApiKeys == null ? new HashSet<>() : new HashSet<>(currentApiKeys.keySet());
      Map<String, String> currentProviderUrls = providerUrlsObservable.getValue();
      if (currentProviderUrls != null) {
        providers.addAll(currentProviderUrls.keySet());
      }
      List<String> providersToFetch = providers.stream()
          .filter(providerName -> !ByokModelProvider.isAzure(providerName)).toList();
      providersRef.set(providersToFetch);
    });
    List<String> providersToFetch = providersRef.get();
    if (providersToFetch.isEmpty()) {
      return CompletableFuture.completedFuture(false);
    }
    AtomicBoolean anyChanged = new AtomicBoolean(false);
    CompletableFuture<Void> chain = CompletableFuture.completedFuture(null);
    for (String providerName : providersToFetch) {
      if (ByokModelProvider.isOpenAiCompatible(providerName)) {
        String baseUrl = getOpenAiCompatibleUrl();
        if (baseUrl != null) {
          // An offline local server must not abort the reload of the other providers.
          chain = chain.thenCompose(unused -> syncOpenAiCompatibleModels(baseUrl, getOpenAiCompatibleApiKey())
              .exceptionally(ex -> {
                CopilotCore.LOGGER.error("Failed to sync OpenAI-compatible models", ex);
                return false;
              }).thenAccept(changed -> {
                if (Boolean.TRUE.equals(changed)) {
                  anyChanged.set(true);
                }
              }));
        }
        continue;
      }
      chain = chain.thenCompose(unused -> fetchProviderModels(providerName).thenAccept(changed -> {
        if (Boolean.TRUE.equals(changed)) {
          anyChanged.set(true);
        }
      }));
    }
    return chain.thenApply(unused -> anyChanged.get());
  }

  private String getOpenAiCompatibleApiKey() {
    AtomicReference<String> keyRef = new AtomicReference<>();
    ensureRealm(() -> keyRef
        .set(apiKeysObservable.getValue().get(ByokModelProvider.OPENAI_COMPATIBLE.getDisplayName())));
    String key = keyRef.get();
    return StringUtils.isBlank(key) || NO_API_KEY.equals(key) ? null : key;
  }

  private void notifyModelUpdate(Map<String, List<ByokModel>> models) {
    if (eventBroker != null) {
      eventBroker.post(CopilotEventConstants.TOPIC_CHAT_BYOK_MODELS_UPDATED, models);
    }
  }

  /**
   * Dispose service and clean up resources.
   */
  public void dispose() {
    unbindByokPreferencePage();
    if (eventBroker != null && featureFlagEventHandler != null) {
      eventBroker.unsubscribe(featureFlagEventHandler);
      featureFlagEventHandler = null;
    }
  }
}
