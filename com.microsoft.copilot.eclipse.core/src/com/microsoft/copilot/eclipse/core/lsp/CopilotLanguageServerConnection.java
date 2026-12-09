// Copyright (c) Microsoft Corporation.
// Licensed under the MIT license.

package com.microsoft.copilot.eclipse.core.lsp;

import java.net.URI;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

import org.apache.commons.lang3.StringUtils;
import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IResource;
import org.eclipse.jface.text.IDocument;
import org.eclipse.lsp4e.LanguageServerWrapper;
import org.eclipse.lsp4j.Command;
import org.eclipse.lsp4j.DidChangeConfigurationParams;
import org.eclipse.lsp4j.ExecuteCommandParams;
import org.eclipse.lsp4j.Range;
import org.eclipse.lsp4j.TextDocumentIdentifier;
import org.eclipse.lsp4j.WorkspaceFolder;
import org.eclipse.lsp4j.jsonrpc.messages.Either;
import org.eclipse.lsp4j.services.LanguageServer;

import com.microsoft.copilot.eclipse.core.AuthStatusManager;
import com.microsoft.copilot.eclipse.core.CopilotCore;
import com.microsoft.copilot.eclipse.core.lsp.mcp.McpRegistryAllowList;
import com.microsoft.copilot.eclipse.core.lsp.mcp.McpServerToolsCollection;
import com.microsoft.copilot.eclipse.core.lsp.mcp.registry.GetServerParams;
import com.microsoft.copilot.eclipse.core.lsp.mcp.registry.ListServersParams;
import com.microsoft.copilot.eclipse.core.lsp.mcp.registry.ServerList;
import com.microsoft.copilot.eclipse.core.lsp.mcp.registry.ServerResponse;
import com.microsoft.copilot.eclipse.core.lsp.protocol.ChatCompletionContentPart;
import com.microsoft.copilot.eclipse.core.lsp.protocol.ChatCreateResult;
import com.microsoft.copilot.eclipse.core.lsp.protocol.ChatPersistence;
import com.microsoft.copilot.eclipse.core.lsp.protocol.ChatTurnResult;
import com.microsoft.copilot.eclipse.core.lsp.protocol.CheckStatusParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.CompletionParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.CompletionResult;
import com.microsoft.copilot.eclipse.core.lsp.protocol.ConversationCodeCopyParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.ConversationCreateParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.ConversationDestroyParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.ConversationMode;
import com.microsoft.copilot.eclipse.core.lsp.protocol.ConversationModesParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.ConversationTemplate;
import com.microsoft.copilot.eclipse.core.lsp.protocol.ConversationTurnParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.CopilotModel;
import com.microsoft.copilot.eclipse.core.lsp.protocol.CopilotStatusResult;
import com.microsoft.copilot.eclipse.core.lsp.protocol.CustomizationFileInfo;
import com.microsoft.copilot.eclipse.core.lsp.protocol.DidShowInlineEditParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.GenerateThinkingTitleParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.GenerateThinkingTitleResponse;
import com.microsoft.copilot.eclipse.core.lsp.protocol.GetDefaultFileSafetyRulesResult;
import com.microsoft.copilot.eclipse.core.lsp.protocol.LanguageModelToolInformation;
import com.microsoft.copilot.eclipse.core.lsp.protocol.ModelInfo;
import com.microsoft.copilot.eclipse.core.lsp.protocol.NextEditSuggestionsParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.NextEditSuggestionsResult;
import com.microsoft.copilot.eclipse.core.lsp.protocol.NotifyAcceptedParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.NotifyCodeAcceptanceParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.NotifyRejectedParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.NotifyShownParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.NullParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.RegisterToolsParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.SignInConfirmParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.SignInInitiateResult;
import com.microsoft.copilot.eclipse.core.lsp.protocol.TelemetryExceptionParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.TodoItem;
import com.microsoft.copilot.eclipse.core.lsp.protocol.Turn;
import com.microsoft.copilot.eclipse.core.lsp.protocol.UpdateConversationToolsStatusParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.UpdateMcpToolsStatusParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.WorkspaceFoldersParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.byok.ByokApiKey;
import com.microsoft.copilot.eclipse.core.lsp.protocol.byok.ByokDeleteProviderConfigParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.byok.ByokListApiKeyResponse;
import com.microsoft.copilot.eclipse.core.lsp.protocol.byok.ByokListModelParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.byok.ByokListModelResponse;
import com.microsoft.copilot.eclipse.core.lsp.protocol.byok.ByokListProviderConfigParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.byok.ByokListProviderConfigResponse;
import com.microsoft.copilot.eclipse.core.lsp.protocol.byok.ByokModel;
import com.microsoft.copilot.eclipse.core.lsp.protocol.byok.ByokProviderConfig;
import com.microsoft.copilot.eclipse.core.lsp.protocol.byok.ByokStatusResponse;
import com.microsoft.copilot.eclipse.core.lsp.protocol.git.GenerateCommitMessageParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.git.GenerateCommitMessageResult;
import com.microsoft.copilot.eclipse.core.lsp.protocol.githubapi.SearchPrParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.githubapi.SearchPrResponse;
import com.microsoft.copilot.eclipse.core.lsp.protocol.quota.CheckQuotaResult;
import com.microsoft.copilot.eclipse.core.utils.ChatMessageUtils;
import com.microsoft.copilot.eclipse.core.utils.FileUtils;

