// Copyright (c) Microsoft Corporation.
// Licensed under the MIT license.

package com.microsoft.copilot.eclipse.ui.utils;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

import org.apache.commons.lang3.StringUtils;
import org.eclipse.jface.resource.ImageDescriptor;
import org.eclipse.osgi.util.NLS;

import com.microsoft.copilot.eclipse.core.CopilotCore;
import com.microsoft.copilot.eclipse.core.lsp.protocol.quota.CheckQuotaResult;
import com.microsoft.copilot.eclipse.core.lsp.protocol.quota.CopilotPlan;
import com.microsoft.copilot.eclipse.core.lsp.protocol.quota.Quota;
import com.microsoft.copilot.eclipse.ui.CopilotImages;
import com.microsoft.copilot.eclipse.ui.UiConstants;
import com.microsoft.copilot.eclipse.ui.i18n.Messages;

/**
 * Shared helpers used by the Copilot status-bar and menu-bar usage menus.
 */
public final class MenuUtils {

  private static final DateTimeFormatter ALLOWANCE_RESET_DATE_FORMATTER =
      DateTimeFormatter.ofPattern("MMMM d, yyyy");

  private MenuUtils() {
  }

  /**
   * Returns the localized plan label for the given plan, or {@code null} if the plan is unknown.
   *
   * @param plan the Copilot plan to label.
   * @return the localized plan label, or {@code null} if the plan is unknown.
   */
  public static String getPlanLabel(CopilotPlan plan) {
    if (plan == null) {
      return null;
    }
    switch (plan) {
      case free:
        return Messages.menu_quota_plan_free;
      case individual:
        return Messages.menu_quota_plan_individual;
      case individual_pro:
        return Messages.menu_quota_plan_individualPro;
      case individual_max:
        return Messages.menu_quota_plan_individualMax;
      case business:
        return Messages.menu_quota_plan_business;
      case enterprise:
        return Messages.menu_quota_plan_enterprise;
      case access_pay_as_you_go:
        return Messages.menu_quota_plan_access;
      default:
        return null;
    }
  }

  /**
   * Returns the percent-remaining used to pick the usage icon, based on the user's plan.
   *
   * @param quotaStatus the quota status for the current user.
   * @return the percent of quota remaining for icon selection.
   */
  public static double calculatePercentRemaining(CheckQuotaResult quotaStatus) {
    CopilotPlan plan = quotaStatus.copilotPlan();
    Quota premiumQuota = quotaStatus.premiumInteractions();
    if (plan == CopilotPlan.free) {
      Quota completionsQuota = quotaStatus.completions();
      Quota chatQuota = quotaStatus.chat();
      if (completionsQuota == null || chatQuota == null) {
        return 100;
      }
      return Math.min(completionsQuota.percentRemaining(), chatQuota.percentRemaining());
    }
    if (premiumQuota != null) {
      return premiumQuota.percentRemaining();
    }
    return 100;
  }

  /**
   * Returns the image descriptor for the usage row based on the lowest percentRemaining.
   *
   * @param percentRemaining the lowest remaining quota percentage.
   * @return the image descriptor for the matching usage icon.
   */
  public static ImageDescriptor getUsageIcon(double percentRemaining) {
    if (percentRemaining <= 10) {
      return CopilotImages.getImageDescriptor(CopilotImages.IMG_QUOTA_USAGE_RED);
    }
    if (percentRemaining <= 25) {
      return CopilotImages.getImageDescriptor(CopilotImages.IMG_QUOTA_USAGE_YELLOW);
    }
    return CopilotImages.getImageDescriptor(CopilotImages.IMG_QUOTA_USAGE_BLUE);
  }

  /**
   * Returns the shared blank icon descriptor used for indented usage rows.
   *
   * @return the shared blank icon descriptor.
   */
  public static ImageDescriptor getBlankIcon() {
    return CopilotImages.getImageDescriptor(CopilotImages.IMG_BLANK);
  }

  /**
   * True when the plan is managed by an organization.
   *
   * @param plan the Copilot plan of the current user.
   * @return {@code true} when the plan is an organization plan.
   */
  public static boolean isOrgPlan(CopilotPlan plan) {
    return plan != null && plan.isOrganizationPlan();
  }

  /**
   * True when the user is on an organization plan with no monthly premium-interactions limit.
   *
   * @param quotaStatus the quota status for the current user.
   * @return {@code true} when the user's organization plan has unlimited premium interactions.
   */
  public static boolean isOrgUnlimited(CheckQuotaResult quotaStatus) {
    Quota premiumQuota = quotaStatus.premiumInteractions();
    return isOrgPlan(quotaStatus.copilotPlan())
        && premiumQuota != null && premiumQuota.unlimited();
  }

