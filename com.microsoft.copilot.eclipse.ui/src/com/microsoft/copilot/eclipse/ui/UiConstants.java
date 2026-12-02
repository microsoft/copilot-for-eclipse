// Copyright (c) Microsoft Corporation.
// Licensed under the MIT license.

package com.microsoft.copilot.eclipse.ui;

/**
 * A class to hold all the public constants used in the GitHub Copilot UI.
 */
public class UiConstants {

  private UiConstants() {
    // prevent instantiation
  }

  public static final int TOOLBAR_ICON_WIDTH_IN_PIEXL = 16;
  public static final int TOOLBAR_ICON_HEIGHT_IN_PIEXL = 16;

  public static final int BTN_PADDING = 3;

  /**
   * The URL constants for the Copilot menu.
   */
  public static final String OPEN_URL_COMMAND_ID = "com.microsoft.copilot.eclipse.commands.openUrl";
  public static final String OPEN_URL_PARAMETER_NAME = "com.microsoft.copilot.eclipse.commands.openUrl.url";
  public static final String OPEN_CHAT_VIEW_COMMAND_ID = "com.microsoft.copilot.eclipse.commands.openChatView";
  public static final String OPEN_QUICK_START_COMMAND_ID = "com.microsoft.copilot.eclipse.commands.openQuickStart";
  public static final String OPEN_WHATS_NEW_COMMAND_ID = "com.microsoft.copilot.eclipse.commands.showWhatIsNew";
  public static final String COPILOT_FEEDBACK_FORUM_URL = "https://aka.ms/copiloteclipse-feedback";
  public static final String COPILOT_UPGRADE_PLAN_URL =
      "https://github.com/github-copilot/upgrade?utm_source=eclipse";
  // Fixed docs/settings links reuse the managed aka.ms/ghcp/jetbrains/* aliases shared with IntelliJ.
  public static final String MANAGE_COPILOT_URL = "https://aka.ms/ghcp/jetbrains/settings";
  public static final String ENABLE_ADDITIONAL_USAGE_URL =
      "https://github.com/settings/billing/summary?utm_source=eclipse";
  public static final String INCREASE_BUDGET_URL =
      "https://github.com/settings/billing/budgets?utm_source=eclipse";
  public static final String MANAGE_COPILOT_OVERAGE_URL = INCREASE_BUDGET_URL;
  public static final String OPEN_CHAT_VIEW_INPUT_VALUE =
      "com.microsoft.copilot.eclipse.commands.openChatView.inputValue";
  public static final String OPEN_CHAT_VIEW_AUTO_SEND = "com.microsoft.copilot.eclipse.commands.openChatView.autoSend";
  public static final String OPEN_CHAT_VIEW_MODE = "com.microsoft.copilot.eclipse.commands.openChatView.mode";

  public static final String GITHUB_COPILOT_CODING_AGENT_SLUG = "github-copilot-coding-agent";
  public static final String GITHUB_COPILOT_CODING_AGENT_LEARN_MORE_URL = "https://aka.ms/ghcp/jetbrains/cca";
  public static final String TERMINAL_DEPENDENCY_GUIDE_URL = "https://aka.ms/terminal-dependency-guide";
  public static final String COPILOT_RATE_LIMIT_INFO_URL = "https://aka.ms/github-copilot-rate-limit-error";
}
