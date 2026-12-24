// Copyright (c) Microsoft Corporation.
// Licensed under the MIT license.

package com.microsoft.copilot.eclipse.core.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Supplier;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.runtime.IPath;
import org.eclipse.core.runtime.Path;
import org.eclipse.lsp4j.WorkDoneProgressKind;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.microsoft.copilot.eclipse.core.AuthStatusManager;
import com.microsoft.copilot.eclipse.core.logger.CopilotForEclipseLogger;
import com.microsoft.copilot.eclipse.core.lsp.protocol.AgentRound;
import com.microsoft.copilot.eclipse.core.lsp.protocol.AgentToolCall;
import com.microsoft.copilot.eclipse.core.lsp.protocol.ChatProgressValue;
import com.microsoft.copilot.eclipse.core.lsp.protocol.ChatStepStatus;
import com.microsoft.copilot.eclipse.core.lsp.protocol.CopilotModel;
import com.microsoft.copilot.eclipse.core.lsp.protocol.Thinking;
import com.microsoft.copilot.eclipse.core.lsp.protocol.Turn;
import com.microsoft.copilot.eclipse.core.persistence.CopilotTurnData.EditAgentRoundData;
import com.microsoft.copilot.eclipse.core.persistence.CopilotTurnData.ReplyData;
import com.microsoft.copilot.eclipse.core.persistence.CopilotTurnData.ToolCallData;
import com.microsoft.copilot.eclipse.core.persistence.CopilotTurnData.ThinkingBlockData;
import com.microsoft.copilot.eclipse.core.persistence.CopilotTurnData.ThinkingBlockState;
import com.microsoft.copilot.eclipse.core.persistence.UserTurnData.MessageData;

@ExtendWith(MockitoExtension.class)
class ConversationPersistenceManagerTests {

  @Mock
  private AuthStatusManager mockAuthStatusManager;

  @Mock
  private ConversationPersistenceService mockPersistenceService;

  @Mock
  private ConversationDataFactory mockDataFactory;

  @Mock
  private CopilotForEclipseLogger mockLogger;

  private ConversationPersistenceManager persistenceManager;

  @BeforeEach
  void setUp() {
    persistenceManager = new ConversationPersistenceManager(mockAuthStatusManager);

    // Use reflection to inject mocks for testing
    try {
      var persistenceServiceField = ConversationPersistenceManager.class.getDeclaredField("persistenceService");
      persistenceServiceField.setAccessible(true);
      persistenceServiceField.set(persistenceManager, mockPersistenceService);

      var dataFactoryField = ConversationPersistenceManager.class.getDeclaredField("dataFactory");
      dataFactoryField.setAccessible(true);
      dataFactoryField.set(persistenceManager, mockDataFactory);
    } catch (Exception e) {
      throw new RuntimeException("Failed to inject mocks", e);
    }
  }

  @Test
  void testLoadConversation_Success() throws Exception {
    String conversationId = "00000000-0000-0000-0000-000000000000";
    ConversationData expectedData = createTestConversationData(conversationId);

    when(mockPersistenceService.loadConversationFromPersistedJsonFile(conversationId)).thenReturn(expectedData);

    CompletableFuture<ConversationData> result = persistenceManager.loadConversation(conversationId);
    ConversationData actualData = result.get();

    assertNotNull(actualData);
    assertEquals(conversationId, actualData.getConversationId());
    verify(mockPersistenceService).loadConversationFromPersistedJsonFile(conversationId);
  }

  @Test
  void testLoadConversationTurns_Success() throws Exception {
    String conversationId = "00000000-0000-0000-0000-000000000000";
    ConversationData conversationData = createTestConversationData(conversationId);
    List<AbstractTurnData> turnDataList = createTestTurnDataList();
    conversationData.setTurns(turnDataList);
    List<Turn> expectedTurns = new ArrayList<>();

    when(mockPersistenceService.loadConversationFromPersistedJsonFile(conversationId)).thenReturn(conversationData);
    when(mockDataFactory.convertToTurns(turnDataList)).thenReturn(expectedTurns);

    List<Turn> actualTurns = persistenceManager.loadConversationTurns(conversationId);

    assertEquals(expectedTurns.size(), actualTurns.size());
    verify(mockDataFactory).convertToTurns(turnDataList);
  }