  /**
   * True when the paid-plan premium quota should be displayed. Organization plans with unlimited
   * usage show their dedicated informational message instead of a quota row. Bounded organization
   * plans use the quota and additional-usage status rows but do not receive personal actions.
   *
   * @param quotaStatus the quota status for the current user.
   * @return {@code true} when the premium quota row should be displayed.
   */
  public static boolean hasPremiumQuotaRow(CheckQuotaResult quotaStatus) {
    return quotaStatus.copilotPlan() != CopilotPlan.free
        && !isOrgUnlimited(quotaStatus) && quotaStatus.premiumInteractions() != null;
  }

  /**
   * True when a non-organization user should be offered an overage action for their premium quota.
   *
   * @param quotaStatus the quota status for the current user.
   * @return {@code true} when the overage row should be displayed.
   */
  public static boolean shouldShowOverageRow(CheckQuotaResult quotaStatus) {
    return !isOrgPlan(quotaStatus.copilotPlan()) && hasPremiumQuotaRow(quotaStatus);
  }

  /**
   * True when the "Upgrade Plan" row should be shown for the given plan.
   *
   * <p>{@code canUpgradePlan} is the language server's authoritative signal of whether the user is eligible
   * to upgrade. When supplied (non-{@code null}) it takes precedence over the plan-based default; when
   * {@code null} (older language server that does not yet send this field) we fall back to the previous
   * plan-only heuristic.
   *
   * @param plan the user's Copilot plan
   * @param canUpgradePlan whether the user can upgrade their Copilot plan, or {@code null} when the language
   *     server did not supply this field
   * @return {@code true} when the Upgrade Plan row should be shown.
   */
  public static boolean shouldShowUpgradePlanRow(CopilotPlan plan, Boolean canUpgradePlan) {
    if (canUpgradePlan != null) {
      return canUpgradePlan;
    }
    return plan == CopilotPlan.free || plan == CopilotPlan.individual || plan == CopilotPlan.individual_pro;
  }

  /**
   * True when the plan is a CFI (Copilot for Individuals) plan: individual, individual_pro, or
   * individual_max.
   *
   * @param plan the Copilot plan to test.
   * @return {@code true} when the plan is a Copilot for Individuals plan.
   */
  public static boolean isCfiPlan(CopilotPlan plan) {
    return plan == CopilotPlan.individual || plan == CopilotPlan.individual_pro
        || plan == CopilotPlan.individual_max;
  }

  /**
   * Returns the label for the overage upsell row depending on the current overage state.
   *
   * @param premiumQuota the premium interactions quota to inspect.
   * @return the overage upsell row label.
   */
  public static String getOverageRowLabel(Quota premiumQuota) {
    boolean overageEnabled = premiumQuota != null && premiumQuota.overagePermitted();
    return overageEnabled ? Messages.menu_quota_increaseBudget : Messages.menu_quota_enableAdditionalUsage;
  }

  /**
   * Returns the GitHub billing destination matching the overage action's visible label.
   *
   * @param premiumQuota the premium-interactions quota, or {@code null} if unavailable.
   * @return the GitHub billing URL for the overage action.
   */
  public static String getOverageRowUrl(Quota premiumQuota) {
    boolean overageEnabled = premiumQuota != null && premiumQuota.overagePermitted();
    return overageEnabled ? UiConstants.INCREASE_BUDGET_URL : UiConstants.ENABLE_ADDITIONAL_USAGE_URL;
  }

  /**
   * Returns the label for the "Additional usage" status row shown below the allowance-reset row
   * for paid users when token-based billing is enabled. Renders as
   * {@code "Additional usage enabled"} or {@code "Additional usage not enabled"} depending on
   * {@link Quota#overagePermitted()}.
   *
   * @param premiumQuota the premium interactions quota to inspect.
   * @return the additional usage status row label.
   */
  public static String getAdditionalUsageRowLabel(Quota premiumQuota) {
    boolean overageEnabled = premiumQuota != null && premiumQuota.overagePermitted();
    return Messages.menu_quota_additionalPremiumRequests
        + (overageEnabled ? Messages.menu_quota_enabled : Messages.menu_quota_disabled);
  }

  /**
   * Returns the tooltip for the "Additional usage" status row, or {@code null} when no tooltip
   * applies. Organization plans receive a plan-specific tooltip; other plans currently have no
   * tooltip.
   *
   * @param quotaStatus the quota status for the current user.
   * @return the additional usage row tooltip, or {@code null} when none applies.
   */
  public static String getAdditionalUsageRowTooltip(CheckQuotaResult quotaStatus) {
    if (!isOrgPlan(quotaStatus.copilotPlan())) {
      return null;
    }
    Quota premiumQuota = quotaStatus.premiumInteractions();
    boolean overageEnabled = premiumQuota != null && premiumQuota.overagePermitted();
    return overageEnabled
        ? Messages.menu_quota_additionalUsageOrgEnabledTooltip
        : Messages.menu_quota_additionalUsageOrgNotConfiguredTooltip;
  }

