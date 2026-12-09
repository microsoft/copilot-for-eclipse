// Copyright (c) Microsoft Corporation.
// Licensed under the MIT license.

package com.microsoft.copilot.eclipse.ui.chat;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IFolder;
import org.eclipse.core.resources.IResource;
import org.eclipse.e4.ui.css.swt.CSSSWTConstants;
import org.eclipse.jdt.annotation.Nullable;
import org.eclipse.swt.SWT;
import org.eclipse.swt.accessibility.AccessibleAdapter;
import org.eclipse.swt.accessibility.AccessibleEvent;
import org.eclipse.swt.events.KeyAdapter;
import org.eclipse.swt.events.KeyEvent;
import org.eclipse.swt.events.MouseAdapter;
import org.eclipse.swt.events.MouseEvent;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.layout.RowData;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Label;
import org.eclipse.ui.ISharedImages;
import org.eclipse.ui.model.WorkbenchLabelProvider;

import com.microsoft.copilot.eclipse.core.Constants;
import com.microsoft.copilot.eclipse.core.lsp.protocol.CopilotModel;
import com.microsoft.copilot.eclipse.ui.CopilotImages;
import com.microsoft.copilot.eclipse.ui.CopilotUi;
import com.microsoft.copilot.eclipse.ui.chat.services.ReferencedFileService;
import com.microsoft.copilot.eclipse.ui.i18n.Messages;
import com.microsoft.copilot.eclipse.ui.utils.AccessibilityUtils;
import com.microsoft.copilot.eclipse.ui.utils.UiUtils;

/**
 * A widget that displays two buttons.
 */
public class ReferencedFile extends Composite {
  private Label lblfileIcon;
  protected Label lblFileName;
  protected Label lblClose;
  private Image lblImage;
  private IResource file;
  private boolean isUnSupportedFile = false;

  // make it static to avoid creating multiple instances of the same label provider
  protected static WorkbenchLabelProvider labelProvider = new WorkbenchLabelProvider();