  @Test
  void testUpdateConversationIdToHistoryRecord_Success() throws Exception {
    String newConversationId = "00000000-0000-0000-0000-000000000001";
    String historyConversationId = "00000000-0000-0000-0000-000000000002";
    ConversationData conversationData = createTestConversationData(historyConversationId);

    // Add conversation to cache manually
    var cacheField = ConversationPersistenceManager.class.getDeclaredField("conversationCache");
    cacheField.setAccessible(true);
    var cache = (Map<String, ConversationData>) cacheField.get(persistenceManager);
    cache.put(historyConversationId, conversationData);

    persistenceManager.updateConversationIdToHistoryRecord(newConversationId, historyConversationId).get();

    assertNull(cache.get(historyConversationId));
    assertNotNull(cache.get(newConversationId));
    assertEquals(newConversationId, cache.get(newConversationId).getConversationId());
    verify(mockPersistenceService).updatePersistedConversationId(historyConversationId, newConversationId);
  }

  @Test
  void testUpdateConversationIdToHistoryRecord_ConversationNotInCache() throws Exception {
    String newConversationId = "00000000-0000-0000-0000-000000000001";
    String historyConversationId = "00000000-0000-0000-0000-000000000002";

    persistenceManager.updateConversationIdToHistoryRecord(newConversationId, historyConversationId);

    verify(mockPersistenceService, never()).updatePersistedConversationId(anyString(), anyString());
  }

  @Test
  void testListConversations() {
    List<ConversationXmlData> expectedConversations = createTestConversationXmlDataList();
    when(mockPersistenceService.listConversations()).thenReturn(expectedConversations);

    List<ConversationXmlData> actualConversations = persistenceManager.listConversations();

    assertEquals(expectedConversations, actualConversations);
    verify(mockPersistenceService).listConversations();
  }

  @Test
  void testPersistUserTurnInfo_Success() throws Exception {
    String conversationId = "00000000-0000-0000-0000-000000000000";
    String turnId = "00000000-0000-0000-0000-000000000001";
    String message = "Test user message";
    CopilotModel model = new CopilotModel();
    model.setModelName("gpt-4");
    String chatMode = "chat";
    IFile mockFile = mock(IFile.class);
    IPath mockPath = new Path("/workspace/test/TestFile.java");
    when(mockFile.getFullPath()).thenReturn(mockPath);
    List<IResource> references = new ArrayList<>();

    ConversationData conversationData = createTestConversationData(conversationId);
    UserTurnData userTurnData = createTestUserTurnData(turnId);

    when(mockPersistenceService.loadConversationFromPersistedJsonFile(conversationId)).thenReturn(conversationData);

    CompletableFuture<ConversationData> result = persistenceManager.persistUserTurnInfo(conversationId, turnId, message,
        model, chatMode, null, mockFile, references);

    ConversationData actualData = result.get();

    assertNotNull(actualData);
    assertEquals(message, userTurnData.getMessage().getText());
    assertEquals("gpt-4", userTurnData.getModel());
    assertEquals(chatMode, userTurnData.getChatMode());
    verify(mockPersistenceService).saveConversation(any(ConversationData.class));
  }

  @Test
  void testCacheConversationProgress_Success() throws Exception {
    String conversationId = "00000000-0000-0000-0000-000000000000";
    ChatProgressValue progress = createTestChatProgressValue();
    ConversationData conversationData = createTestConversationData(conversationId);

    when(mockPersistenceService.loadConversationFromPersistedJsonFile(conversationId)).thenReturn(conversationData);

    CompletableFuture<Void> result = persistenceManager.cacheConversationProgress(conversationId, progress, null);

    result.get(); // Wait for completion

    // Verify the conversation is in cache
    var cacheField = ConversationPersistenceManager.class.getDeclaredField("conversationCache");
    cacheField.setAccessible(true);
    var cache = (Map<String, ConversationData>) cacheField.get(persistenceManager);
    assertTrue(cache.containsKey(conversationId));
  }

