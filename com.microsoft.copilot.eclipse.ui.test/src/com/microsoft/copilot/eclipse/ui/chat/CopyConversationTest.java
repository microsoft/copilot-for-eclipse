// Copyright (c) Microsoft Corporation.
// Licensed under the MIT license.

package com.microsoft.copilot.eclipse.ui.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.eclipse.swt.SWT;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import com.microsoft.copilot.eclipse.core.AuthStatusManager;
import com.microsoft.copilot.eclipse.core.lsp.protocol.AgentToolCall;
import com.microsoft.copilot.eclipse.core.lsp.protocol.codingagent.CodingAgentMessageRequestParams;
import com.microsoft.copilot.eclipse.core.persistence.CopilotTurnData;
import com.microsoft.copilot.eclipse.ui.utils.SwtUtils;

@ExtendWith(MockitoExtension.class)
class CopyConversationTest extends BaseTurnWidgetTestSupport {

  @Test
  void testEmptyConversation_skipsBlankTurns() {
    SwtUtils.invokeOnDisplayThread(() -> {
      ChatContentViewer viewer = new ChatContentViewer(shell, SWT.NONE, mockChatServiceManager);
      assertFalse(viewer.hasMessages());
      viewer.getLatestOrCreateNewTurnWidget(TURN_ID, true, true).appendMessage("  ");
      assertFalse(viewer.hasMessages());
      assertEquals("", viewer.getConversationMarkdown());
    });
  }

  @Test
  void testConversation_preservesPromptsAndStreamedCodeBlocksInOrder() {
    SwtUtils.invokeOnDisplayThread(() -> {
      when(mockChatServiceManager.getAuthStatusManager()).thenReturn(mock(AuthStatusManager.class));
      when(mockChatServiceManager.getAvatarService().getAvatarForCurrentUser(shell.getDisplay()))
          .thenReturn(shell.getDisplay().getSystemImage(SWT.ICON_INFORMATION));
      ChatContentViewer viewer = new ChatContentViewer(shell, SWT.NONE, mockChatServiceManager);
      viewer.startNewTurn("prompt", "Show **two** examples");
      BaseTurnWidget reply = viewer.getLatestOrCreateNewTurnWidget(TURN_ID, true, false);
      reply.appendMessage("First:\n```ja");
      reply.appendMessage("va\n  int x = 1;\n```\n");
      viewer.getLatestOrCreateNewTurnWidget("continued", true, false)
          .appendMessage("Second:\n```text\nhello\n```\nDone.");
      reply.flushMessageBuffer();

      assertTrue(viewer.hasMessages());
      assertEquals("## User\n\nShow **two** examples\n\n## GitHub Copilot\n\n"
          + "First:\n```java\n  int x = 1;\n```\nSecond:\n```text\nhello\n```\nDone.",
          viewer.getConversationMarkdown());
    });
  }

  @Test
  void testConversation_includesOffscreenTurnsAndUnfinishedReply() {
    SwtUtils.invokeOnDisplayThread(() -> {
      ChatContentViewer viewer = new ChatContentViewer(shell, SWT.NONE, mockChatServiceManager);
      BaseTurnWidget previous = viewer.getLatestOrCreateNewTurnWidget(TURN_ID, true, true);
      previous.appendMessage("Earlier");
      previous.setVisible(false);
      viewer.getLatestOrCreateNewTurnWidget("next", true, true).appendMessage("In progress");
      assertEquals("## GitHub Copilot\n\nEarlier\n\n## GitHub Copilot\n\nIn progress",
          viewer.getConversationMarkdown());
    });
  }

  @Test
  void testConversation_streamedClosingFenceIsNotDuplicatedBeforeFlush() {
    SwtUtils.invokeOnDisplayThread(() -> {
      ChatContentViewer viewer = new ChatContentViewer(shell, SWT.NONE, mockChatServiceManager);
      String code = "```java\nint x;\n```";
      viewer.getLatestOrCreateNewTurnWidget(TURN_ID, true, true).appendMessage(code);
      assertEquals("## GitHub Copilot\n\n" + code, viewer.getConversationMarkdown());
    });
  }