/**
 * Language Server for Copilot agent.
 */
@SuppressWarnings({ "restriction" })
public class CopilotLanguageServerConnection {

  public static final String SERVER_ID = "com.microsoft.copilot.eclipse.ls";

  private LanguageServerWrapper languageServerWrapper;

  /**
   * Constructor for the CopilotLanguageServer.
   *
   * @param languageServerWrapper the language server wrapper.
   */
  public CopilotLanguageServerConnection(LanguageServerWrapper languageServerWrapper) {
    this.languageServerWrapper = languageServerWrapper;
  }

  /**
   * Connect the document to the language server. The LSP4E will take care of all the document lifecycle events after
   * that.
   *
   * @param document the document to connect.
   * @param file the workspace file backing the document.
   * @return a future for the connected language server wrapper.
   */
  public CompletableFuture<LanguageServerWrapper> connectDocument(IDocument document, IFile file) {
    try {
      return languageServerWrapper.connect(document, file);
    } catch (Exception e) {
      CopilotCore.LOGGER.error(e);
      return null;
    }
  }

  /**
   * Disconnect the document from the language server.
   *
   * @param uri the URI of the document to disconnect.
   */
  public void disconnectDocument(URI uri) {
    this.languageServerWrapper.disconnect(uri);
  }

  /**
   * Get the document version for the given URI.
   *
   * @param uri the URI of the document.
   * @return the current text document version.
   */
  public int getDocumentVersion(URI uri) {
    return this.languageServerWrapper.getTextDocumentVersion(uri);
  }

  /**
   * Check the login status for current machine.
   *
   * @param localCheckOnly whether to run only local status checks.
   * @return the current Copilot status.
   */
  public CompletableFuture<CopilotStatusResult> checkStatus(Boolean localCheckOnly) {
    Function<LanguageServer, CompletableFuture<CopilotStatusResult>> fn = server -> {
      CheckStatusParams param = new CheckStatusParams();
      param.setLocalChecksOnly(localCheckOnly);
      return ((CopilotLanguageServer) server).checkStatus(param);
    };
    return this.languageServerWrapper.execute(fn);
  }

  /**
   * Check the user's quota status.
   *
   * @return the current quota status.
   */
  public CompletableFuture<CheckQuotaResult> checkQuota() {
    Function<LanguageServer, CompletableFuture<CheckQuotaResult>> fn = server -> ((CopilotLanguageServer) server)
        .checkQuota(new NullParams());
    return this.languageServerWrapper.execute(fn);
  }

  /**
   * Get the default file safety rules from CLS.
   *
   * @return the default file safety rules result.
   */
  public CompletableFuture<GetDefaultFileSafetyRulesResult> getDefaultFileSafetyRules() {
    Function<LanguageServer, CompletableFuture<GetDefaultFileSafetyRulesResult>> fn =
        server -> ((CopilotLanguageServer) server)
            .getDefaultFileSafetyRules(new NullParams());
    return this.languageServerWrapper.execute(fn);
  }

  /**
   * Get single completion for the given parameters.
   *
   * @param params the completion request parameters.
   * @return the completion result.
   */
  public CompletableFuture<CompletionResult> getCompletions(CompletionParams params) {
    Function<LanguageServer, CompletableFuture<CompletionResult>> fn = server -> ((CopilotLanguageServer) server)
        .getCompletions(params);
    return this.languageServerWrapper.execute(fn);
  }

  /**
   * Update the configuration for the language server.
   *
   * @param params the updated configuration parameters.
   */
  public void updateConfig(DidChangeConfigurationParams params) {
    this.languageServerWrapper.sendNotification(server -> server.getWorkspaceService().didChangeConfiguration(params));
  }

  /**
   * Please use the {@link CopilotStatusManager#signInInitiate()} method instead.
   * </p>
   * Initiate the sign in process.
   *
   * @return the sign-in initiation result.
   */
  public CompletableFuture<SignInInitiateResult> signInInitiate() {
    Function<LanguageServer, CompletableFuture<SignInInitiateResult>> fn = (server) -> ((CopilotLanguageServer) server)
        .signInInitiate(new NullParams());
    return this.languageServerWrapper.execute(fn);
  }