  @Test
  void testUpdateThinkingBlockTitle_updatesCachedThinkingBlockById() throws Exception {
    ConversationPersistenceManager manager = createManagerWithRealDataFactory();
    String conversationId = "00000000-0000-0000-0000-000000000000";
    String turnId = "00000000-0000-0000-0000-000000000002";
    String thinkingBlockId = "thinking-block-1";
    ConversationData conversationData = createTestConversationData(conversationId);
    when(mockPersistenceService.loadConversationFromPersistedJsonFile(conversationId)).thenReturn(conversationData);

    manager.cacheConversationProgress(conversationId,
        createThinkingProgressValue(conversationId, turnId, "thinking content"), thinkingBlockId).get();
    manager.updateThinkingBlockTitle(conversationId, turnId, thinkingBlockId, "Generated title").get();

    ThinkingBlockData block = getCachedCopilotTurn(manager, conversationId, turnId).getReply()
      .getEditAgentRounds().get(0).getThinkingBlock();
    assertNotNull(block);
    assertEquals(thinkingBlockId, block.getId());
    assertEquals("Generated title", block.getTitle());
  }

  @Test
  void testCancelThinkingBlock_updatesCachedThinkingBlockById() throws Exception {
    ConversationPersistenceManager manager = createManagerWithRealDataFactory();
    String conversationId = "00000000-0000-0000-0000-000000000000";
    String turnId = "00000000-0000-0000-0000-000000000002";
    String thinkingBlockId = "thinking-block-1";
    ConversationData conversationData = createTestConversationData(conversationId);
    when(mockPersistenceService.loadConversationFromPersistedJsonFile(conversationId)).thenReturn(conversationData);

    manager.cacheConversationProgress(conversationId,
        createThinkingProgressValue(conversationId, turnId, "thinking content"), thinkingBlockId).get();
    manager.cancelThinkingBlock(conversationId, turnId, thinkingBlockId).get();

    ThinkingBlockData block = getCachedCopilotTurn(manager, conversationId, turnId).getReply()
      .getEditAgentRounds().get(0).getThinkingBlock();
    assertNotNull(block);
    assertEquals(thinkingBlockId, block.getId());
    assertEquals(ThinkingBlockState.CANCELLED, block.getState());
  }

  @Test
  void testCacheConversationProgress_withThinkingBlockId_updatesMatchingPlaceholderRound() throws Exception {
    ConversationPersistenceManager manager = createManagerWithRealDataFactory();
    String conversationId = "00000000-0000-0000-0000-000000000000";
    String turnId = "00000000-0000-0000-0000-000000000002";
    String firstThinkingBlockId = "thinking-block-1";
    String secondThinkingBlockId = "thinking-block-2";
    ConversationData conversationData = createTestConversationData(conversationId);
    when(mockPersistenceService.loadConversationFromPersistedJsonFile(conversationId)).thenReturn(conversationData);

    manager.cacheConversationProgress(conversationId,
        createThinkingProgressValue(conversationId, turnId, "first"), firstThinkingBlockId).get();
    manager.cacheConversationProgress(conversationId,
        createThinkingProgressValue(conversationId, turnId, "second"), secondThinkingBlockId).get();
    manager.cacheConversationProgress(conversationId,
        createAgentRoundProgressValue(conversationId, turnId, 1, "round reply"), secondThinkingBlockId).get();

    ReplyData reply = getCachedCopilotTurn(manager, conversationId, turnId).getReply();
    List<EditAgentRoundData> rounds = reply.getEditAgentRounds();
    assertEquals(2, rounds.size());
    EditAgentRoundData updatedRound = rounds.stream()
        .filter(round -> round.getRoundId() == 1)
        .findFirst()
        .orElseThrow();
    assertEquals(secondThinkingBlockId, updatedRound.getThinkingBlock().getId());
    assertEquals("round reply", updatedRound.getReply());
    assertTrue(rounds.stream()
        .anyMatch(round -> firstThinkingBlockId.equals(round.getThinkingBlock().getId())));
  }