  /**
   * Creates a new TwinButton.
   *
   * @param parent the parent composite.
   * @param file the referenced workspace resource.
   * @param isUnSupportedFile whether the file is unsupported by the current model.
   */
  public ReferencedFile(Composite parent, IResource file, boolean isUnSupportedFile) {
    super(parent, SWT.BORDER);
    this.isUnSupportedFile = isUnSupportedFile;
    GridLayout layout = new GridLayout(3, false);
    layout.marginWidth = 4;
    layout.marginHeight = 2;
    setLayout(layout);

    lblfileIcon = new Label(this, SWT.NONE);
    lblfileIcon.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, false, false));
    lblFileName = new Label(this, SWT.NONE);
    lblFileName.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, true));

    // Register for chat font updates via centralized service
    registerControlForFontUpdates(lblFileName);

    MouseAdapter mouseAdapter = new MouseAdapter() {
      @Override
      public void mouseDown(MouseEvent e) {
        openOrRevealFile();
      }
    };
    lblFileName.addMouseListener(mouseAdapter);
    lblfileIcon.addMouseListener(mouseAdapter);
    this.addMouseListener(mouseAdapter);

    lblClose = new Label(this, SWT.NONE);
    lblClose.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, false, false));
    setCloseClickAction();

    lblImage = CopilotImages.getImage(CopilotImages.IMG_CLOSE);

    setFile(file);
    this.setCursor(getDisplay().getSystemCursor(SWT.CURSOR_HAND));

    // Add keyboard support for Enter activation
    this.addKeyListener(new KeyAdapter() {
      @Override
      public void keyPressed(KeyEvent e) {
        if (e.keyCode == SWT.CR || e.keyCode == SWT.KEYPAD_CR) {
          openOrRevealFile();
        }
      }
    });

    AccessibilityUtils.addFocusBorderToComposite(this);
    addAccessibilityName(this);
  }

  /**
   * Set the mouse click adapter for the close button.
   */
  protected void setCloseClickAction() {
    lblClose.addMouseListener(new MouseAdapter() {
      @Override
      public void mouseDown(MouseEvent e) {
        ReferencedFileService referencedFileService = CopilotUi.getPlugin().getChatServiceManager()
            .getReferencedFileService();
        referencedFileService.removeReferencedFile(file);
      }
    });
  }

  /**
   * Set the icon for the close button.
   */
  protected void setCloseClickBtnIcon(Image image) {
    lblClose.setImage(image);
  }

  public IResource getFile() {
    return file;
  }

  /**
   * Returns whether this file is unsupported by the current model.
   *
   * @return {@code true} if this file is unsupported by the current model; {@code false} otherwise.
   */
  public boolean isFileUnSupported() {
    return isUnSupportedFile;
  }

  /**
   * Set the file for this widget.
   */
  protected void setFile(@Nullable IResource file) {
    this.file = file;
    RowData layoutData = getLayoutData() == null ? new RowData() : (RowData) getLayoutData();

    if (file == null) {
      // Hide the file name label
      layoutData.exclude = true;
      layoutData.width = 0;
      layoutData.height = 0;
      setVisible(false);
    } else {
      lblFileName.setText(file.getName());
      lblClose.setImage(lblImage);

      if (isUnSupportedFile) {
        setupUnsupportedFileDisplay();
      } else {
        setupNormalFileDisplay();
      }

      // Show the file name label
      layoutData.exclude = false;
      layoutData.width = SWT.DEFAULT;
      layoutData.height = SWT.DEFAULT;
      setVisible(true);
    }
    setLayoutData(layoutData);
    ChatView chatView = UiUtils.getView(Constants.CHAT_VIEW_ID, ChatView.class);
    if (chatView != null) {
      // Pass every child whose content setFile()/setupXDisplay() can touch (icon image, file name
      // text/CSS class, close button image) -- not just this composite or a single child. SWT's
      // targeted requestLayout() only flushes cached sizes for the exact controls it's given (plus
      // their ancestor chains up to cmpFileRef and beyond); passing a subset silently leaves the
      // others' cached sizes stale (previously: a clipped icon, and before that a chip that didn't
      // shrink). Since all three are descendants of this composite, their ancestor walk-up already
      // covers this chip's own RowData/visibility change too -- no need to pass `this` separately.
      chatView.requestLayout(lblfileIcon, lblFileName, lblClose);
    }
  }

  /**
   * Returns the accessible name for this referenced file widget.
   */
  protected @Nullable String getAccessibilityName() {
    return file == null ? null : file.getName();
  }

  private void addAccessibilityName(Control control) {
    control.getAccessible().addAccessibleListener(new AccessibleAdapter() {
      @Override
      public void getName(AccessibleEvent event) {
        event.result = getAccessibilityName();
      }
    });
  }

  /**
   * Setup display for unsupported files (e.g., images without vision support).
   */
  private void setupUnsupportedFileDisplay() {
    // Set warning icon
    lblfileIcon.setImage(CopilotImages.getSharedImage(ISharedImages.IMG_OBJS_WARN_TSK));
    // Set tooltip with model name
    CopilotModel activeModel = CopilotUi.getPlugin().getChatServiceManager().getModelService().getActiveModel();
    String tooltipText = activeModel == null ? Messages.chat_referencedFile_noModel_tooltip
        : String.format(Messages.chat_referencedFile_noVision_tooltip, activeModel.getModelName());
    lblfileIcon.setToolTipText(tooltipText);
    lblFileName.setToolTipText(tooltipText);
    lblClose.setToolTipText(tooltipText);
    lblFileName.setData(CSSSWTConstants.CSS_ID_KEY, "not-supported-referenced-file-name");

    lblFileName.addPaintListener(e -> {
      String text = lblFileName.getText();
      Point textSize = e.gc.textExtent(text);

      int y = textSize.y / 2;
      e.gc.setLineWidth(1);
      e.gc.drawLine(0, y, textSize.x, y);
    });
  }

  /**
   * Setup display for normal supported files.
   */
  private void setupNormalFileDisplay() {
    Image image = labelProvider.getImage(file);
    if (image != null) {
      lblfileIcon.setImage(image);
    }
    lblFileName.setData(CSSSWTConstants.CSS_ID_KEY, "normal-referenced-file-name");
  }

  /**
   * Opens the file in an editor or reveals the folder in the explorer.
   */
  private void openOrRevealFile() {
    if (file instanceof IFile) {
      UiUtils.openInEditor((IFile) file);
    } else if (file instanceof IFolder) {
      UiUtils.revealInExplorer(file);
    }
  }

  /**
   * Registers a control for chat font updates via the centralized ChatFontService.
   *
   * @param control the control to register
   */
  protected void registerControlForFontUpdates(org.eclipse.swt.widgets.Control control) {
    var chatServiceManager = CopilotUi.getPlugin().getChatServiceManager();
    if (chatServiceManager != null) {
      chatServiceManager.getChatFontService().registerControl(control);
    }
  }

  /**
   * Dispose the label provider.
   */
  static void disposeLabelProvider() {
    labelProvider.dispose();
  }

}
