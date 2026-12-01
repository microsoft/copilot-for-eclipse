// Copyright (c) Microsoft Corporation.
// Licensed under the MIT license.

package com.microsoft.copilot.eclipse.ui.chat.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IProject;
import org.eclipse.core.resources.IProjectDescription;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.jobs.Job;
import org.eclipse.jface.preference.IPreferenceStore;
import org.eclipse.lsp4j.WorkspaceFolder;
import org.eclipse.ui.IWorkbench;
import org.eclipse.ui.PlatformUI;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.mockito.Mockito;

import com.microsoft.copilot.eclipse.core.AuthStatusManager;
import com.microsoft.copilot.eclipse.core.Constants;
import com.microsoft.copilot.eclipse.core.lsp.CopilotLanguageServerConnection;
import com.microsoft.copilot.eclipse.core.lsp.protocol.ChatMode;
import com.microsoft.copilot.eclipse.core.lsp.protocol.ConversationTemplate;
import com.microsoft.copilot.eclipse.core.lsp.protocol.CopilotScope;
import com.microsoft.copilot.eclipse.core.lsp.protocol.CopilotStatusResult;
import com.microsoft.copilot.eclipse.ui.CopilotUi;
import com.microsoft.copilot.eclipse.ui.preferences.LanguageServerSettingManager;

class ChatCompletionServiceTest {

  private static final String TEST_PROJECT_NAME = "ChatCompletionServiceTestProject";

  private static CopilotLanguageServerConnection mockLsConnection;

  private static AuthStatusManager mockAuthStatusManager;

  private static ChatCompletionService chatCompletionService;
  private static MockedStatic<CopilotUi> copilotUiMock;
  private static MockedStatic<PlatformUI> platformUiMock;

  @BeforeAll
  static void setUp() {
    // Initialize the mocks
    mockLsConnection = Mockito.mock(CopilotLanguageServerConnection.class);
    mockAuthStatusManager = Mockito.mock(AuthStatusManager.class);

    // Mock CopilotUi.getPlugin() so the constructor can register its preference listener
    CopilotUi mockPlugin = mock(CopilotUi.class);
    IPreferenceStore mockPreferenceStore = mock(IPreferenceStore.class);
    LanguageServerSettingManager mockSettingManager = mock(LanguageServerSettingManager.class);
    when(mockPlugin.getLanguageServerSettingManager()).thenReturn(mockSettingManager);
    when(mockPlugin.getPreferenceStore()).thenReturn(mockPreferenceStore);
    when(mockPreferenceStore.getBoolean(Constants.ENABLE_SKILLS)).thenReturn(true);
    copilotUiMock = Mockito.mockStatic(CopilotUi.class);
    copilotUiMock.when(CopilotUi::getPlugin).thenReturn(mockPlugin);

    // Mock PlatformUI so the constructor can safely obtain an IEventBroker
    IWorkbench mockWorkbench = mock(IWorkbench.class);
    when(mockWorkbench.getService(any())).thenReturn(null);
    platformUiMock = Mockito.mockStatic(PlatformUI.class);
    platformUiMock.when(PlatformUI::getWorkbench).thenReturn(mockWorkbench);

    ConversationTemplate template = new ConversationTemplate("test", null, null,
        List.of(CopilotScope.CHAT_PANEL), null);
    ConversationTemplate[] templates = new ConversationTemplate[] { template };
    when(mockLsConnection.listConversationTemplates(any())).thenReturn(CompletableFuture.completedFuture(templates));
    when(mockAuthStatusManager.getCopilotStatus()).thenReturn(CopilotStatusResult.OK);
    chatCompletionService = new ChatCompletionService(mockLsConnection, mockAuthStatusManager);
    try {
      Job.getJobManager().join(ChatCompletionService.REFRESH_JOB_FAMILY, null);
    } catch (InterruptedException e) {
      // ignore
    }
  }

  @AfterAll
  static void tearDown() {
    if (chatCompletionService != null) {
      chatCompletionService.dispose();
    }
    if (copilotUiMock != null) {
      copilotUiMock.close();
    }
    if (platformUiMock != null) {
      platformUiMock.close();
    }
  }

  @BeforeEach
  void resetInvocations() throws Exception {
    deleteTestProject();
    awaitRefresh();
    Mockito.clearInvocations(mockLsConnection);
  }

  @AfterEach
  void cleanUpProject() throws Exception {
    deleteTestProject();
    awaitRefresh();
  }