  @Test
  void testCacheConversationProgress_preservesWhitespaceOnlyThinkingFragments() throws Exception {
    ConversationPersistenceManager manager = createManagerWithRealDataFactory();
    String conversationId = "00000000-0000-0000-0000-000000000000";
    String turnId = "00000000-0000-0000-0000-000000000002";
    String thinkingBlockId = "thinking-block-1";
    ConversationData conversationData = createTestConversationData(conversationId);
    when(mockPersistenceService.loadConversationFromPersistedJsonFile(conversationId)).thenReturn(conversationData);

    manager.cacheConversationProgress(conversationId,
        createThinkingProgressValue(conversationId, turnId, "before title."), thinkingBlockId).get();
    manager.cacheConversationProgress(conversationId,
        createThinkingProgressValue(conversationId, turnId, "\n"), thinkingBlockId).get();
    manager.cacheConversationProgress(conversationId,
        createThinkingProgressValue(conversationId, turnId, "**Next title**\n\nbody"), thinkingBlockId).get();

    ThinkingBlockData block = getCachedCopilotTurn(manager, conversationId, turnId).getReply()
        .getEditAgentRounds().get(0).getThinkingBlock();
    assertNotNull(block);
    assertEquals("before title.\n**Next title**\n\nbody", block.getContent());
  }

  @Test
  void testPersistConversationProgress_Success() throws Exception {
    String conversationId = "00000000-0000-0000-0000-000000000000";
    ChatProgressValue progress = createTestChatProgressValue();
    ConversationData conversationData = createTestConversationData(conversationId);

    when(mockPersistenceService.loadConversationFromPersistedJsonFile(conversationId)).thenReturn(conversationData);

    CompletableFuture<Void> result = persistenceManager.persistConversationProgress(conversationId, progress, null);

    result.get(); // Wait for completion

    verify(mockPersistenceService).saveConversation(any(ConversationData.class));
  }

  @Test
  void testPersistConversationProgress_firstChunkStalled_savesReplyInSubmissionOrder() throws Exception {
    ConversationPersistenceManager manager = createManagerWithRealDataFactory();
    String conversationId = "00000000-0000-0000-0000-000000000000";
    String turnId = "00000000-0000-0000-0000-000000000003";
    when(mockPersistenceService.loadConversationFromPersistedJsonFile(conversationId))
        .thenReturn(createTestConversationData(conversationId));
    AtomicReference<String> savedReply = new AtomicReference<>();
    doAnswer(invocation -> {
      ConversationData saved = invocation.getArgument(0);
      savedReply.set(((CopilotTurnData) saved.getTurns().getLast()).getReply().getText());
      return null;
    }).when(mockPersistenceService).saveConversation(any());

    runWhileFirstWriteIsStalled(manager,
        () -> manager.cacheConversationProgress(conversationId, createReplyProgressValue(turnId, "one "), null),
        () -> {
          manager.cacheConversationProgress(conversationId, createReplyProgressValue(turnId, "two "), null);
          return manager.persistConversationProgress(conversationId, createReplyProgressValue(turnId, "three"), null);
        }).get();

    assertEquals("one two three", savedReply.get());
  }

  @Test
  void testMarkRunningToolCallsCancelledAndPersist_toolCallStillQueued_isLoadedAsCancelled() throws Exception {
    ConversationPersistenceManager manager = createManagerWithRealDataFactory();
    String conversationId = "00000000-0000-0000-0000-000000000000";
    String turnId = "00000000-0000-0000-0000-000000000002";
    when(mockPersistenceService.loadConversationFromPersistedJsonFile(conversationId))
        .thenReturn(createTestConversationData(conversationId));
    manager.loadConversation(conversationId).get();
    ChatProgressValue runningToolCall = createToolCallProgressValue(conversationId, turnId, ChatStepStatus.RUNNING);

    List<String> loadedStatuses = runWhileFirstWriteIsStalled(manager,
        () -> manager.cacheConversationProgress(conversationId, runningToolCall, null),
        () -> {
          manager.markRunningToolCallsCancelledAndPersist(conversationId);
          return manager.loadConversation(conversationId).thenApply(this::getToolCallStatuses);
        }).get();

    assertEquals(List.of(ChatStepStatus.CANCELLED), loadedStatuses);
  }

