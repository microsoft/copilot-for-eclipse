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
    assertEquals("https://github.com/settings/copilot?utm_source=eclipse",
        UiConstants.MANAGE_COPILOT_URL);
    assertEquals("https://github.com/settings/billing/summary?utm_source=eclipse",
        UiConstants.ENABLE_ADDITIONAL_USAGE_URL);
    assertEquals("https://github.com/settings/billing/budgets?utm_source=eclipse",
        UiConstants.INCREASE_BUDGET_URL);
    assertEquals(UiConstants.INCREASE_BUDGET_URL, UiConstants.MANAGE_COPILOT_OVERAGE_URL);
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
  void testWelcomeAndLegacyQuotaLinksUseDirectDestinations() {
    assertEquals(
        "https://docs.github.com/en/site-policy/github-terms/github-terms-for-additional-products-and-features#github-copilot",
        Messages.chat_welcomeView_termsLink);
    assertEquals(
        "https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement",
        Messages.chat_welcomeView_privacyPolicyLink);
    assertEquals("https://docs.github.com/en/copilot/how-tos/get-code-suggestions/find-matching-code",
        Messages.chat_welcomeView_footerPublicCodeLink);
    assertEquals("https://github.com/settings/copilot?utm_source=eclipse",
        Messages.chat_welcomeView_footerSettingsLink);
    assertEquals(UiConstants.COPILOT_UPGRADE_PLAN_URL, Messages.chat_noQuotaView_updatePlanLink);
    assertTrue(Messages.chat_noQuotaView_proProplusWarnMsg.contains(UiConstants.ENABLE_ADDITIONAL_USAGE_URL));
    assertFalse(Messages.chat_noQuotaView_proProplusWarnMsg.contains("aka.ms"));
  }

  private Quota quota(boolean overagePermitted) {
    return new Quota(50, false, overagePermitted, 0, 100, 50, null);
  }
}
