// Copyright (c) Microsoft Corporation.
// Licensed under the MIT license.

package com.microsoft.copilot.eclipse.core;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.microsoft.copilot.eclipse.core.utils.PlatformUtils;

class FeatureFlagsTest {

  @Test
  void testMcpContributionPointEnabledByDefaultWhereNoPolicyIsSent() {
    boolean policyPlatform = PlatformUtils.isWindows() || PlatformUtils.isMac();

    assertEquals(!policyPlatform, new FeatureFlags().isMcpContributionPointEnabled());
  }
}