  @Test
  void testMarkRunningToolCallsCancelledAndPersist_UpdatesOnlyRunningToolCalls() throws Exception {
    String conversationId = "00000000-0000-0000-0000-000000000000";
    ConversationData conversationData = createTestConversationData(conversationId);
    CopilotTurnData copilotTurnData = (CopilotTurnData) conversationData.getTurns().get(1);
    ToolCallData runningToolCall = createTestToolCallData("tool-1", ChatStepStatus.RUNNING);
    ToolCallData completedToolCall = createTestToolCallData("tool-2", ChatStepStatus.COMPLETED);
    EditAgentRoundData roundData = new EditAgentRoundData();
    roundData.setRoundId(1);
    roundData.setToolCalls(List.of(runningToolCall, completedToolCall));
    copilotTurnData.getReply().setEditAgentRounds(List.of(roundData));

    Map<String, ConversationData> cache = getConversationCache();
    cache.put(conversationId, conversationData);

    persistenceManager.markRunningToolCallsCancelledAndPersist(conversationId).get();

    assertEquals(ChatStepStatus.CANCELLED, runningToolCall.getStatus());
    assertEquals(ChatStepStatus.COMPLETED, completedToolCall.getStatus());
    verify(mockPersistenceService).saveConversation(conversationData);
  }

  @Test
  void testMarkRunningToolCallsCancelledAndPersist_PersistsWhenNoRunningToolCalls() throws Exception {
    String conversationId = "00000000-0000-0000-0000-000000000000";
    ConversationData conversationData = createTestConversationData(conversationId);
    CopilotTurnData copilotTurnData = (CopilotTurnData) conversationData.getTurns().get(1);
    ToolCallData completedToolCall = createTestToolCallData("tool-1", ChatStepStatus.COMPLETED);
    EditAgentRoundData roundData = new EditAgentRoundData();
    roundData.setRoundId(1);
    roundData.setToolCalls(List.of(completedToolCall));
    copilotTurnData.getReply().setEditAgentRounds(List.of(roundData));

    Map<String, ConversationData> cache = getConversationCache();
    cache.put(conversationId, conversationData);

    persistenceManager.markRunningToolCallsCancelledAndPersist(conversationId).get();

    assertEquals(ChatStepStatus.COMPLETED, completedToolCall.getStatus());
    verify(mockPersistenceService).saveConversation(conversationData);
  }

  @Test
  void testUpdateConversationProgress_NewConversation() throws Exception {
    String conversationId = "00000000-0000-0000-0000-000000000001";
    ChatProgressValue progress = createTestChatProgressValue();
    ConversationData newConversationData = createTestConversationData(conversationId);
    createTestCopilotTurnData(progress.getTurnId());

    when(mockPersistenceService.loadConversationFromPersistedJsonFile(conversationId))
        .thenThrow(new IOException("File not found"));
    when(mockDataFactory.createConversationData(conversationId)).thenReturn(newConversationData);

    ConversationData result = persistenceManager.updateConversationProgress(conversationId, progress).get();

    assertNotNull(result);
    assertEquals(conversationId, result.getConversationId());
    verify(mockDataFactory).updateConversationMetadata(newConversationData, progress);
    verify(mockDataFactory).updateReplyFromProgress(any(), eq(progress), isNull());
  }

  @Test
  void testSetSubagentToolCallId_afterFinalSave_isSaved() throws Exception {
    ConversationPersistenceManager manager = createManagerWithRealDataFactory();
    String conversationId = "00000000-0000-0000-0000-000000000000";
    String turnId = "00000000-0000-0000-0000-000000000002";
    String subagentTurnId = "00000000-0000-0000-0000-000000000003";
    when(mockPersistenceService.loadConversationFromPersistedJsonFile(conversationId))
        .thenReturn(createTestConversationData(conversationId));
    AtomicReference<String> savedToolCallId = new AtomicReference<>();
    doAnswer(invocation -> {
      ConversationData saved = invocation.getArgument(0);
      savedToolCallId.set(((CopilotTurnData) saved.getTurns().getLast()).getSubagentToolCallId());
      return null;
    }).when(mockPersistenceService).saveConversation(any());

    manager.cacheConversationProgress(conversationId, createReplyProgressValue(subagentTurnId, "subagent"), null);
    manager.persistConversationProgress(conversationId, createReplyProgressValue(turnId, "done"), null);
    manager.setSubagentToolCallId(conversationId, subagentTurnId, "tool-1").get();

    assertEquals("tool-1", savedToolCallId.get());
  }

