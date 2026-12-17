// Copyright (c) Microsoft Corporation.
// Licensed under the MIT license.

package com.microsoft.copilot.eclipse.ui.handlers;

import org.eclipse.core.commands.ExecutionEvent;
import org.eclipse.core.commands.ExecutionException;
import org.eclipse.core.runtime.Platform;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.ui.handlers.HandlerUtil;
import org.osgi.framework.Bundle;

import com.microsoft.copilot.eclipse.ui.i18n.Messages;

/**
 * Handler for generating commit messages. It must not reference EGit or JGit types, because the workbench
 * instantiates it to check enablement even when those optional bundles are missing.
 */
public class GenerateCommitMessageHandler extends CopilotHandler {

  @Override
  public Object execute(ExecutionEvent event) throws ExecutionException {
    if (!checkRequiredBundles()) {
      return null;
    }
    GitCommitMessageGenerator.generate(HandlerUtil.getActivePart(event));
    return null;
  }

  private boolean checkRequiredBundles() {
    Bundle egitCoreBundle = Platform.getBundle("org.eclipse.egit.core");
    Bundle egitUiBundle = Platform.getBundle("org.eclipse.egit.ui");

    if (egitCoreBundle != null && egitUiBundle != null) {
      return true;
    }

    Shell shell = Display.getDefault().getActiveShell();
    MessageDialog.openWarning(shell, Messages.generateCommitMessage_requiredBundlesMissing_title,
        Messages.generateCommitMessage_requiredBundlesMissing_message);

    return false;
  }

}