  /**
   * Please use the {@link AuthStatusManager#signInConfirm()} method instead.
   * </p>
   * Confirm the sign in process.
   *
   * @param userCode the user code returned by the sign-in flow.
   * @return the updated Copilot status.
   */
  public CompletableFuture<CopilotStatusResult> signInConfirm(String userCode) {
    Function<LanguageServer, CompletableFuture<CopilotStatusResult>> fn = (server) -> {
      SignInConfirmParams param = new SignInConfirmParams(userCode);
      return ((CopilotLanguageServer) server).signInConfirm(param);
    };
    return this.languageServerWrapper.execute(fn);
  }

  /**
   * Please use the {@link AuthStatusManager#signOut()} method instead.
   * </p>
   * Sign out from the GitHub Copilot.
   *
   * @return the updated Copilot status.
   */
  public CompletableFuture<CopilotStatusResult> signOut() {
    Function<LanguageServer, CompletableFuture<CopilotStatusResult>> fn = (server) -> ((CopilotLanguageServer) server)
        .signOut(new NullParams());
    return this.languageServerWrapper.execute(fn);
  }

  /**
   * Notify the language server that the completion was shown.
   *
   * @param params the shown completion notification parameters.
   * @return the notification acknowledgement.
   */
  public CompletableFuture<String> notifyShown(NotifyShownParams params) {
    Function<LanguageServer, CompletableFuture<String>> fn = server -> ((CopilotLanguageServer) server)
        .notifyShown(params);
    return this.languageServerWrapper.execute(fn).exceptionally(ex -> {
      CopilotCore.LOGGER.error(ex);
      return null;
    });
  }

  /**
   * Notify the language server that the completion was accepted.
   *
   * @param params the accepted completion notification parameters.
   * @return the notification acknowledgement.
   */
  public CompletableFuture<String> notifyAccepted(NotifyAcceptedParams params) {
    Function<LanguageServer, CompletableFuture<String>> fn = server -> ((CopilotLanguageServer) server)
        .notifyAccepted(params);
    return this.languageServerWrapper.execute(fn).exceptionally(ex -> {
      CopilotCore.LOGGER.error(ex);
      return null;
    });
  }

  /**
   * Notify the language server that the completion was rejected.
   *
   * @param params the rejected completion notification parameters.
   * @return the notification acknowledgement.
   */
  public CompletableFuture<String> notifyRejected(NotifyRejectedParams params) {
    Function<LanguageServer, CompletableFuture<String>> fn = server -> ((CopilotLanguageServer) server)
        .notifyRejected(params);
    return this.languageServerWrapper.execute(fn).exceptionally(ex -> {
      CopilotCore.LOGGER.error(ex);
      return null;
    });
  }

  /**
   * Send the exception telemetry to the language server.
   *
   * @param ex the exception to report.
   * @return the telemetry request result.
   */
  public CompletableFuture<Object> sendExceptionTelemetry(Throwable ex) {
    TelemetryExceptionParams telemParams = new TelemetryExceptionParams(ex);
    Function<LanguageServer, CompletableFuture<Object>> fn = server -> ((CopilotLanguageServer) server)
        .sendExceptionTelemetry(telemParams);
    return this.languageServerWrapper.execute(fn).exceptionally(exception -> {
      // Ignore exceptions to avoid infinite loop.
      return null;
    });
  }

