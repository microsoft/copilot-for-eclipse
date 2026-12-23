// Copyright (c) Microsoft Corporation.
// Licensed under the MIT license.

package com.microsoft.copilot.eclipse.ui.chat.confirmation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import java.util.List;

import com.google.gson.Gson;
import org.eclipse.jface.preference.IPreferenceStore;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import com.microsoft.copilot.eclipse.core.Constants;
import com.microsoft.copilot.eclipse.core.CopilotCore;
import com.microsoft.copilot.eclipse.core.FeatureFlags;

class ConfirmationServiceTests {

  private static final String SERVER = "myServer";

  @Test
  void getMcpSamplingConfig_autoApprovalEnabled_reportsPersistedApproval() {
    assertTrue(readAlwaysAllow(true));
  }

  @Test
  void getMcpSamplingConfig_autoApprovalDisabledByPolicy_ignoresPersistedApproval() {
    assertFalse(readAlwaysAllow(false));
  }

  private boolean readAlwaysAllow(boolean autoApprovalEnabled) {
    IPreferenceStore store = mock(IPreferenceStore.class);
    when(store.getString(Constants.AUTO_APPROVE_MCP_SAMPLING_SERVERS))
        .thenReturn(new Gson().toJson(List.of(SERVER)));
    FeatureFlags flags = mock(FeatureFlags.class);
    when(flags.isAutoApprovalEnabled()).thenReturn(autoApprovalEnabled);
    CopilotCore core = mock(CopilotCore.class);
    when(core.getFeatureFlags()).thenReturn(flags);

    try (MockedStatic<CopilotCore> coreStatic = mockStatic(CopilotCore.class)) {
      coreStatic.when(CopilotCore::getPlugin).thenReturn(core);
      return new ConfirmationService(store, null).getMcpSamplingConfig(SERVER).alwaysAllow();
    }
  }
}