  // Helper methods to create test data
  private ConversationData createTestConversationData(String conversationId) {
    ConversationData data = new ConversationData();
    data.setConversationId(conversationId);
    data.setTitle("Test Conversation");
    data.setRequesterUsername("testuser");
    data.setCreationDate(Instant.now());
    data.setLastMessageDate(Instant.now());
    data.setTurns(createTestTurnDataList());
    return data;
  }

  private List<AbstractTurnData> createTestTurnDataList() {
    List<AbstractTurnData> turns = new ArrayList<>();
    UserTurnData userTurn = createTestUserTurnData("00000000-0000-0000-0000-000000000001");
    CopilotTurnData copilotTurn = createTestCopilotTurnData("00000000-0000-0000-0000-000000000002");
    turns.add(userTurn);
    turns.add(copilotTurn);
    return turns;
  }

  private UserTurnData createTestUserTurnData(String turnId) {
    UserTurnData userData = new UserTurnData();
    userData.setTurnId(turnId);
    userData.setRole("user");
    userData.setModel("gpt-4");
    userData.setChatMode("chat");
    userData.setMessage(new MessageData("Test user message"));
    userData.setTimestamp(Instant.now());
    return userData;
  }

  private CopilotTurnData createTestCopilotTurnData(String turnId) {
    CopilotTurnData copilotData = new CopilotTurnData();
    copilotData.setTurnId(turnId);
    copilotData.setRole("copilot");
    copilotData.setTimestamp(Instant.now());

    ReplyData replyData = new ReplyData();
    replyData.setText("Test copilot message");
    copilotData.setReply(replyData);
    return copilotData;
  }

  private List<ConversationXmlData> createTestConversationXmlDataList() {
    List<ConversationXmlData> conversations = new ArrayList<>();
    conversations.add(new ConversationXmlData("00000000-0000-0000-0000-000000000001", "Conversation 1", Instant.now(),
        Instant.now()));
    conversations.add(new ConversationXmlData("00000000-0000-0000-0000-000000000002", "Conversation 2", Instant.now(),
        Instant.now()));
    return conversations;
  }

  private ChatProgressValue createTestChatProgressValue() {
    ChatProgressValue progress = new ChatProgressValue();
    progress.setKind(WorkDoneProgressKind.report);
    progress.setConversationId("00000000-0000-0000-0000-000000000000");
    progress.setTurnId("00000000-0000-0000-0000-000000000002");
    progress.setReply("Test reply");
    progress.setSuggestedTitle("Test Suggested Title");
    return progress;
  }

  private ConversationPersistenceManager createManagerWithRealDataFactory() throws Exception {
    ConversationPersistenceManager manager = new ConversationPersistenceManager(mockAuthStatusManager);
    setPrivateField(manager, "persistenceService", mockPersistenceService);
    return manager;
  }

  private CopilotTurnData getCachedCopilotTurn(ConversationPersistenceManager manager, String conversationId,
      String turnId) throws Exception {
    ConversationData conversationData = manager.loadConversation(conversationId).get();
    assertNotNull(conversationData);
    return conversationData.getTurns().stream()
        .filter(CopilotTurnData.class::isInstance)
        .map(CopilotTurnData.class::cast)
        .filter(turn -> turnId.equals(turn.getTurnId()))
        .findFirst()
        .orElseThrow();
  }

