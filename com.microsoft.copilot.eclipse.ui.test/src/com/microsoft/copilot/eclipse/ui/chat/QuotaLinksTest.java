// Copyright (c) Microsoft Corporation.
// Licensed under the MIT license.

package com.microsoft.copilot.eclipse.ui.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import com.microsoft.copilot.eclipse.core.lsp.protocol.quota.CopilotPlan;
import com.microsoft.copilot.eclipse.core.lsp.protocol.quota.Quota;
import com.microsoft.copilot.eclipse.ui.UiConstants;
import com.microsoft.copilot.eclipse.ui.i18n.Messages;
import com.microsoft.copilot.eclipse.ui.utils.MenuUtils;

class QuotaLinksTest {

  @Test
  void testQuotaConstantsUseDirectGitHubUrls() {
    assertEquals("https://github.com/github-copilot/upgrade?utm_source=eclipse",
        UiConstants.COPILOT_UPGRADE_PLAN_URL);
    assertEquals("https://github.com/settings/billing/summary?utm_source=eclipse",
        UiConstants.ENABLE_ADDITIONAL_USAGE_URL);
    assertEquals("https://github.com/settings/billing/budgets?utm_source=eclipse",
        UiConstants.INCREASE_BUDGET_URL);
    assertEquals(UiConstants.INCREASE_BUDGET_URL, UiConstants.MANAGE_COPILOT_OVERAGE_URL);
  }

  @Test
  void testDocsAndSettingsConstantsUseSharedAliases() {
    assertEquals("https://aka.ms/ghcp/jetbrains/settings", UiConstants.MANAGE_COPILOT_URL);
    assertEquals("https://aka.ms/ghcp/jetbrains/cca", UiConstants.GITHUB_COPILOT_CODING_AGENT_LEARN_MORE_URL);
  }

  @Test
  void testOverageDestinationMatchesVisibleAction() {
    Quota additionalUsageDisabled = quota(false);
    assertEquals(Messages.menu_quota_enableAdditionalUsage,
        MenuUtils.getOverageRowLabel(additionalUsageDisabled));
    assertEquals(UiConstants.ENABLE_ADDITIONAL_USAGE_URL,
        MenuUtils.getOverageRowUrl(additionalUsageDisabled));
    assertEquals(UiConstants.ENABLE_ADDITIONAL_USAGE_URL,
        QuotaActions.forPlan(CopilotPlan.individual, false, false).get(0).url());

    Quota additionalUsageEnabled = quota(true);
    assertEquals(Messages.menu_quota_increaseBudget,
        MenuUtils.getOverageRowLabel(additionalUsageEnabled));
    assertEquals(UiConstants.INCREASE_BUDGET_URL,
        MenuUtils.getOverageRowUrl(additionalUsageEnabled));
    assertEquals(UiConstants.INCREASE_BUDGET_URL,
        QuotaActions.forPlan(CopilotPlan.individual, true, false).get(0).url());
  }

  @Test
  void testWelcomeAndLegacyQuotaLinks() {
    assertEquals("https://docs.github.com/en/copilot/get-started/plans?utm_source=eclipse",
        Messages.chat_welcomeView_freeCopilotLink);
    assertEquals("https://aka.ms/ghcp/jetbrains/additionalfeatures", Messages.chat_welcomeView_termsLink);
    assertEquals("https://aka.ms/ghcp/jetbrains/privacypolicy", Messages.chat_welcomeView_privacyPolicyLink);
    assertEquals("https://aka.ms/ghcp/jetbrains/codesuggestion", Messages.chat_welcomeView_footerPublicCodeLink);
    assertEquals(UiConstants.MANAGE_COPILOT_URL, Messages.chat_welcomeView_footerSettingsLink);
    assertEquals("https://aka.ms/ghcp/jetbrains/pricing", Messages.chat_noAuthView_checkSubLink);
    assertTrue(Messages.chat_model_unsupported_message.contains(
        "[https://github.com/settings/copilot](" + UiConstants.MANAGE_COPILOT_URL + ")"));
    assertEquals(UiConstants.COPILOT_UPGRADE_PLAN_URL, Messages.chat_noQuotaView_updatePlanLink);
    assertTrue(Messages.chat_noQuotaView_proProplusWarnMsg.contains(UiConstants.ENABLE_ADDITIONAL_USAGE_URL));
    assertFalse(Messages.chat_noQuotaView_proProplusWarnMsg.contains("aka.ms"));
  }

  @Test
  void testPreferenceHelpLinks() {
    assertTrue(com.microsoft.copilot.eclipse.ui.preferences.Messages.preferences_page_mcp_disabled_tip.contains(
        "https://aka.ms/ghcp/jetbrains/mcppolicy"));
    String customInstructionsUrl = "https://docs.github.com/en/copilot/how-tos/copilot-on-github/"
        + "customize-copilot/add-custom-instructions/add-repository-instructions?tool=eclipse&utm_source=eclipse";
    assertTrue(com.microsoft.copilot.eclipse.ui.preferences.Messages
        .preferences_page_custom_instructions_copilot_instructions_desc.contains(customInstructionsUrl));
    assertTrue(com.microsoft.copilot.eclipse.ui.preferences.Messages
        .preferences_page_custom_instructions_project_intro.contains(customInstructionsUrl));
  }

  private Quota quota(boolean overagePermitted) {
    return new Quota(50, false, overagePermitted, 0, 100, 50, null);
  }
}