  /**
   * Create a conversation with the given parameters, including an optional reasoning effort and context-window size to
   * forward to the server via {@code modelInfo}.
   *
   * @param workDoneToken the progress token for the conversation request.
   * @param message the user message that starts the conversation.
   * @param files the files referenced by the message.
   * @param currentFile the current editor file, or {@code null} if none.
   * @param currentSelection the current editor selection, or {@code null} if none.
   * @param turns the previous conversation turns to restore, or {@code null} if none.
   * @param activeModel the selected Copilot model.
   * @param reasoningEffort the requested reasoning effort, or {@code null} if unset.
   * @param contextSize the requested context size, or {@code null} if unset.
   * @param chatModeName the selected chat mode name.
   * @param customChatModeId the selected custom chat mode id, or {@code null} if none.
   * @param todos the todo items to send with the conversation.
   * @param agentSlug the selected agent slug, or blank for normal chat.
   * @param agentJobWorkspaceFolder the workspace folder for an agent job.
   * @param conversationId the conversation id to restore, or {@code null} for a new conversation.
   * @param restoreToTurnId the turn id to restore to, or {@code null} if not restoring.
   * @param workspaceFolders the workspace folders available to the conversation.
   * @return the created conversation result.
   */
  public CompletableFuture<ChatCreateResult> createConversation(String workDoneToken, String message,
      List<IResource> files, IFile currentFile, Range currentSelection, List<Turn> turns, CopilotModel activeModel,
      String reasoningEffort, Integer contextSize, String chatModeName, String customChatModeId, List<TodoItem> todos,
      String agentSlug, String agentJobWorkspaceFolder, String conversationId, String restoreToTurnId,
      List<WorkspaceFolder> workspaceFolders) {
    if (activeModel == null) {
      return noActiveModelFailure();
    }

    boolean supportVision = activeModel.getCapabilities().supports().vision();
    Either<String, List<ChatCompletionContentPart>> messageWithImages = ChatMessageUtils
        .createMessageWithImages(message, FileUtils.filterFilesFrom(files), supportVision);
    Function<LanguageServer, CompletableFuture<ChatCreateResult>> fn = server -> {
      ConversationCreateParams param = new ConversationCreateParams(messageWithImages, workDoneToken);
      param.setReferences(FileUtils.convertToChatReferences(files));
      param.setModel(getModelName(activeModel));
      param.setModelProviderName(activeModel.getProviderName());
      param.setModelInfo(buildModelInfo(activeModel, reasoningEffort, contextSize));
      param.setChatMode(chatModeName);
      param.setCustomChatModeId(customChatModeId);

      // Set historical turns if provided, inserting them before the current user message.
      if (turns != null && turns.size() > 0) {
        param.getTurns().addAll(0, turns);
      }

      if (StringUtils.isBlank(agentSlug)) {
        param.setWorkspaceFolders(workspaceFolders == null ? List.of() : workspaceFolders);
        param.setTodoList(todos);
      } else {
        // Set agentSlug on the last turn (current user message) after history insertion
        if (param.getTurns() != null && !param.getTurns().isEmpty()) {
          param.getTurns().get(param.getTurns().size() - 1).setAgentSlug(agentSlug);
        }
        param.setWorkspaceFolder(agentJobWorkspaceFolder);
      }

      // TODO: remove needToolCallConfirmation when CLS fully supports it across all IDEs.
      param.setNeedToolCallConfirmation(true);

      // Set conversationId and restoreToTurnId for session restoration from history
      if (conversationId != null) {
        param.setConversationId(conversationId);
        param.setRestoreToTurnId(restoreToTurnId);
      }

      if (currentFile != null) {
        param.setTextDocument(new TextDocumentIdentifier(FileUtils.getResourceUri(currentFile)));
        if (currentSelection != null) {
          param.setSelection(currentSelection);
        }
      }
      return ((CopilotLanguageServer) server).create(param);
    };
    return this.languageServerWrapper.execute(fn);
  }

  /**
   * Create a conversation turn with the given parameters, including an optional reasoning effort and context-window
   * size to forward to the server via {@code modelInfo}.
   *
   * @param workDoneToken the progress token for the turn request.
   * @param conversationId the conversation id receiving the turn.
   * @param message the user message for the new turn.
   * @param files the files referenced by the message.
   * @param currentFile the current editor file, or {@code null} if none.
   * @param currentSelection the current editor selection, or {@code null} if none.
   * @param activeModel the selected Copilot model.
   * @param reasoningEffort the requested reasoning effort, or {@code null} if unset.
   * @param contextSize the requested context size, or {@code null} if unset.
   * @param chatModeName the selected chat mode name.
   * @param customChatModeId the selected custom chat mode id, or {@code null} if none.
   * @param todoList the todo items to send with the turn.
   * @param agentSlug the selected agent slug, or blank for normal chat.
   * @param agentJobWorkspaceFolder the workspace folder for an agent job.
   * @param workspaceFolders the workspace folders available to the turn.
   * @return the conversation turn result.
   */
  public CompletableFuture<ChatTurnResult> addConversationTurn(String workDoneToken, String conversationId,
      String message, List<IResource> files, IFile currentFile, Range currentSelection, CopilotModel activeModel,
      String reasoningEffort, Integer contextSize, String chatModeName, String customChatModeId,
      List<TodoItem> todoList, String agentSlug, String agentJobWorkspaceFolder,
      List<WorkspaceFolder> workspaceFolders) {
    if (activeModel == null) {
      return noActiveModelFailure();
    }

    boolean supportVision = activeModel.getCapabilities().supports().vision();
    Either<String, List<ChatCompletionContentPart>> messageWithImages = ChatMessageUtils
        .createMessageWithImages(message, FileUtils.filterFilesFrom(files), supportVision);
    Function<LanguageServer, CompletableFuture<ChatTurnResult>> fn = server -> {
      ConversationTurnParams param = new ConversationTurnParams(workDoneToken, conversationId, messageWithImages);
      param.setReferences(FileUtils.convertToChatReferences(files));
      param.setModel(getModelName(activeModel));
      param.setModelProviderName(activeModel.getProviderName());
      param.setModelInfo(buildModelInfo(activeModel, reasoningEffort, contextSize));
      param.setChatMode(chatModeName);
      param.setCustomChatModeId(customChatModeId);

      if (StringUtils.isBlank(agentSlug)) {
        param.setWorkspaceFolders(workspaceFolders == null ? List.of() : workspaceFolders);
        param.setTodoList(todoList);
      } else {
        param.setAgentSlug(agentSlug);
        param.setWorkspaceFolder(agentJobWorkspaceFolder);
      }

      // TODO: remove needToolCallConfirmation when CLS fully supports it across all IDEs.
      param.setNeedToolCallConfirmation(true);
      if (currentFile != null) {
        param.setTextDocument(new TextDocumentIdentifier(FileUtils.getResourceUri(currentFile)));
        if (currentSelection != null) {
          param.setSelection(currentSelection);
        }
      }

      return ((CopilotLanguageServer) server).addTurn(param);
    };
    return this.languageServerWrapper.execute(fn);
  }

