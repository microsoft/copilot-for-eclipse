// Copyright (c) Microsoft Corporation.
// Licensed under the MIT license.

package com.microsoft.copilot.eclipse.core.lsp;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.net.URI;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import com.google.gson.Gson;
import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IWorkspaceRoot;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.NullProgressMonitor;
import org.eclipse.e4.core.contexts.EclipseContextFactory;
import org.eclipse.e4.core.services.events.IEventBroker;
import org.eclipse.lsp4j.WorkspaceFolder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.osgi.framework.FrameworkUtil;
import org.osgi.service.event.EventHandler;

import com.microsoft.copilot.eclipse.core.CopilotCore;
import com.microsoft.copilot.eclipse.core.FeatureFlags;
import com.microsoft.copilot.eclipse.core.chat.ChatEventsManager;
import com.microsoft.copilot.eclipse.core.chat.service.IChatServiceManager;
import com.microsoft.copilot.eclipse.core.chat.service.IReferencedFileService;
import com.microsoft.copilot.eclipse.core.events.CopilotEventConstants;
import com.microsoft.copilot.eclipse.core.lsp.protocol.ConversationCapabilities;
import com.microsoft.copilot.eclipse.core.lsp.protocol.ConversationContextParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.CurrentEditorContext;
import com.microsoft.copilot.eclipse.core.lsp.protocol.DidChangeFeatureFlagsParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.McpSamplingConfig;
import com.microsoft.copilot.eclipse.core.lsp.protocol.ReadMcpSamplingConfigParams;
import com.microsoft.copilot.eclipse.core.lsp.protocol.policy.DidChangePolicyParams;
import com.microsoft.copilot.eclipse.core.utils.FileUtils;

@ExtendWith(MockitoExtension.class)
class CopilotLanguageClientTests {

  private CopilotLanguageClient client;

  @Mock
  private CopilotCore plugin;

  @Mock
  private IChatServiceManager chatServiceManager;

  @Mock
  private IReferencedFileService fileService;

  @Mock
  private ChatEventsManager chatEventsManager;

  @BeforeEach
  void setUp() {
    client = new CopilotLanguageClient();
  }

  @Test
  void testResolveCurrentEditorSkill() throws InterruptedException, ExecutionException {
    // Arrange
    ConversationContextParams params = new ConversationContextParams("", "",
        ConversationCapabilities.CURRENT_EDITOR_SKILL);
    IFile file = mock(IFile.class);
    String expectedUri = "file:///path/to/file.txt";

    try (MockedStatic<CopilotCore> copilotCoreMock = Mockito.mockStatic(CopilotCore.class);
        MockedStatic<FileUtils> fileUtilsMock = Mockito.mockStatic(FileUtils.class)) {

      copilotCoreMock.when(CopilotCore::getPlugin).thenReturn(plugin);
      when(plugin.getChatServiceManager()).thenReturn(chatServiceManager);
      when(chatServiceManager.getReferencedFileService()).thenReturn(fileService);
      when(fileService.getCurrentFile()).thenReturn(file);
      fileUtilsMock.when(() -> FileUtils.getResourceUri(file)).thenReturn(expectedUri);

      // Act
      CompletableFuture<Object[]> future = client.getConversationContext(params);
      Object[] result = future.get();

      // Assert
      assertNotNull(result);
      assertEquals(2, result.length);
      assertEquals(CurrentEditorContext.class, result[0].getClass());
      assertEquals(expectedUri, ((CurrentEditorContext) result[0]).getUri());
      assertNull(result[1]);
    }
  }

  @Test
  void testOnDidChangeFeatureFlags() {
    // Arrange
    DidChangeFeatureFlagsParams params = new DidChangeFeatureFlagsParams();
    Map<String, String> featureFlags = new HashMap<>();
    featureFlags.put("agent_mode", "1");
    featureFlags.put("mcp", "0");
    params.setFeatureFlags(featureFlags);
    params.setByokEnabled(false);

    FeatureFlags mockFeatureFlags = mock(FeatureFlags.class);

    try (MockedStatic<CopilotCore> copilotCoreMock = Mockito.mockStatic(CopilotCore.class)) {
      copilotCoreMock.when(CopilotCore::getPlugin).thenReturn(plugin);
      when(plugin.getFeatureFlags()).thenReturn(mockFeatureFlags);

      // Act
      client.onDidChangeFeatureFlags(params);

      // Assert
      verify(mockFeatureFlags).setAgentModeEnabled(true);
      verify(mockFeatureFlags).setMcpEnabled(false);
      verify(mockFeatureFlags).setByokEnabled(false);
    }
  }