  @Test
  void testProjectAddedTriggersTemplateRefresh() throws Exception {
    IProject project = ResourcesPlugin.getWorkspace().getRoot().getProject(TEST_PROJECT_NAME);
    project.create(null);
    project.open(null);
    awaitRefresh();

    assertTrue(lastFetchedFolderNames().contains(TEST_PROJECT_NAME));
  }

  @Test
  void testProjectCloseAndOpenTriggerTemplateRefresh() throws Exception {
    IProject project = createAndOpenTestProject();

    Mockito.clearInvocations(mockLsConnection);
    project.close(null);
    awaitRefresh();
    assertFalse(lastFetchedFolderNames().contains(TEST_PROJECT_NAME));

    Mockito.clearInvocations(mockLsConnection);
    project.open(null);
    awaitRefresh();
    assertTrue(lastFetchedFolderNames().contains(TEST_PROJECT_NAME));
  }

  @Test
  void testProjectRemovedTriggersTemplateRefresh() throws Exception {
    createAndOpenTestProject();

    Mockito.clearInvocations(mockLsConnection);
    deleteTestProject();
    awaitRefresh();

    assertFalse(lastFetchedFolderNames().contains(TEST_PROJECT_NAME));
  }

  @Test
  void testProjectDescriptionChangeTriggersTemplateRefresh() throws Exception {
    IProject project = createAndOpenTestProject();

    Mockito.clearInvocations(mockLsConnection);
    IProjectDescription description = project.getDescription();
    description.setComment("changed");
    project.setDescription(description, null);
    awaitRefresh();

    // The folder list only carries name and location, so it is unchanged; the project must still be listed.
    assertTrue(lastFetchedFolderNames().contains(TEST_PROJECT_NAME));
  }

  @Test
  void testNonProjectChangeDoesNotTriggerTemplateRefresh() throws Exception {
    IProject project = createAndOpenTestProject();

    Mockito.clearInvocations(mockLsConnection);
    IFile file = project.getFile("file.txt");
    file.create(new ByteArrayInputStream("content".getBytes()), true, null);
    file.setContents(new ByteArrayInputStream("changed".getBytes()), true, false, null);
    awaitRefresh();

    verify(mockLsConnection, never()).listConversationTemplates(any());
  }

  private IProject createAndOpenTestProject() throws Exception {
    IProject project = ResourcesPlugin.getWorkspace().getRoot().getProject(TEST_PROJECT_NAME);
    project.create(null);
    project.open(null);
    awaitRefresh();
    return project;
  }

  private void deleteTestProject() throws Exception {
    IProject project = ResourcesPlugin.getWorkspace().getRoot().getProject(TEST_PROJECT_NAME);
    if (project.exists()) {
      project.delete(true, true, null);
    }
  }

  /**
   * Resource change listeners run synchronously at the end of the workspace operation, so by the time the operation
   * returns the refresh job has already been scheduled and can be joined.
   */
  private void awaitRefresh() throws Exception {
    Job.getJobManager().join(ChatCompletionService.REFRESH_JOB_FAMILY, null);
  }

  private List<String> lastFetchedFolderNames() {
    @SuppressWarnings("unchecked")
    ArgumentCaptor<List<WorkspaceFolder>> captor = ArgumentCaptor.forClass(List.class);
    verify(mockLsConnection, atLeastOnce()).listConversationTemplates(captor.capture());
    return captor.getValue().stream().map(WorkspaceFolder::getName).toList();
  }

  @Test
  void testConstructor() {
    boolean result = chatCompletionService.isTempaltesReady();
    assertTrue(result);
  }

  @Test
  void testInitConversationTemplates() throws Exception {
    assertEquals(1, chatCompletionService.getFilteredTemplates(ChatMode.Ask).length);
  }

  @Test
  void testIsBrokenCommand() {
    assertTrue(chatCompletionService.isBrokenCommand("/tes", 4));
    assertFalse(chatCompletionService.isBrokenCommand("/tes", 3));
  }

  @Test
  void testIsCommand() {
    assertTrue(chatCompletionService.isCommand("/test"));
    assertFalse(chatCompletionService.isCommand("/invalid"));
    assertFalse(chatCompletionService.isCommand("@workspace"));
    assertFalse(chatCompletionService.isCommand("@project"));
  }

  @Test
  void testGetFilteredTemplates() {
    assertNotNull(chatCompletionService.getFilteredTemplates(ChatMode.Ask));
  }
}