  /**
   * List the conversation templates.
   *
   * @param workspaceFolders workspace folders for discovering workspace-specific prompt files and skills
   *
   * @return the available conversation templates.
   */
  public CompletableFuture<ConversationTemplate[]> listConversationTemplates(List<WorkspaceFolder> workspaceFolders) {
    Function<LanguageServer, CompletableFuture<ConversationTemplate[]>> fn = server -> {
      return ((CopilotLanguageServer) server).listTemplates(new WorkspaceFoldersParams(workspaceFolders));
    };
    return this.languageServerWrapper.execute(fn);
  }

  /**
   * List custom skill files, each carrying its on-disk {@code uri}.
   *
   * @param workspaceFolders the workspace folders to scan
   *
   * @return the available custom skill files.
   */
  public CompletableFuture<CustomizationFileInfo[]> listCustomSkills(List<WorkspaceFolder> workspaceFolders) {
    return this.languageServerWrapper.execute(server ->
        ((CopilotLanguageServer) server).listCustomSkills(new WorkspaceFoldersParams(workspaceFolders)));
  }

  /**
   * List custom prompt files, each carrying its on-disk {@code uri}.
   *
   * @param workspaceFolders the workspace folders to scan
   *
   * @return the available custom prompt files.
   */
  public CompletableFuture<CustomizationFileInfo[]> listCustomPrompts(List<WorkspaceFolder> workspaceFolders) {
    return this.languageServerWrapper.execute(server ->
        ((CopilotLanguageServer) server).listCustomPrompts(new WorkspaceFoldersParams(workspaceFolders)));
  }

  /**
   * List custom instruction files, each carrying its on-disk {@code uri}.
   *
   * @param workspaceFolders the workspace folders to scan
   *
   * @return the available custom instruction files.
   */
  public CompletableFuture<CustomizationFileInfo[]> listCustomInstructions(List<WorkspaceFolder> workspaceFolders) {
    return this.languageServerWrapper.execute(server ->
        ((CopilotLanguageServer) server).listCustomInstructions(new WorkspaceFoldersParams(workspaceFolders)));
  }

  /**
   * List custom agent files, each carrying its on-disk {@code uri}.
   *
   * @param workspaceFolders the workspace folders to scan
   *
   * @return the available custom agent files.
   */
  public CompletableFuture<CustomizationFileInfo[]> listCustomAgents(List<WorkspaceFolder> workspaceFolders) {
    return this.languageServerWrapper.execute(server ->
        ((CopilotLanguageServer) server).listCustomAgents(new WorkspaceFoldersParams(workspaceFolders)));
  }

  /**
   * List the conversation modes.
   *
   * @param params the conversation mode request parameters.
   * @return the available conversation modes.
   */
  public CompletableFuture<ConversationMode[]> listConversationModes(ConversationModesParams params) {
    Function<LanguageServer, CompletableFuture<ConversationMode[]>> fn = server -> {
      return ((CopilotLanguageServer) server).listModes(params);
    };
    return this.languageServerWrapper.execute(fn);
  }

  /**
   * Used to track telemetry from users copying code from chat.
   *
   * @param params the copied code telemetry parameters.
   * @return the telemetry request acknowledgement.
   */
  public CompletableFuture<String> codeCopy(ConversationCodeCopyParams params) {
    Function<LanguageServer, CompletableFuture<String>> fn = server -> ((CopilotLanguageServer) server)
        .copyCode(params);
    return this.languageServerWrapper.execute(fn).exceptionally(ex -> {
      CopilotCore.LOGGER.error(ex);
      return null;
    });
  }

