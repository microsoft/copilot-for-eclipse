// Copyright (c) Microsoft Corporation.
// Licensed under the MIT license.

package com.microsoft.copilot.eclipse.ui.preferences;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.function.BiConsumer;

import org.apache.commons.lang3.StringUtils;
import org.eclipse.jface.dialogs.IDialogConstants;
import org.eclipse.jface.dialogs.TrayDialog;
import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Text;

/**
 * Dialog for configuring the base URL and optional API key of an OpenAI-compatible server.
 */
public class AddOpenAiCompatibleEndpointDialog extends TrayDialog {

  private static final int CONTAINER_WIDTH = 450;

  private final String baseUrl;
  private final String apiKey;
  private final boolean editMode;
  private final BiConsumer<String, String> onSave;
  private Text baseUrlText;
  private Text apiKeyText;
  private Button okButton;

  /**
   * Creates the dialog.
   *
   * @param baseUrl existing base URL, or {@code null} for a new endpoint
   * @param apiKey  existing API key, or {@code null}
   * @param onSave  receives the base URL and the possibly empty API key
   */
  public AddOpenAiCompatibleEndpointDialog(Shell parentShell, String baseUrl, String apiKey,
      BiConsumer<String, String> onSave) {
    super(parentShell);
    this.editMode = StringUtils.isNotBlank(baseUrl);
    this.baseUrl = StringUtils.defaultString(baseUrl);
    this.apiKey = StringUtils.defaultString(apiKey);
    this.onSave = onSave;
    setShellStyle(getShellStyle() | SWT.RESIZE);
  }

  @Override
  protected void configureShell(Shell newShell) {
    super.configureShell(newShell);
    newShell.setText(editMode ? Messages.preferences_page_byok_openaiCompatible_dialog_title
        : Messages.preferences_page_byok_openaiCompatible_create_dialog_title);
  }

  @Override
  protected Control createDialogArea(Composite parent) {
    Composite container = (Composite) super.createDialogArea(parent);
    GridLayout layout = new GridLayout(2, false);
    layout.marginWidth = 10;
    layout.marginHeight = 10;
    container.setLayout(layout);
    GridData containerData = new GridData(SWT.FILL, SWT.FILL, true, true);
    containerData.widthHint = CONTAINER_WIDTH;
    container.setLayoutData(containerData);

    new Label(container, SWT.NONE).setText(Messages.preferences_page_byok_openaiCompatible_baseUrl);
    baseUrlText = new Text(container, SWT.BORDER);
    baseUrlText.setText(baseUrl);
    baseUrlText.setMessage("http://localhost:8000/v1");
    baseUrlText.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    baseUrlText.addModifyListener(event -> updateOkButton());

    new Label(container, SWT.NONE).setText(Messages.preferences_page_byok_openaiCompatible_apiKey);
    apiKeyText = new Text(container, SWT.BORDER | SWT.PASSWORD);
    apiKeyText.setText(apiKey);
    apiKeyText.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

    Label hint = new Label(container, SWT.WRAP);
    hint.setText(Messages.preferences_page_byok_openaiCompatible_hint);
    GridData hintData = new GridData(SWT.FILL, SWT.TOP, true, false, 2, 1);
    hintData.widthHint = CONTAINER_WIDTH;
    hint.setLayoutData(hintData);
    return container;
  }

  @Override
  protected void createButtonsForButtonBar(Composite parent) {
    okButton = createButton(parent, IDialogConstants.OK_ID, IDialogConstants.OK_LABEL, true);
    createButton(parent, IDialogConstants.CANCEL_ID, IDialogConstants.CANCEL_LABEL, false);
    updateOkButton();
  }

  @Override
  protected void okPressed() {
    String newBaseUrl = baseUrlText.getText().trim();
    if (!isValidUrl(newBaseUrl)) {
      baseUrlText.setFocus();
      return;
    }
    onSave.accept(newBaseUrl, apiKeyText.getText().trim());
    super.okPressed();
  }

  private void updateOkButton() {
    if (okButton != null && !okButton.isDisposed()) {
      okButton.setEnabled(isValidUrl(baseUrlText.getText().trim()));
    }
  }

  private static boolean isValidUrl(String value) {
    try {
      URI uri = new URI(value);
      return ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
          && StringUtils.isNotBlank(uri.getHost());
    } catch (URISyntaxException e) {
      return false;
    }
  }
}