  /**
   * True when the allowance-reset row should be shown. The row is hidden when there is no monthly
   * allowance to reset (premium-interactions quota is unlimited), when no reset date was supplied,
   * or when the supplied reset date cannot be parsed.
   *
   * @param quotaStatus the quota status for the current user.
   * @return {@code true} when the allowance-reset row should be shown.
   */
  public static boolean shouldShowAllowanceResetRow(CheckQuotaResult quotaStatus) {
    Quota premiumQuota = quotaStatus.premiumInteractions();
    if (premiumQuota != null && premiumQuota.unlimited()) {
      return false;
    }
    return parseResetDate(quotaStatus).isPresent();
  }

  /**
   * True when none of the quotas tracked for the user's plan have any usage yet. For free plans this
   * means both the chat and completions quotas are at 0% used; for paid plans this means the premium
   * interactions quota is at 0% used.
   *
   * @param quotaStatus the quota status for the current user.
   * @return {@code true} when none of the tracked quotas have usage.
   */
  public static boolean noUsageYet(CheckQuotaResult quotaStatus) {
    if (quotaStatus.copilotPlan() == CopilotPlan.free) {
      return isUnused(quotaStatus.chat()) && isUnused(quotaStatus.completions());
    }
    return isUnused(quotaStatus.premiumInteractions());
  }

  /**
   * Formats the allowance-reset row label. Returns {@link Messages#menu_quota_noUsageYet} when the
   * user has not consumed any of the tracked quotas yet (see {@link #noUsageYet}); otherwise
   * returns {@code "Resets today"} / {@code "Reset in 1 day on {date}"} / {@code "Reset in {n}
   * days on {date}"} depending on {@code n}. The 0-day case intentionally omits the date since it
   * is implied by "today".
   *
   * <p>Callers <strong>must</strong> gate with {@link #shouldShowAllowanceResetRow}; this method
   * assumes a parseable reset date is present.
   *
   * @param quotaStatus the quota status containing usage and reset date data.
   * @return the formatted allowance-reset row label.
   */
  public static String formatAllowanceReset(CheckQuotaResult quotaStatus) {
    if (noUsageYet(quotaStatus)) {
      return Messages.menu_quota_noUsageYet;
    }
    LocalDate resetDate = parseResetDate(quotaStatus).orElseThrow(
        () -> new IllegalStateException("formatAllowanceReset called without a parseable reset date; "
            + "callers must gate with shouldShowAllowanceResetRow"));
    long days = Math.max(0, ChronoUnit.DAYS.between(LocalDate.now(), resetDate));
    String formattedDate = resetDate.format(ALLOWANCE_RESET_DATE_FORMATTER);
    if (days == 0) {
      return Messages.menu_quota_allowanceReset_today;
    }
    if (days == 1) {
      return NLS.bind(Messages.menu_quota_allowanceReset_singular, formattedDate);
    }
    return NLS.bind(Messages.menu_quota_allowanceReset_plural, days, formattedDate);
  }

  /**
   * Parses the reset date supplied by the language server, preferring {@code resetDateUtc} (an ISO
   * instant resolved against the local time zone) over {@code resetDate} (a local ISO date) since
   * the instant form carries more precision. Returns an empty optional when neither field is
   * parseable.
   */
  private static Optional<LocalDate> parseResetDate(CheckQuotaResult quotaStatus) {
    String utc = quotaStatus.resetDateUtc();
    if (StringUtils.isNotBlank(utc)) {
      try {
        return Optional.of(Instant.parse(utc).atZone(ZoneId.systemDefault()).toLocalDate());
      } catch (DateTimeParseException e) {
        CopilotCore.LOGGER.error("Unparseable quota resetDateUtc: " + utc, e);
      }
    }
    String local = quotaStatus.resetDate();
    if (StringUtils.isNotBlank(local)) {
      try {
        return Optional.of(LocalDate.parse(local));
      } catch (DateTimeParseException e) {
        CopilotCore.LOGGER.error("Unparseable quota resetDate: " + local, e);
      }
    }
    return Optional.empty();
  }

  /**
   * True when the quota has been measured but no allowance has been consumed yet (matches the
   * {@code "0% used"} display threshold in {@code QuotaTextCalculator#getPercentUsed}). Unlimited
   * quotas are treated as "used" so that the no-usage message is not shown when the limit is
   * irrelevant.
   */
  private static boolean isUnused(Quota quota) {
    if (quota == null || quota.unlimited()) {
      return false;
    }
    return (100 - quota.percentRemaining()) < 0.1;
  }
}