  /**
   * Used to get the persistence token for the current user.
   *
   * @return the chat persistence token information.
   */
  public CompletableFuture<ChatPersistence> persistence() {
    Function<LanguageServer, CompletableFuture<ChatPersistence>> fn = server -> ((CopilotLanguageServer) server)
        .persistence(new NullParams());
    return this.languageServerWrapper.execute(fn).exceptionally(ex -> {
      CopilotCore.LOGGER.error(ex);
      return null;
    });
  }

  /**
   * Destroy a conversation, stopping any in-progress processing on the server.
   *
   * @param conversationId the conversation id to destroy.
   */
  public void destroyConversation(String conversationId) {
    if (StringUtils.isBlank(conversationId)) {
      return;
    }
    Function<LanguageServer, CompletableFuture<String>> fn = server -> ((CopilotLanguageServer) server)
        .destroy(new ConversationDestroyParams(conversationId));
    this.languageServerWrapper.execute(fn).exceptionally(ex -> {
      CopilotCore.LOGGER.error("Failed to destroy conversation: " + conversationId, ex);
      return null;
    });
  }

  /**
   * Used to register the tools for the language server.
   *
   * @param params the tool registration parameters.
   * @return the registered language model tool information.
   */
  public CompletableFuture<List<LanguageModelToolInformation>> registerTools(RegisterToolsParams params) {
    // @formatter:off
    Function<LanguageServer, CompletableFuture<List<LanguageModelToolInformation>>> fn =
        server -> ((CopilotLanguageServer) server).registerTools(params);
    // @formatter:on
    return this.languageServerWrapper.execute(fn).exceptionally(ex -> {
      CopilotCore.LOGGER.error(ex);
      return null;
    });
  }

  /**
   * List the copilot models.
   *
   * @return the available Copilot models.
   */
  public CompletableFuture<CopilotModel[]> listModels() {
    Function<LanguageServer, CompletableFuture<CopilotModel[]>> fn = server -> {
      return ((CopilotLanguageServer) server).listModels(new NullParams());
    };
    return this.languageServerWrapper.execute(fn);
  }

  /**
   * Update the status of the mcp server and tools.
   *
   * @param params the MCP tool status update parameters.
   * @return the updated MCP server tool collections.
   */
  public CompletableFuture<List<McpServerToolsCollection>> updateMcpToolsStatus(UpdateMcpToolsStatusParams params) {
    // @formatter:off
    Function<LanguageServer, CompletableFuture<List<McpServerToolsCollection>>> fn =
        server -> ((CopilotLanguageServer) server).updateMcpToolsStatus(params);
    // @formatter:on
    return this.languageServerWrapper.execute(fn).exceptionally(ex -> {
      CopilotCore.LOGGER.error(ex);
      return null;
    });
  }

  /**
   * Update the status of conversation tools (built-in tools for Agent mode).
   *
   * @param params the conversation tool status parameters.
   * @return the update request result.
   */
  public CompletableFuture<Object> updateConversationToolsStatus(UpdateConversationToolsStatusParams params) {
    Function<LanguageServer, CompletableFuture<Object>> fn = server -> ((CopilotLanguageServer) server)
        .updateConversationToolsStatus(params);
    return this.languageServerWrapper.execute(fn).exceptionally(ex -> {
      CopilotCore.LOGGER.error(ex);
      return null;
    });
  }

  /**
   * Notify the language server about code acceptance.
   *
   * @param params the code acceptance notification parameters.
   * @return the notification acknowledgement.
   */
  public CompletableFuture<String> notifyCodeAcceptance(NotifyCodeAcceptanceParams params) {
    Function<LanguageServer, CompletableFuture<String>> fn = server -> ((CopilotLanguageServer) server)
        .notifyCodeAcceptance(params);
    return this.languageServerWrapper.execute(fn).exceptionally(ex -> {
      CopilotCore.LOGGER.error(ex);
      return null;
    });
  }

  /**
   * Generate a commit message based on the provided parameters.
   *
   * @param params the commit message generation parameters.
   * @return the generated commit message result.
   */
  public CompletableFuture<GenerateCommitMessageResult> generateCommitMessage(GenerateCommitMessageParams params) {
    // @formatter:off
    Function<LanguageServer, CompletableFuture<GenerateCommitMessageResult>> fn =
        server -> ((CopilotLanguageServer) server).generateCommitMessage(params);
    // @formatter:on
    return this.languageServerWrapper.execute(fn).exceptionally(ex -> {
      CopilotCore.LOGGER.error(ex);
      return null;
    });
  }

  /**
   * Generate a short title summarizing a thinking block.
   *
   * @param params the thinking title generation parameters.
   * @return the generated thinking title response.
   */
  public CompletableFuture<GenerateThinkingTitleResponse> generateThinkingTitle(
      GenerateThinkingTitleParams params) {
    Function<LanguageServer, CompletableFuture<GenerateThinkingTitleResponse>> fn =
        server -> ((CopilotLanguageServer) server).generateThinkingTitle(params);
    return this.languageServerWrapper.execute(fn).exceptionally(ex -> {
      CopilotCore.LOGGER.error(ex);
      return null;
    });
  }