  @Test
  void testConversation_cancelledCodeBlockDoesNotSwallowNextTurn() {
    SwtUtils.invokeOnDisplayThread(() -> {
      ChatContentViewer viewer = new ChatContentViewer(shell, SWT.NONE, mockChatServiceManager);
      viewer.getLatestOrCreateNewTurnWidget(TURN_ID, true, true).appendMessage("```java\nint x;");
      viewer.getLatestOrCreateNewTurnWidget("next", true, true).appendMessage("Next");
      assertEquals("## GitHub Copilot\n\n```java\nint x;\n```\n\n## GitHub Copilot\n\nNext",
          viewer.getConversationMarkdown());
    });
  }

  @Test
  void testConversation_restoredSubagentMatchesLiveReplyOrder() {
    SwtUtils.invokeOnDisplayThread(() -> {
      ChatContentViewer viewer = new ChatContentViewer(shell, SWT.NONE, mockChatServiceManager);
      BaseTurnWidget parent = viewer.getLatestOrCreateNewTurnWidget(TURN_ID, true, true);
      AgentToolCall call = mock(AgentToolCall.class);
      when(call.getName()).thenReturn("run_subagent");
      when(call.getId()).thenReturn("tool");
      when(call.getStatus()).thenReturn("running");
      parent.appendMessage("Before");
      parent.appendToolCallStatus(call);
      parent.appendMessage("```text\nnested\n```");
      when(call.getStatus()).thenReturn("completed");
      parent.appendToolCallStatus(call);
      parent.appendMessage("After");
      String expected = "## GitHub Copilot\n\nBefore\n\n```text\nnested\n```\n\nAfter";
      assertEquals(expected, viewer.getConversationMarkdown());

      ChatContentViewer restored = new ChatContentViewer(shell, SWT.NONE, mockChatServiceManager);
      BaseTurnWidget turn = restored.getLatestOrCreateNewTurnWidget(TURN_ID, true, true);
      turn.appendMessage("Before");
      turn.appendToolCallStatus(call);
      turn.appendMessage("After");
      CopilotTurnData nested = new CopilotTurnData();
      nested.getReply().setText("```text\nnested\n```");
      turn.restoreSubagentContent("tool", nested, null);
      assertEquals(expected, restored.getConversationMarkdown());
    });
  }

  @Test
  void testConversation_toolBoundaryKeepsLongFenceOnSeparateLine() {
    SwtUtils.invokeOnDisplayThread(() -> {
      ChatContentViewer viewer = new ChatContentViewer(shell, SWT.NONE, mockChatServiceManager);
      BaseTurnWidget turn = viewer.getLatestOrCreateNewTurnWidget(TURN_ID, true, true);
      turn.appendMessage("Before");
      AgentToolCall tool = mock(AgentToolCall.class);
      when(tool.getId()).thenReturn("tool");
      when(tool.getStatus()).thenReturn("completed");
      when(tool.getProgressMessage()).thenReturn("Read file");
      turn.appendToolCallStatus(tool);
      String code = "````markdown\n```\n````\n";
      turn.appendMessage(code);
      assertEquals("## GitHub Copilot\n\nBefore\n\n" + code, viewer.getConversationMarkdown());
    });
  }

  @Test
  void testConversation_includesCodingAgentMessageAndLink() {
    SwtUtils.invokeOnDisplayThread(() -> {
      ChatContentViewer viewer = new ChatContentViewer(shell, SWT.NONE, mockChatServiceManager);
      CodingAgentMessageRequestParams card = new CodingAgentMessageRequestParams();
      card.setTitle("Changes ready");
      card.setDescription("Details ".repeat(15));
      card.setPrLink("https://github.com/example/project/pull/1");
      viewer.getLatestOrCreateNewTurnWidget(TURN_ID, true, true).createAgentMessageWidget(card);
      assertEquals("## GitHub Copilot\n\n**Changes ready**\n\n" + card.getDescription() + "\n\n"
          + card.getPrLink() + "\n\n", viewer.getConversationMarkdown());
    });
  }
}
