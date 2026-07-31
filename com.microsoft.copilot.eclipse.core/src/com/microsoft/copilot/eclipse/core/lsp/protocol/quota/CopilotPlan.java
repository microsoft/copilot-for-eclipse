// Copyright (c) Microsoft Corporation.
// Licensed under the MIT license.

package com.microsoft.copilot.eclipse.core.lsp.protocol.quota;

/**
 * Enum representing the different Copilot plans.
 */
public enum CopilotPlan {
  free, individual, individual_pro, individual_max, business, enterprise, access_pay_as_you_go;

  /**
   * Returns whether this plan is managed by an organization.
   *
   * @return {@code true} if this plan is managed by an organization.
   */
  public boolean isOrganizationPlan() {
    return this == business || this == enterprise || this == access_pay_as_you_go;
  }
}