  /**
   * List BYOK models.
   *
   * @param params the BYOK model list request parameters.
   * @return the BYOK model list response.
   */
  public CompletableFuture<ByokListModelResponse> listByokModels(ByokListModelParams params) {
    Function<LanguageServer, CompletableFuture<ByokListModelResponse>> fn = server -> {
      return ((CopilotLanguageServer) server).listByokModels(params);
    };
    return this.languageServerWrapper.execute(fn);
  }

  /**
   * Save a BYOK model.
   *
   * @param model the BYOK model to save.
   * @return the BYOK save status response.
   */
  public CompletableFuture<ByokStatusResponse> saveByokModel(ByokModel model) {
    Function<LanguageServer, CompletableFuture<ByokStatusResponse>> fn = server -> {
      return ((CopilotLanguageServer) server).saveByokModel(model);
    };
    return this.languageServerWrapper.execute(fn);
  }

  /**
   * Delete a BYOK model.
   *
   * @param model the BYOK model to delete.
   * @return the BYOK delete status response.
   */
  public CompletableFuture<ByokStatusResponse> deleteByokModel(ByokModel model) {
    Function<LanguageServer, CompletableFuture<ByokStatusResponse>> fn = server -> {
      return ((CopilotLanguageServer) server).deleteByokModel(model);
    };
    return this.languageServerWrapper.execute(fn);
  }

  /**
   * List all BYOK Api keys.
   *
   * @param apiKey the BYOK API key filter parameters.
   * @return the BYOK API key list response.
   */
  public CompletableFuture<ByokListApiKeyResponse> listByokApiKeys(ByokApiKey apiKey) {
    Function<LanguageServer, CompletableFuture<ByokListApiKeyResponse>> fn = server -> {
      return ((CopilotLanguageServer) server).listByokApiKeys(apiKey);
    };
    return this.languageServerWrapper.execute(fn);
  }

  /**
   * Save a built-in BYOK provider configuration.
   *
   * @param providerConfig the provider configuration to save.
   * @return the status of the save operation.
   */
  public CompletableFuture<ByokStatusResponse> saveByokProviderConfig(ByokProviderConfig providerConfig) {
    Function<LanguageServer, CompletableFuture<ByokStatusResponse>> fn = server -> {
      return ((CopilotLanguageServer) server).saveByokProviderConfig(providerConfig);
    };
    return this.languageServerWrapper.execute(fn);
  }

  /**
   * Delete a built-in BYOK provider configuration.
   *
   * @param params the parameters identifying the provider configuration to delete.
   * @return the status of the delete operation.
   */
  public CompletableFuture<ByokStatusResponse> deleteByokProviderConfig(ByokDeleteProviderConfigParams params) {
    Function<LanguageServer, CompletableFuture<ByokStatusResponse>> fn = server -> {
      return ((CopilotLanguageServer) server).deleteByokProviderConfig(params);
    };
    return this.languageServerWrapper.execute(fn);
  }

  /**
   * List built-in BYOK provider configurations.
   *
   * @param params the parameters for listing provider configurations.
   * @return the provider configurations.
   */
  public CompletableFuture<ByokListProviderConfigResponse> listByokProviderConfigs(
      ByokListProviderConfigParams params) {
    Function<LanguageServer, CompletableFuture<ByokListProviderConfigResponse>> fn = server -> {
      return ((CopilotLanguageServer) server).listByokProviderConfigs(params);
    };
    return this.languageServerWrapper.execute(fn);
  }

  /**
   * Save a BYOK API key.
   *
   * @param apiKey the BYOK API key to save.
   * @return the BYOK save status response.
   */
  public CompletableFuture<ByokStatusResponse> saveByokApiKey(ByokApiKey apiKey) {
    Function<LanguageServer, CompletableFuture<ByokStatusResponse>> fn = server -> {
      return ((CopilotLanguageServer) server).saveByokApiKey(apiKey);
    };
    return this.languageServerWrapper.execute(fn);
  }

  /**
   * Delete a BYOK API key.
   *
   * @param apiKey the BYOK API key to delete.
   * @return the BYOK delete status response.
   */
  public CompletableFuture<ByokStatusResponse> deleteByokApiKey(ByokApiKey apiKey) {
    Function<LanguageServer, CompletableFuture<ByokStatusResponse>> fn = server -> {
      return ((CopilotLanguageServer) server).deleteByokApiKey(apiKey);
    };
    return this.languageServerWrapper.execute(fn);
  }

