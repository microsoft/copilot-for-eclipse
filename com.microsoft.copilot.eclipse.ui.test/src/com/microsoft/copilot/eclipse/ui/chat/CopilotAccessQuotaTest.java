// Copyright (c) Microsoft Corporation.
// Licensed under the MIT license.

package com.microsoft.copilot.eclipse.ui.chat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.google.gson.Gson;
import com.microsoft.copilot.eclipse.core.lsp.protocol.quota.CheckQuotaResult;
import com.microsoft.copilot.eclipse.core.lsp.protocol.quota.CopilotPlan;
import com.microsoft.copilot.eclipse.core.lsp.protocol.quota.Quota;
import com.microsoft.copilot.eclipse.ui.i18n.Messages;
import com.microsoft.copilot.eclipse.ui.utils.MenuUtils;

class CopilotAccessQuotaTest {

  @Test
  void testAccessPlanDeserializationAndDisplayName() {
    CopilotPlan plan = new Gson().fromJson("\"access_pay_as_you_go\"", CopilotPlan.class);

    assertEquals(CopilotPlan.access_pay_as_you_go, plan);
    assertEquals("Copilot Access", MenuUtils.getPlanLabel(plan));
  }

  @Test
  void testOrganizationPlansIncludeCopilotAccess() {
    for (CopilotPlan plan : List.of(CopilotPlan.business, CopilotPlan.enterprise,
        CopilotPlan.access_pay_as_you_go)) {
      assertTrue(plan.isOrganizationPlan(), "Expected organization plan: " + plan);
      assertTrue(MenuUtils.isOrgPlan(plan), "Expected MenuUtils organization plan: " + plan);
      assertFalse(MenuUtils.isCfiPlan(plan), "Organization plan must not be treated as individual: " + plan);
    }
  }

  @Test
  void testAccessUsesOrganizationQuotaPresentation() {
    CheckQuotaResult bounded = createQuotaResult(CopilotPlan.access_pay_as_you_go, false, true, true, false);

    assertTrue(MenuUtils.hasPremiumQuotaRow(bounded));
    assertFalse(MenuUtils.shouldShowOverageRow(bounded));
    assertFalse(MenuUtils.shouldShowUpgradePlanRow(bounded.copilotPlan(), bounded.canUpgradePlan()));
    assertEquals(Messages.menu_quota_additionalUsageOrgEnabledTooltip,
        MenuUtils.getAdditionalUsageRowTooltip(bounded));

    CheckQuotaResult unlimited = createQuotaResult(CopilotPlan.access_pay_as_you_go, true, true, true, null);
    assertTrue(MenuUtils.isOrgUnlimited(unlimited));
    assertFalse(MenuUtils.hasPremiumQuotaRow(unlimited));
  }

  @Test
  void testOrganizationPlansFollowServerUpgradeFlagAndHideOverageActions() {
    for (CopilotPlan plan : List.of(CopilotPlan.business, CopilotPlan.enterprise,
        CopilotPlan.access_pay_as_you_go)) {
      for (Boolean canUpgradePlan : new Boolean[] {null, false}) {
        assertTrue(QuotaActions.forPlan(plan, false, canUpgradePlan).isEmpty(),
            "Expected no actions for " + plan + " with canUpgradePlan=" + canUpgradePlan);
        assertFalse(MenuUtils.shouldShowUpgradePlanRow(plan, canUpgradePlan),
            "Expected no upgrade row for " + plan + " with canUpgradePlan=" + canUpgradePlan);
      }
      List<QuotaActions.QuotaAction> upgradeActions = QuotaActions.forPlan(plan, false, true);
      assertEquals(1, upgradeActions.size(),
          "Expected only upgrade action for " + plan + " when canUpgradePlan=true");
      assertEquals(Messages.menu_quota_upgradePlan, upgradeActions.get(0).label());
      assertTrue(upgradeActions.get(0).primary());
      assertTrue(MenuUtils.shouldShowUpgradePlanRow(plan, true),
          "Expected upgrade row for " + plan + " when canUpgradePlan=true");
    }
  }

  @Test
  void testAccessDoesNotRetryWithIncludedLegacyFallback() {
    CheckQuotaResult access = createQuotaResult(CopilotPlan.access_pay_as_you_go, false, false, false, null);
    CheckQuotaResult business = createQuotaResult(CopilotPlan.business, false, false, false, null);
    CheckQuotaResult tbbIndividual = createQuotaResult(CopilotPlan.individual, false, false, true, null);

    assertFalse(ChatContentViewer.shouldUseLegacyFallback(access, 402));
    assertTrue(ChatContentViewer.shouldUseLegacyFallback(business, 402));
    assertFalse(ChatContentViewer.shouldUseLegacyFallback(tbbIndividual, 402));
    assertFalse(ChatContentViewer.shouldUseLegacyFallback(business, 500));
  }

  private CheckQuotaResult createQuotaResult(CopilotPlan plan, boolean unlimited, boolean overagePermitted,
      boolean tokenBasedBillingEnabled, Boolean canUpgradePlan) {
    Quota unmetered = new Quota(100, true, false, 0, 0, 0, null);
    Quota premium = new Quota(50, unlimited, overagePermitted, 0, 0, 0, null);
    return new CheckQuotaResult(unmetered, unmetered, premium, "2026-12-01",
        "2026-12-01T00:00:00Z", plan, tokenBasedBillingEnabled, canUpgradePlan);
  }
}