  private ChatProgressValue createThinkingProgressValue(String conversationId, String turnId, String thinkingText) {
    ChatProgressValue progress = new ChatProgressValue();
    progress.setKind(WorkDoneProgressKind.report);
    progress.setConversationId(conversationId);
    progress.setTurnId(turnId);
    progress.setThinking(new Thinking("server-thinking-id", thinkingText, null));
    return progress;
  }

  private ChatProgressValue createAgentRoundProgressValue(String conversationId, String turnId, int roundId,
      String reply) throws Exception {
    ChatProgressValue progress = new ChatProgressValue();
    progress.setKind(WorkDoneProgressKind.report);
    progress.setConversationId(conversationId);
    progress.setTurnId(turnId);
    AgentRound round = new AgentRound();
    setPrivateField(round, "roundId", roundId);
    setPrivateField(round, "reply", reply);
    setPrivateField(progress, "editAgentRounds", List.of(round));
    return progress;
  }

  private ChatProgressValue createReplyProgressValue(String turnId, String reply) {
    ChatProgressValue progress = new ChatProgressValue();
    progress.setTurnId(turnId);
    progress.setReply(reply);
    return progress;
  }

  private ChatProgressValue createToolCallProgressValue(String conversationId, String turnId, String status)
      throws Exception {
    AgentToolCall toolCall = new AgentToolCall();
    setPrivateField(toolCall, "id", "tool-1");
    setPrivateField(toolCall, "status", status);
    ChatProgressValue progress = createAgentRoundProgressValue(conversationId, turnId, 1, "");
    setPrivateField(progress.getAgentRounds().get(0), "toolCalls", List.of(toolCall));
    return progress;
  }

  private List<String> getToolCallStatuses(ConversationData conversation) {
    return conversation.getTurns().stream()
        .filter(CopilotTurnData.class::isInstance)
        .map(turn -> ((CopilotTurnData) turn).getReply().getEditAgentRounds())
        .filter(Objects::nonNull)
        .flatMap(List::stream)
        .flatMap(round -> round.getToolCalls().stream())
        .map(ToolCallData::getStatus)
        .toList();
  }

  /**
   * Holds the first write just before it takes the lock, giving later operations every chance to overtake it.
   */
  private <T> T runWhileFirstWriteIsStalled(ConversationPersistenceManager manager, Runnable firstWrite,
      Supplier<T> laterOperations) throws Exception {
    CountDownLatch firstWriteStalled = new CountDownLatch(1);
    CountDownLatch resumeFirstWrite = new CountDownLatch(1);
    ReadWriteLock realLock = new ReentrantReadWriteLock();
    ReadWriteLock stallingLock = mock(ReadWriteLock.class);
    lenient().when(stallingLock.readLock()).thenReturn(realLock.readLock());
    when(stallingLock.writeLock()).thenAnswer(invocation -> {
      firstWriteStalled.countDown();
      resumeFirstWrite.await();
      return realLock.writeLock();
    }).thenAnswer(invocation -> realLock.writeLock());
    setPrivateField(manager, "lock", stallingLock);

    firstWrite.run();
    try {
      assertTrue(firstWriteStalled.await(10, TimeUnit.SECONDS));
      T result = laterOperations.get();
      // Operations that do not wait for their turn run on the common pool, so let them finish first.
      ForkJoinPool.commonPool().awaitQuiescence(1, TimeUnit.SECONDS);
      return result;
    } finally {
      resumeFirstWrite.countDown();
    }
  }

  private void setPrivateField(Object target, String fieldName, Object value) throws Exception {
    var field = target.getClass().getDeclaredField(fieldName);
    field.setAccessible(true);
    field.set(target, value);
  }

  private ToolCallData createTestToolCallData(String id, String status) {
    ToolCallData toolCallData = new ToolCallData();
    toolCallData.setId(id);
    toolCallData.setName("run_in_terminal");
    toolCallData.setProgressMessage("Running command");
    toolCallData.setStatus(status);
    return toolCallData;
  }

  private Map<String, ConversationData> getConversationCache() throws Exception {
    var cacheField = ConversationPersistenceManager.class.getDeclaredField("conversationCache");
    cacheField.setAccessible(true);
    return (Map<String, ConversationData>) cacheField.get(persistenceManager);
  }
}