  /**
   * Get the MCP server list.
   *
   * @param params the MCP server list request parameters.
   * @return the MCP server list.
   */
  public CompletableFuture<ServerList> listMcpServers(ListServersParams params) {
    Function<LanguageServer, CompletableFuture<ServerList>> fn = server -> ((CopilotLanguageServer) server)
        .listMcpServers(params);
    return this.languageServerWrapper.execute(fn);
  }

  /**
   * Get the details of a specific MCP server.
   *
   * @param params the MCP server details request parameters.
   * @return the MCP server details response.
   */
  public CompletableFuture<ServerResponse> getMcpServer(GetServerParams params) {
    Function<LanguageServer, CompletableFuture<ServerResponse>> fn = server -> ((CopilotLanguageServer) server)
        .getMcpServer(params);
    return this.languageServerWrapper.execute(fn).exceptionally(ex -> {
      CopilotCore.LOGGER.error(ex);
      return null;
    });
  }

  /**
   * Get the MCP registry allowlist for the current user or organization.
   *
   * @param params the MCP allowlist request parameters.
   * @return the MCP registry allowlist.
   */
  public CompletableFuture<McpRegistryAllowList> getMcpAllowlist(Object params) {
    Function<LanguageServer, CompletableFuture<McpRegistryAllowList>> fn = server -> ((CopilotLanguageServer) server)
        .getMcpAllowlist(params);
    return this.languageServerWrapper.execute(fn).exceptionally(ex -> {
      CopilotCore.LOGGER.error(ex);
      return null;
    });
  }

  /**
   * Get next edit suggestions (inline edit) for a position.
   *
   * @param params the next edit suggestion request parameters.
   * @return the next edit suggestion result.
   */
  public CompletableFuture<NextEditSuggestionsResult> getNextEditSuggestions(NextEditSuggestionsParams params) {
    // @formatter:off
    Function<LanguageServer, CompletableFuture<NextEditSuggestionsResult>> fn =
        server -> ((CopilotLanguageServer) server).getNextEditSuggestions(params);
    // @formatter:on
    return this.languageServerWrapper.execute(fn);
  }

  /**
   * Search GitHub pull requests based on the given parameters.
   *
   * @param params the GitHub pull request search parameters.
   * @return the GitHub pull request search response.
   */
  public CompletableFuture<SearchPrResponse> searchPr(SearchPrParams params) {
    Function<LanguageServer, CompletableFuture<SearchPrResponse>> fn = server -> ((CopilotLanguageServer) server)
        .searchPr(params);
    return this.languageServerWrapper.execute(fn);
  }

  /**
   * Notify that an inline edit was shown.
   *
   * @param params the inline edit shown notification parameters.
   */
  public void didShowInlineEdit(DidShowInlineEditParams params) {
    this.languageServerWrapper.sendNotification(server -> ((CopilotLanguageServer) server).didShowInlineEdit(params));
  }

  /**
   * Accept the next edit suggestion (inline edit).
   *
   * @param command the command associated with the accepted suggestion.
   * @return the command execution result.
   */
  public CompletableFuture<Object> acceptNextEditSuggestion(Command command) {
    if (command == null) {
      return CompletableFuture.completedFuture(null);
    }
    ExecuteCommandParams params = new ExecuteCommandParams();
    params.setCommand("github.copilot.didAcceptNextEditSuggestionItem");
    List<Object> arguments = command.getArguments();
    if (arguments != null) {
      params.setArguments(arguments);
    }
    Function<LanguageServer, CompletableFuture<Object>> fn = server -> server.getWorkspaceService()
        .executeCommand(params);
    return this.languageServerWrapper.execute(fn);
  }

  /**
   * Stop the language server.
   */
  public void stop() {
    this.languageServerWrapper.stop();
  }

  private static <T> CompletableFuture<T> noActiveModelFailure() {
    // The language server rejects chat requests without a model.
    return CompletableFuture.failedFuture(new IllegalStateException("No active chat model available"));
  }

  private String getModelName(CopilotModel activeModel) {
    return activeModel == null ? null
        : activeModel.isChatFallback() ? activeModel.getId() : activeModel.getModelFamily();
  }

  /**
   * Builds the {@link ModelInfo} payload for chat requests. Always sends the concrete model id (which the server
   * prefers over the legacy {@code model} family field), since the family is not unique across models. Returns
   * {@code null} when no model id is available.
   */
  private static ModelInfo buildModelInfo(CopilotModel activeModel, String reasoningEffort, Integer contextSize) {
    if (activeModel == null || StringUtils.isBlank(activeModel.getId())) {
      return null;
    }
    String effort = StringUtils.isBlank(reasoningEffort) ? null : reasoningEffort;
    return new ModelInfo(activeModel.getId(), activeModel.getProviderName(), effort, contextSize);
  }
}