  @Test
  void testOnDidChangeFeatureFlagsWithEmptyFeatureFlags() {
    // Arrange
    DidChangeFeatureFlagsParams params = new DidChangeFeatureFlagsParams();
    Map<String, String> featureFlags = new HashMap<>();
    params.setFeatureFlags(featureFlags);

    FeatureFlags mockFeatureFlags = mock(FeatureFlags.class);

    try (MockedStatic<CopilotCore> copilotCoreMock = Mockito.mockStatic(CopilotCore.class)) {
      copilotCoreMock.when(CopilotCore::getPlugin).thenReturn(plugin);
      when(plugin.getFeatureFlags()).thenReturn(mockFeatureFlags);

      // Act
      client.onDidChangeFeatureFlags(params);

      // Assert - should by default enable agent mode, MCP and editor preview
      verify(mockFeatureFlags).setAgentModeEnabled(true);
      verify(mockFeatureFlags).setMcpEnabled(true);
      verify(mockFeatureFlags).setByokEnabled(true);
    }
  }

  @Test
  void testReadMcpSamplingConfig_requiresConfirmationAndAllowsAllModels() throws Exception {
    McpSamplingConfig expected = new McpSamplingConfig(false, false, List.of());

    try (MockedStatic<CopilotCore> copilotCoreMock = Mockito.mockStatic(CopilotCore.class)) {
      copilotCoreMock.when(CopilotCore::getPlugin).thenReturn(plugin);
      when(plugin.getChatEventsManager()).thenReturn(chatEventsManager);
      when(chatEventsManager.getMcpSamplingConfig("test-server")).thenReturn(expected);

      Object[] result = client.readMcpSamplingConfig(new ReadMcpSamplingConfigParams("test-server")).get();

      assertEquals(2, result.length);
      assertEquals(expected, result[0]);
      assertNull(result[1]);
    }
  }

  @Test
  void testReadMcpSamplingConfig_reflectsPersistedAlwaysAllowDecision() throws Exception {
    McpSamplingConfig approved = new McpSamplingConfig(true, false, List.of());

    try (MockedStatic<CopilotCore> copilotCoreMock = Mockito.mockStatic(CopilotCore.class)) {
      copilotCoreMock.when(CopilotCore::getPlugin).thenReturn(plugin);
      when(plugin.getChatEventsManager()).thenReturn(chatEventsManager);
      when(chatEventsManager.getMcpSamplingConfig("test-server")).thenReturn(approved);

      Object[] result = client.readMcpSamplingConfig(new ReadMcpSamplingConfigParams("test-server")).get();

      assertEquals(approved, result[0]);
      assertTrue(((McpSamplingConfig) result[0]).alwaysAllow());
    }
  }

  @Test
  void testOnDidChangePolicy_publishesAutoModelPolicyEventOnlyWhenValueChanges() throws InterruptedException {
    IEventBroker eventBroker = EclipseContextFactory
        .getServiceContext(FrameworkUtil.getBundle(getClass()).getBundleContext())
        .get(IEventBroker.class);
    assertNotNull(eventBroker);

    CountDownLatch eventReceived = new CountDownLatch(1);
    CountDownLatch duplicateEventReceived = new CountDownLatch(1);
    AtomicInteger eventCount = new AtomicInteger();
    AtomicReference<Object> eventData = new AtomicReference<>();
    EventHandler eventHandler = event -> {
      eventData.set(event.getProperty(IEventBroker.DATA));
      if (eventCount.incrementAndGet() == 1) {
        eventReceived.countDown();
      } else {
        duplicateEventReceived.countDown();
      }
    };
    eventBroker.subscribe(CopilotEventConstants.TOPIC_DID_CHANGE_AUTO_MODEL_POLICY, eventHandler);

    DidChangePolicyParams params = new Gson().fromJson("""
        {
          "mcp.contributionPoint.enabled": false,
          "customAgent.enabled": true,
          "agentMode.autoApproval.enabled": true,
          "autoModel.enabled": false
        }
        """, DidChangePolicyParams.class);
    FeatureFlags featureFlags = new FeatureFlags();

    try (MockedStatic<CopilotCore> copilotCoreMock = Mockito.mockStatic(CopilotCore.class)) {
      copilotCoreMock.when(CopilotCore::getPlugin).thenReturn(plugin);
      when(plugin.getFeatureFlags()).thenReturn(featureFlags);

      client.onDidChangePolicy(params);

      assertTrue(eventReceived.await(5, TimeUnit.SECONDS));
      assertEquals(Boolean.FALSE, eventData.get());

      client.onDidChangePolicy(params);

      assertFalse(duplicateEventReceived.await(500, TimeUnit.MILLISECONDS));
      assertEquals(1, eventCount.get());
    } finally {
      eventBroker.unsubscribe(eventHandler);
    }
  }

  @Test
  void testWorkspaceFolders_withProjects_returnsOnlyWorkspaceRoot() throws Exception {
    IWorkspaceRoot root = ResourcesPlugin.getWorkspace().getRoot();
    IProject project = root.getProject("WorkspaceFoldersTestProject");
    project.create(new NullProgressMonitor());
    project.open(new NullProgressMonitor());

    try {
      List<WorkspaceFolder> folders = client.workspaceFolders().get(5, TimeUnit.SECONDS);

      assertEquals(1, folders.size());
      assertEquals(root.getLocation().toFile().toPath(), Path.of(URI.create(folders.get(0).getUri())));
    } finally {
      project.delete(true, true, new NullProgressMonitor());
    }
  }
}
