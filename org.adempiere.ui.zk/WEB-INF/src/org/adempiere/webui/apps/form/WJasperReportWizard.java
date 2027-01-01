/***********************************************************************
 * This file is part of iDempiere ERP Open Source                      *
 * http://www.idempiere.org                                            *
 *                                                                     *
 * Copyright (C) Contributors                                          *
 *                                                                     *
 * This program is free software; you can redistribute it and/or       *
 * modify it under the terms of the GNU General Public License         *
 * as published by the Free Software Foundation; either version 2      *
 * of the License, or (at your option) any later version.              *
 *                                                                     *
 * This program is distributed in the hope that it will be useful,     *
 * but WITHOUT ANY WARRANTY; without even the implied warranty of      *
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the        *
 * GNU General Public License for more details.                        *
 *                                                                     *
 * You should have received a copy of the GNU General Public License   *
 * along with this program; if not, write to the Free Software         *
 * Foundation, Inc., 51 Franklin Street, Fifth Floor, Boston,          *
 * MA 02110-1301, USA.                                                 *
 *                                                                     *
 * Contributors:                                                       *
 * - Heng Sin Low                                                      *
 **********************************************************************/
package org.adempiere.webui.apps.form;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.function.Consumer;

import org.adempiere.report.jasper.JasperReportHelper;
import org.adempiere.report.jasper.JasperReportHelper.ExtractedParameter;
import org.adempiere.report.jasper.JasperReportHelper.StagedFile;
import org.adempiere.report.jasper.JasperReportHelper.SyncResult;
import org.adempiere.report.jasper.JasperReportHelper.VerificationResult;
import org.adempiere.webui.AdempiereWebUI;
import org.adempiere.webui.apps.AEnv;
import org.adempiere.webui.component.Button;
import org.adempiere.webui.component.Checkbox;
import org.adempiere.webui.component.Combobox;
import org.adempiere.webui.component.Grid;
import org.adempiere.webui.component.Label;
import org.adempiere.webui.component.Listbox;
import org.adempiere.webui.component.Row;
import org.adempiere.webui.component.Rows;
import org.adempiere.webui.component.Textbox;
import org.adempiere.webui.jasper.WJasperReportParamPanel;
import org.adempiere.webui.panel.ADForm;
import org.adempiere.webui.window.Dialog;
import org.compiere.model.MEntityType;
import org.compiere.model.MMenu;
import org.compiere.model.MProcess;
import org.compiere.model.MQuery;
import org.compiere.model.MTable;
import org.compiere.model.MTree_NodeMM;
import org.compiere.model.Query;
import org.compiere.print.MPrintFormat;
import org.compiere.util.DB;
import org.compiere.util.Env;
import org.compiere.util.JasperReportPathValidator;
import org.compiere.util.JasperReportPathValidator.ParsedEntry;
import org.compiere.util.JasperReportPathValidator.SourceType;
import org.compiere.util.JasperReportPathValidator.ValidationResult;
import org.compiere.util.Msg;
import org.compiere.util.Trx;
import org.compiere.util.Util;
import org.zkoss.util.media.Media;
import org.zkoss.zk.ui.event.Events;
import org.zkoss.zk.ui.event.UploadEvent;
import org.zkoss.zul.Borderlayout;
import org.zkoss.zul.Center;
import org.zkoss.zul.Comboitem;
import org.zkoss.zul.Div;
import org.zkoss.zul.Hlayout;
import org.zkoss.zul.Html;
import org.zkoss.zul.Listitem;
import org.zkoss.zul.North;
import org.zkoss.zul.Radio;
import org.zkoss.zul.Radiogroup;
import org.zkoss.zul.Separator;
import org.zkoss.zul.South;
import org.zkoss.zul.Vlayout;

/**
 * Multi-step guided wizard for creating or reconfiguring a Jasper Report {@link MProcess} end-to-end:
 * <ol>
 *   <li>Report source selection, staged file upload, and test compilation</li>
 *   <li>Process metadata definition</li>
 *   <li>Parameter inspection and {@code AD_Process_Para} customization</li>
 *   <li>Optional {@code AD_Menu} placement and System {@code AD_PrintFormat} creation/linking</li>
 *   <li>Summary review and atomic transactional save</li>
 * </ol>
 */
public class WJasperReportWizard extends ADForm {

	private static final long serialVersionUID = 1L;
	private static final int TOTAL_STEPS = 5;

	private int existingProcessId;
	private Consumer<Integer> onSavedCallback;
	private MProcess existingProcess;
	private boolean initialized = false;

	private int currentStep = 0;
	private final List<Div> stepPanels = new ArrayList<>();
	private final List<Label> stepIndicators = new ArrayList<>();

	private Button btnBack;
	private Button btnNext;
	private Button btnFinish;
	private Button btnCancel;

	// Step 1: Source & Upload
	private Combobox cmbSourceType;
	private Row rowBundle;
	private Combobox cmbBundle;
	private Checkbox chkOnlyReportBundles;
	private Row rowPicker;
	private Label lblPicker;
	private Combobox cmbPicker;
	private Row rowUpload;
	private Listbox lstStagedFiles;
	private final List<StagedFile> stagedFiles = new ArrayList<>();
	private Textbox txtReportPath;
	private Button btnInsertLocalHttp;
	private Div step1StatusBox;
	private VerificationResult verificationResult;

	// Step 2: Process Definition
	private Textbox txtValue;
	private Textbox txtName;
	private Textbox txtDescription;
	private Textbox txtHelp;
	private Combobox cmbAccessLevel;
	private Combobox cmbEntityType;
	private Combobox cmbShowHelp;
	private Checkbox chkDirectPrint;
	private Textbox txtFileNamePattern;
	private Textbox txtClassname;
	private boolean step2AutoFilled = false;

	// Step 3: Parameters
	private WJasperReportParamPanel paramPanel;

	// Step 4: Menu & Print Format
	private Checkbox chkCreateMenu;
	private Div divMenuOptions;
	private Textbox txtMenuName;
	private Combobox cmbParentMenu;

	private Checkbox chkConfigurePrintFormat;
	private Div divPrintFormatOptions;
	private Radiogroup rgPrintFormatMode;
	private Radio radLinkPrintFormat;
	private Radio radCreatePrintFormat;
	private Row rowExistingPrintFormat;
	private Combobox cmbExistingPrintFormat;
	private Row rowNewPrintFormatTable;
	private Combobox cmbPrintFormatTable;
	private Row rowNewPrintFormatName;
	private Textbox txtNewPrintFormatName;
	private Checkbox chkPrintFormatIsForm;

	// Step 5: Review
	private Html htmlReviewSummary;

	/**
	 * Default constructor invoked by {@code DefaultFormFactory} when opened from Menu.
	 */
	public WJasperReportWizard() {
		super();
	}

	/**
	 * Constructor invoked from the Report &amp; Process toolbar action.
	 * @param existingProcessId existing AD_Process_ID to reconfigure (0 for new)
	 * @param onSavedCallback optional callback invoked with saved AD_Process_ID
	 */
	public WJasperReportWizard(int existingProcessId, Consumer<Integer> onSavedCallback) {
		super();
		this.existingProcessId = existingProcessId;
		this.onSavedCallback = onSavedCallback;
		initForm();
	}

	@Override
	protected void initForm() {
		if (initialized)
			return;
		initialized = true;

		setTitle(JasperReportHelper.getMessage(Env.getCtx(), "JasperReportWizardTitle",
				"Jasper Report Configuration Wizard"));
		setWidth("100%");
		setHeight("100%");

		Borderlayout layout = new Borderlayout();
		layout.setWidth("100%");
		layout.setHeight("100%");
		appendChild(layout);

		// North: Step header bar
		North north = new North();
		north.setBorder("none");
		Hlayout stepBar = new Hlayout();
		stepBar.setSpacing("12px");
		stepBar.setStyle("padding: 10px 14px; background: #f8f9fa; border-bottom: 1px solid #ddd;");
		String[] stepTitles = {
				"1. Report Source",
				"2. Process Details",
				"3. Parameters",
				"4. Menu & Print Format",
				"5. Review & Finish"
		};
		for (String title : stepTitles) {
			Label lbl = new Label(title);
			stepIndicators.add(lbl);
			stepBar.appendChild(lbl);
		}
		north.appendChild(stepBar);
		layout.appendChild(north);

		// Center: Step container
		Center center = new Center();
		center.setBorder("none");
		center.setAutoscroll(true);
		Div contentHost = new Div();
		contentHost.setWidth("100%");
		contentHost.setStyle("padding: 12px 16px;");
		center.appendChild(contentHost);
		layout.appendChild(center);

		stepPanels.add(buildStep1Source());
		stepPanels.add(buildStep2Process());
		stepPanels.add(buildStep3Parameters());
		stepPanels.add(buildStep4Integration());
		stepPanels.add(buildStep5Review());
		for (Div panel : stepPanels) {
			panel.setWidth("100%");
			panel.setVisible(false);
			contentHost.appendChild(panel);
		}

		// South: Navigation buttons
		South south = new South();
		south.setBorder("none");
		Hlayout navBar = new Hlayout();
		navBar.setWidth("100%");
		navBar.setSpacing("8px");
		navBar.setStyle("padding: 10px 14px; background: #f8f9fa; border-top: 1px solid #ddd; display: flex; justify-content: flex-end;");

		btnBack = new Button("Back");
		btnBack.addEventListener(Events.ON_CLICK, e -> goToStep(currentStep - 1));

		btnNext = new Button("Next");
		btnNext.addEventListener(Events.ON_CLICK, e -> onNextStep());

		btnFinish = new Button("Finish");
		btnFinish.addEventListener(Events.ON_CLICK, e -> onFinish());

		btnCancel = new Button(Msg.getMsg(Env.getCtx(), "Cancel"));
		btnCancel.addEventListener(Events.ON_CLICK, e -> onCancel());

		navBar.appendChild(btnBack);
		navBar.appendChild(btnNext);
		navBar.appendChild(btnFinish);
		navBar.appendChild(btnCancel);
		south.appendChild(navBar);
		layout.appendChild(south);

		updateSourceTypeUI();
		if (existingProcessId > 0) {
			loadExistingProcess(existingProcessId);
		}
		goToStep(0);
	}

	private Div buildStep1Source() {
		Div panel = new Div();
		Vlayout box = new Vlayout();
		box.setWidth("100%");
		box.setSpacing("8px");
		panel.appendChild(box);

		Label intro = new Label("Select where your Jasper Report (.jrxml or .jasper) is stored, upload files if using Attachments, and click Test & Inspect.");
		intro.setStyle("color: #555;");
		box.appendChild(intro);

		Grid grid = new Grid();
		grid.setWidth("100%");
		Rows rows = new Rows();
		grid.appendChild(rows);

		Row rowType = new Row();
		rowType.appendChild(new Label("Source Type"));
		cmbSourceType = new Combobox();
		cmbSourceType.setReadonly(true);
		cmbSourceType.setHflex("1");
		addComboOption(cmbSourceType, SourceType.ATTACHMENT, "Process Attachment (attachment:) - Recommended");
		addComboOption(cmbSourceType, SourceType.BUNDLE, "OSGi Bundle (bundle:)");
		addComboOption(cmbSourceType, SourceType.RESOURCE, "Classpath Resource (resource:)");
		addComboOption(cmbSourceType, SourceType.RELATIVE_PATH, "Report Home (REPORT_HOME relative)");
		addComboOption(cmbSourceType, SourceType.FILE_URI, "File URI (file:/)");
		addComboOption(cmbSourceType, SourceType.ABSOLUTE_PATH, "Server Absolute Path (/...)");
		addComboOption(cmbSourceType, SourceType.HTTP_URL, "Web URL (http:// or https://)");
		cmbSourceType.setSelectedIndex(0);
		cmbSourceType.addEventListener(Events.ON_SELECT, e -> updateSourceTypeUI());
		rowType.appendChild(cmbSourceType);
		rows.appendChild(rowType);

		rowBundle = new Row();
		rowBundle.appendChild(new Label("OSGi Bundle"));
		Hlayout bundleBox = new Hlayout();
		bundleBox.setHflex("1");
		bundleBox.setSpacing("6px");
		bundleBox.setValign("middle");
		cmbBundle = new Combobox();
		cmbBundle.setHflex("1");
		cmbBundle.setAutocomplete(true);
		cmbBundle.setPlaceholder("Optional bundle symbolic name");
		cmbBundle.addEventListener(Events.ON_SELECT, e -> populateBundleReports());
		cmbBundle.addEventListener(Events.ON_CHANGE, e -> populateBundleReports());
		chkOnlyReportBundles = new Checkbox("Only bundles with reports");
		chkOnlyReportBundles.setChecked(true);
		chkOnlyReportBundles.addEventListener(Events.ON_CHECK, e -> populateBundles());
		bundleBox.appendChild(cmbBundle);
		bundleBox.appendChild(chkOnlyReportBundles);
		rowBundle.appendChild(bundleBox);
		rows.appendChild(rowBundle);

		rowUpload = new Row();
		rowUpload.appendChild(new Label("Upload Report & Resources"));
		Vlayout uploadVbox = new Vlayout();
		uploadVbox.setHflex("1");
		uploadVbox.setSpacing("6px");
		Hlayout uploadBtns = new Hlayout();
		uploadBtns.setSpacing("8px");
		uploadBtns.setValign("middle");
		Button btnUpload = new Button("Upload .jrxml / .jasper / Subreports / .properties...");
		btnUpload.setUpload(AdempiereWebUI.getUploadSetting() + ",multiple=true");
		btnUpload.addEventListener(Events.ON_UPLOAD, this::onUploadStagedFiles);
		Button btnRemoveStaged = new Button("Remove Selected");
		btnRemoveStaged.addEventListener(Events.ON_CLICK, e -> {
			int idx = lstStagedFiles.getSelectedIndex();
			if (idx >= 0 && idx < stagedFiles.size()) {
				stagedFiles.remove(idx);
				refreshStagedFilesList();
			}
		});
		uploadBtns.appendChild(btnUpload);
		uploadBtns.appendChild(btnRemoveStaged);
		uploadVbox.appendChild(uploadBtns);

		lstStagedFiles = new Listbox();
		lstStagedFiles.setRows(3);
		lstStagedFiles.setHflex("1");
		lstStagedFiles.addEventListener(Events.ON_SELECT, e -> {
			int idx = lstStagedFiles.getSelectedIndex();
			if (idx >= 0 && idx < stagedFiles.size()) {
				String fname = stagedFiles.get(idx).getFileName();
				if (JasperReportPathValidator.hasSupportedExtension(fname)) {
					txtReportPath.setValue(fname);
				}
			}
		});
		uploadVbox.appendChild(lstStagedFiles);
		rowUpload.appendChild(uploadVbox);
		rows.appendChild(rowUpload);

		rowPicker = new Row();
		lblPicker = new Label("Available Reports");
		rowPicker.appendChild(lblPicker);
		cmbPicker = new Combobox();
		cmbPicker.setHflex("1");
		cmbPicker.setAutocomplete(true);
		cmbPicker.addEventListener(Events.ON_SELECT, e -> {
			if (cmbPicker.getSelectedItem() != null) {
				txtReportPath.setValue(cmbPicker.getSelectedItem().getLabel());
			}
		});
		rowPicker.appendChild(cmbPicker);
		rows.appendChild(rowPicker);

		Row rowPath = new Row();
		rowPath.appendChild(new Label("Primary Report Path"));
		Hlayout pathBox = new Hlayout();
		pathBox.setHflex("1");
		pathBox.setSpacing("6px");
		txtReportPath = new Textbox();
		txtReportPath.setHflex("1");
		txtReportPath.setPlaceholder("MyReport.jrxml");
		btnInsertLocalHttp = new Button("Insert @#LocalHttpAddr@");
		btnInsertLocalHttp.addEventListener(Events.ON_CLICK, e -> {
			String cur = txtReportPath.getValue() != null ? txtReportPath.getValue().trim() : "";
			if (!cur.startsWith(JasperReportPathValidator.LOCAL_HTTP_ADDR_TOKEN)) {
				txtReportPath.setValue(JasperReportPathValidator.LOCAL_HTTP_ADDR_TOKEN + (cur.startsWith("/") ? cur : "/" + cur));
			}
		});
		pathBox.appendChild(txtReportPath);
		pathBox.appendChild(btnInsertLocalHttp);
		rowPath.appendChild(pathBox);
		rows.appendChild(rowPath);

		box.appendChild(grid);

		Button btnTest = new Button("Test & Inspect Report");
		btnTest.addEventListener(Events.ON_CLICK, e -> runStep1Verification(true));
		box.appendChild(btnTest);

		step1StatusBox = new Div();
		step1StatusBox.setVisible(false);
		step1StatusBox.setWidth("100%");
		box.appendChild(step1StatusBox);

		return panel;
	}

	private Div buildStep2Process() {
		Div panel = new Div();
		Grid grid = new Grid();
		grid.setWidth("100%");
		Rows rows = new Rows();
		grid.appendChild(rows);

		txtValue = new Textbox();
		txtValue.setHflex("1");
		addFormRow(rows, Msg.translate(Env.getCtx(), "Value") + " *", txtValue);

		txtName = new Textbox();
		txtName.setHflex("1");
		addFormRow(rows, Msg.translate(Env.getCtx(), "Name") + " *", txtName);

		txtDescription = new Textbox();
		txtDescription.setHflex("1");
		addFormRow(rows, Msg.translate(Env.getCtx(), "Description"), txtDescription);

		txtHelp = new Textbox();
		txtHelp.setHflex("1");
		txtHelp.setMultiline(true);
		txtHelp.setRows(3);
		addFormRow(rows, Msg.translate(Env.getCtx(), "Help"), txtHelp);

		cmbAccessLevel = new Combobox();
		cmbAccessLevel.setReadonly(true);
		cmbAccessLevel.setHflex("1");
		addComboOption(cmbAccessLevel, MProcess.ACCESSLEVEL_All, "All (System + Client + Org)");
		addComboOption(cmbAccessLevel, MProcess.ACCESSLEVEL_ClientPlusOrganization, "Client + Organization");
		addComboOption(cmbAccessLevel, MProcess.ACCESSLEVEL_ClientOnly, "Client Only");
		addComboOption(cmbAccessLevel, MProcess.ACCESSLEVEL_Organization, "Organization");
		addComboOption(cmbAccessLevel, MProcess.ACCESSLEVEL_SystemOnly, "System Only");
		addComboOption(cmbAccessLevel, MProcess.ACCESSLEVEL_SystemPlusClient, "System + Client");
		cmbAccessLevel.setSelectedIndex(0);
		addFormRow(rows, Msg.translate(Env.getCtx(), "AccessLevel"), cmbAccessLevel);

		cmbEntityType = new Combobox();
		cmbEntityType.setReadonly(true);
		cmbEntityType.setHflex("1");
		populateEntityTypes();
		addFormRow(rows, Msg.translate(Env.getCtx(), "EntityType"), cmbEntityType);

		cmbShowHelp = new Combobox();
		cmbShowHelp.setReadonly(true);
		cmbShowHelp.setHflex("1");
		addComboOption(cmbShowHelp, MProcess.SHOWHELP_ShowHelp, "Show Help");
		addComboOption(cmbShowHelp, MProcess.SHOWHELP_DonTShowHelp, "Don't Show Help");
		addComboOption(cmbShowHelp, MProcess.SHOWHELP_AskUserForFutureUse, "Ask User");
		addComboOption(cmbShowHelp, MProcess.SHOWHELP_RunSilently_TakeDefaults, "Run Silently (Take Defaults)");
		cmbShowHelp.setSelectedIndex(0);
		addFormRow(rows, Msg.translate(Env.getCtx(), "ShowHelp"), cmbShowHelp);

		chkDirectPrint = new Checkbox(Msg.translate(Env.getCtx(), "IsDirectPrint"));
		addFormRow(rows, "", chkDirectPrint);

		txtFileNamePattern = new Textbox();
		txtFileNamePattern.setHflex("1");
		txtFileNamePattern.setPlaceholder("Optional export filename pattern, e.g. Invoice_@DocumentNo@");
		addFormRow(rows, Msg.translate(Env.getCtx(), "FileNamePattern"), txtFileNamePattern);

		txtClassname = new Textbox();
		txtClassname.setHflex("1");
		txtClassname.setPlaceholder("Leave blank unless running a custom pre-report Java process");
		addFormRow(rows, Msg.translate(Env.getCtx(), "Classname") + " (Optional)", txtClassname);

		panel.appendChild(grid);
		return panel;
	}

	private Div buildStep3Parameters() {
		Div panel = new Div();
		Vlayout box = new Vlayout();
		box.setWidth("100%");
		box.setSpacing("8px");
		Label lbl = new Label("Review the parameters extracted from your Jasper Report. Built-in iDempiere/Jasper parameters are automatically excluded and Param1/Param2 pairs are combined into range parameters.");
		lbl.setStyle("color: #555;");
		box.appendChild(lbl);

		paramPanel = new WJasperReportParamPanel();
		box.appendChild(paramPanel);
		panel.appendChild(box);
		return panel;
	}

	private Div buildStep4Integration() {
		Div panel = new Div();
		Vlayout box = new Vlayout();
		box.setWidth("100%");
		box.setSpacing("12px");
		panel.appendChild(box);

		// Menu Integration
		chkCreateMenu = new Checkbox("Create Menu Entry (Report action)");
		chkCreateMenu.setChecked(existingProcessId <= 0);
		chkCreateMenu.addEventListener(Events.ON_CHECK, e -> divMenuOptions.setVisible(chkCreateMenu.isChecked()));
		box.appendChild(chkCreateMenu);

		divMenuOptions = new Div();
		divMenuOptions.setVisible(chkCreateMenu.isChecked());
		Grid menuGrid = new Grid();
		menuGrid.setWidth("100%");
		Rows menuRows = new Rows();
		menuGrid.appendChild(menuRows);

		txtMenuName = new Textbox();
		txtMenuName.setHflex("1");
		addFormRow(menuRows, "Menu Name", txtMenuName);

		cmbParentMenu = new Combobox();
		cmbParentMenu.setHflex("1");
		cmbParentMenu.setAutocomplete(true);
		cmbParentMenu.setPlaceholder("Select parent summary menu folder (optional)...");
		populateSummaryMenus();
		addFormRow(menuRows, "Parent Menu Folder", cmbParentMenu);

		divMenuOptions.appendChild(menuGrid);
		box.appendChild(divMenuOptions);

		box.appendChild(new Separator());

		// Print Format Integration (System-level AD_Client_ID=0)
		chkConfigurePrintFormat = new Checkbox("Configure System Print Format (JasperProcess_ID)");
		chkConfigurePrintFormat.setChecked(false);
		chkConfigurePrintFormat.addEventListener(Events.ON_CHECK, e -> divPrintFormatOptions.setVisible(chkConfigurePrintFormat.isChecked()));
		box.appendChild(chkConfigurePrintFormat);

		divPrintFormatOptions = new Div();
		divPrintFormatOptions.setVisible(false);
		Vlayout pfVbox = new Vlayout();
		pfVbox.setWidth("100%");
		pfVbox.setSpacing("6px");

		rgPrintFormatMode = new Radiogroup();
		Hlayout radioRow = new Hlayout();
		radioRow.setSpacing("16px");
		radLinkPrintFormat = new Radio("Link to Existing System Print Format");
		radLinkPrintFormat.setSelected(true);
		radCreatePrintFormat = new Radio("Create New System Print Format");
		radioRow.appendChild(radLinkPrintFormat);
		radioRow.appendChild(radCreatePrintFormat);
		rgPrintFormatMode.appendChild(radioRow);
		rgPrintFormatMode.addEventListener(Events.ON_CHECK, e -> updatePrintFormatModeUI());
		pfVbox.appendChild(rgPrintFormatMode);

		Grid pfGrid = new Grid();
		pfGrid.setWidth("100%");
		Rows pfRows = new Rows();
		pfGrid.appendChild(pfRows);

		rowExistingPrintFormat = new Row();
		rowExistingPrintFormat.appendChild(new Label("System Print Format"));
		cmbExistingPrintFormat = new Combobox();
		cmbExistingPrintFormat.setHflex("1");
		cmbExistingPrintFormat.setAutocomplete(true);
		populateSystemPrintFormats();
		rowExistingPrintFormat.appendChild(cmbExistingPrintFormat);
		pfRows.appendChild(rowExistingPrintFormat);

		rowNewPrintFormatTable = new Row();
		rowNewPrintFormatTable.appendChild(new Label("Table (AD_Table)"));
		cmbPrintFormatTable = new Combobox();
		cmbPrintFormatTable.setHflex("1");
		cmbPrintFormatTable.setAutocomplete(true);
		populateTables();
		rowNewPrintFormatTable.appendChild(cmbPrintFormatTable);
		pfRows.appendChild(rowNewPrintFormatTable);

		rowNewPrintFormatName = new Row();
		rowNewPrintFormatName.appendChild(new Label("Print Format Name"));
		Hlayout pfNameBox = new Hlayout();
		pfNameBox.setHflex("1");
		pfNameBox.setSpacing("8px");
		pfNameBox.setValign("middle");
		txtNewPrintFormatName = new Textbox();
		txtNewPrintFormatName.setHflex("1");
		chkPrintFormatIsForm = new Checkbox("Form (Document)");
		chkPrintFormatIsForm.setChecked(true);
		pfNameBox.appendChild(txtNewPrintFormatName);
		pfNameBox.appendChild(chkPrintFormatIsForm);
		rowNewPrintFormatName.appendChild(pfNameBox);
		pfRows.appendChild(rowNewPrintFormatName);

		pfVbox.appendChild(pfGrid);
		divPrintFormatOptions.appendChild(pfVbox);
		box.appendChild(divPrintFormatOptions);

		updatePrintFormatModeUI();
		return panel;
	}

	private Div buildStep5Review() {
		Div panel = new Div();
		htmlReviewSummary = new Html();
		panel.appendChild(htmlReviewSummary);
		return panel;
	}

	private void addFormRow(Rows rows, String labelText, org.zkoss.zk.ui.Component field) {
		Row row = new Row();
		row.appendChild(new Label(labelText));
		row.appendChild(field);
		rows.appendChild(row);
	}

	private <T> void addComboOption(Combobox cmb, T value, String label) {
		Comboitem item = cmb.appendItem(label);
		item.setValue(value);
	}

	private void loadExistingProcess(int processId) {
		existingProcess = new MProcess(Env.getCtx(), processId, null);
		if (existingProcess.getAD_Process_ID() <= 0) {
			existingProcess = null;
			return;
		}
		List<ParsedEntry> entries = JasperReportPathValidator.parseBestEffort(existingProcess.getJasperReport());
		if (!entries.isEmpty()) {
			ParsedEntry first = entries.get(0);
			selectComboByValue(cmbSourceType, first.getSourceType());
			updateSourceTypeUI();
			if (first.getBundleSymbolicName() != null)
				cmbBundle.setValue(first.getBundleSymbolicName());
			txtReportPath.setValue(first.getPath() != null ? first.getPath() : "");
		}
		txtValue.setValue(existingProcess.getValue() != null ? existingProcess.getValue() : "");
		txtName.setValue(existingProcess.getName() != null ? existingProcess.getName() : "");
		txtDescription.setValue(existingProcess.getDescription() != null ? existingProcess.getDescription() : "");
		txtHelp.setValue(existingProcess.getHelp() != null ? existingProcess.getHelp() : "");
		selectComboByValue(cmbAccessLevel, existingProcess.getAccessLevel());
		selectComboByValue(cmbEntityType, existingProcess.getEntityType());
		selectComboByValue(cmbShowHelp, existingProcess.getShowHelp());
		chkDirectPrint.setChecked(existingProcess.isDirectPrint());
		txtFileNamePattern.setValue(existingProcess.getFileNamePattern() != null ? existingProcess.getFileNamePattern() : "");
		txtClassname.setValue(existingProcess.getClassname() != null ? existingProcess.getClassname() : "");
		step2AutoFilled = true;
		chkCreateMenu.setChecked(false);
		divMenuOptions.setVisible(false);
	}

	private void selectComboByValue(Combobox cmb, Object value) {
		if (value == null)
			return;
		for (Comboitem item : cmb.getItems()) {
			if (value.equals(item.getValue())) {
				cmb.setSelectedItem(item);
				return;
			}
		}
	}

	private void updateSourceTypeUI() {
		SourceType type = getSelectedSourceType();
		boolean isBundle = (type == SourceType.BUNDLE || type == SourceType.RESOURCE);
		boolean isAttachment = (type == SourceType.ATTACHMENT);
		boolean isRelative = (type == SourceType.RELATIVE_PATH);
		boolean isHttp = (type == SourceType.HTTP_URL);

		rowBundle.setVisible(isBundle);
		rowUpload.setVisible(isAttachment);
		rowPicker.setVisible((isAttachment && existingProcess != null) || isBundle || isRelative);
		btnInsertLocalHttp.setVisible(isHttp);

		if (isAttachment) {
			txtReportPath.setPlaceholder("MyReport.jrxml");
			if (existingProcess != null) {
				lblPicker.setValue("Existing Attachments");
				cmbPicker.getItems().clear();
				for (String name : JasperReportHelper.listAttachments(existingProcess)) {
					if (JasperReportPathValidator.hasSupportedExtension(name))
						cmbPicker.appendItem(name);
				}
			}
		} else if (isBundle) {
			lblPicker.setValue(type == SourceType.BUNDLE ? "Bundle Reports" : "Classpath Reports");
			txtReportPath.setPlaceholder(type == SourceType.BUNDLE ? "/reports/MyReport.jrxml" : "org/example/MyReport.jrxml");
			populateBundles();
			populateBundleReports();
		} else if (isRelative) {
			lblPicker.setValue("REPORT_HOME Files");
			txtReportPath.setPlaceholder("MyReport.jrxml");
			cmbPicker.getItems().clear();
			for (String rel : JasperReportHelper.listReportHomeFiles()) {
				cmbPicker.appendItem(rel);
			}
		} else if (type == SourceType.FILE_URI) {
			txtReportPath.setPlaceholder("file:///path/to/MyReport.jrxml");
		} else if (type == SourceType.ABSOLUTE_PATH) {
			txtReportPath.setPlaceholder("/opt/idempiere/reports/MyReport.jrxml");
		} else if (isHttp) {
			txtReportPath.setPlaceholder("https://example.com/reports/MyReport.jrxml");
		}
	}

	private SourceType getSelectedSourceType() {
		return cmbSourceType.getSelectedItem() != null
				? (SourceType) cmbSourceType.getSelectedItem().getValue()
				: SourceType.ATTACHMENT;
	}

	private void populateBundles() {
		String cur = cmbBundle.getValue();
		cmbBundle.getItems().clear();
		for (String b : JasperReportHelper.listInstalledBundles(chkOnlyReportBundles.isChecked())) {
			cmbBundle.appendItem(b);
		}
		if (cur != null)
			cmbBundle.setValue(cur);
	}

	private void populateBundleReports() {
		cmbPicker.getItems().clear();
		SourceType type = getSelectedSourceType();
		for (String path : JasperReportHelper.listBundleReports(cmbBundle.getValue(), type == SourceType.RESOURCE)) {
			cmbPicker.appendItem(path);
		}
	}

	private void onUploadStagedFiles(UploadEvent event) {
		Media[] medias = event.getMedias();
		if (medias == null || medias.length == 0)
			return;
		String firstReport = null;
		for (Media media : medias) {
			if (media == null || Util.isEmpty(media.getName(), true))
				continue;
			byte[] data = readMediaBytes(media);
			if (data == null)
				continue;
			stagedFiles.removeIf(sf -> media.getName().equals(sf.getFileName()));
			stagedFiles.add(new StagedFile(media.getName(), data));
			if (firstReport == null && JasperReportPathValidator.hasSupportedExtension(media.getName())) {
				firstReport = media.getName();
			}
		}
		refreshStagedFilesList();
		if (firstReport != null && Util.isEmpty(txtReportPath.getValue(), true)) {
			txtReportPath.setValue(firstReport);
		}
	}

	private static byte[] readMediaBytes(Media media) {
		if (media.isBinary()) {
			if (media.inMemory())
				return media.getByteData();
			try (InputStream is = media.getStreamData()) {
				return is != null ? is.readAllBytes() : null;
			} catch (IOException e) {
				return null;
			}
		}
		if (media.inMemory()) {
			String s = media.getStringData();
			return s != null ? s.getBytes(StandardCharsets.UTF_8) : null;
		}
		try (InputStream is = media.getStreamData()) {
			return is != null ? is.readAllBytes() : null;
		} catch (IOException e) {
			return null;
		}
	}

	private void refreshStagedFilesList() {
		lstStagedFiles.getItems().clear();
		for (StagedFile sf : stagedFiles) {
			String label = sf.getFileName() + " (" + sf.getData().length + " bytes)";
			Listitem li = lstStagedFiles.appendItem(label, sf.getFileName());
			if (sf.getFileName().equals(txtReportPath.getValue()))
				lstStagedFiles.setSelectedItem(li);
		}
	}

	private String buildFormattedJasperPath() {
		SourceType type = getSelectedSourceType();
		String bundle = (type == SourceType.BUNDLE || type == SourceType.RESOURCE) ? cmbBundle.getValue() : null;
		return JasperReportPathValidator.formatEntry(type, bundle, txtReportPath.getValue());
	}

	private boolean runStep1Verification(boolean allowHttpCheck) {
		String formatted = buildFormattedJasperPath();
		ValidationResult syntax = JasperReportPathValidator.validate(formatted);
		step1StatusBox.getChildren().clear();
		step1StatusBox.setVisible(true);

		if (!syntax.isValid()) {
			step1StatusBox.setStyle("background: #fdecea; border: 1px solid #d9534f; padding: 8px 10px; border-radius: 4px; color: #a94442;");
			step1StatusBox.appendChild(new Label(syntax.getLocalizedMessage(Env.getCtx())));
			verificationResult = null;
			return false;
		}

		verificationResult = JasperReportHelper.verify(Env.getCtx(), existingProcess, formatted, stagedFiles, allowHttpCheck);
		if (verificationResult.isSuccess()) {
			step1StatusBox.setStyle("background: #e8f5e9; border: 1px solid #4caf50; padding: 8px 10px; border-radius: 4px; color: #2e7d32;");
			String ok = JasperReportHelper.getMessage(Env.getCtx(), "JasperReportTestSuccess",
					"Jasper Report resolved and compiled successfully ({0} user parameter(s) found).",
					verificationResult.getParameters().size());
			Div d = new Div();
			d.appendChild(new Label(ok));
			step1StatusBox.appendChild(d);
		} else {
			step1StatusBox.setStyle("background: #fff8e1; border: 1px solid #f0ad4e; padding: 8px 10px; border-radius: 4px; color: #8a6d3b;");
			for (String err : verificationResult.getErrors()) {
				Div d = new Div();
				d.appendChild(new Label("Warning: " + err));
				step1StatusBox.appendChild(d);
			}
		}

		for (String warn : verificationResult.getWarnings()) {
			Div d = new Div();
			d.setStyle("color: #8a6d3b; margin-top: 3px;");
			d.appendChild(new Label("Warning: " + warn));
			step1StatusBox.appendChild(d);
		}

		// Populate Step 3 parameters & auto-fill Step 2 name/value if new
		paramPanel.setParameters(verificationResult.getParameters());
		if (!step2AutoFilled && existingProcess == null) {
			String suggested = !Util.isEmpty(verificationResult.getReportName(), true)
					? verificationResult.getReportName()
					: stripExtension(txtReportPath.getValue());
			if (!Util.isEmpty(suggested, true)) {
				if (Util.isEmpty(txtValue.getValue(), true))
					txtValue.setValue(suggested.replaceAll("\\s+", "_"));
				if (Util.isEmpty(txtName.getValue(), true))
					txtName.setValue(suggested.replace('_', ' '));
				step2AutoFilled = true;
			}
		}
		return true;
	}

	private static String stripExtension(String path) {
		if (Util.isEmpty(path, true))
			return "";
		String s = path.trim();
		int slash = Math.max(s.lastIndexOf('/'), s.lastIndexOf('\\'));
		if (slash >= 0)
			s = s.substring(slash + 1);
		int dot = s.lastIndexOf('.');
		return dot > 0 ? s.substring(0, dot) : s;
	}

	private void populateEntityTypes() {
		cmbEntityType.getItems().clear();
		List<MEntityType> types = new Query(Env.getCtx(), MEntityType.Table_Name, null, null)
				.setOnlyActiveRecords(true)
				.setOrderBy(MEntityType.COLUMNNAME_Name)
				.list();
		Comboitem defaultItem = null;
		for (MEntityType et : types) {
			Comboitem item = cmbEntityType.appendItem(et.getName() + " (" + et.getEntityType() + ")");
			item.setValue(et.getEntityType());
			if (MProcess.ENTITYTYPE_UserMaintained.equals(et.getEntityType()))
				defaultItem = item;
		}
		if (defaultItem != null)
			cmbEntityType.setSelectedItem(defaultItem);
		else if (cmbEntityType.getItemCount() > 0)
			cmbEntityType.setSelectedIndex(0);
	}

	private void populateSummaryMenus() {
		cmbParentMenu.getItems().clear();
		List<MMenu> folders = new Query(Env.getCtx(), MMenu.Table_Name, "IsSummary='Y'", null)
				.setOnlyActiveRecords(true)
				.setOrderBy(MMenu.COLUMNNAME_Name)
				.list();
		for (MMenu m : folders) {
			Comboitem item = cmbParentMenu.appendItem(m.getName());
			item.setValue(m.getAD_Menu_ID());
		}
	}

	private void populateSystemPrintFormats() {
		cmbExistingPrintFormat.getItems().clear();
		List<MPrintFormat> formats = new Query(Env.getCtx(), MPrintFormat.Table_Name, "AD_Client_ID=0", null)
				.setOnlyActiveRecords(true)
				.setOrderBy(MPrintFormat.COLUMNNAME_Name)
				.list();
		for (MPrintFormat pf : formats) {
			Comboitem item = cmbExistingPrintFormat.appendItem(pf.getName());
			item.setValue(pf.getAD_PrintFormat_ID());
		}
	}

	private void populateTables() {
		cmbPrintFormatTable.getItems().clear();
		List<MTable> tables = new Query(Env.getCtx(), MTable.Table_Name, "IsView='N'", null)
				.setOnlyActiveRecords(true)
				.setOrderBy(MTable.COLUMNNAME_TableName)
				.list();
		for (MTable t : tables) {
			Comboitem item = cmbPrintFormatTable.appendItem(t.getTableName() + " - " + t.getName());
			item.setValue(t.getAD_Table_ID());
		}
	}

	private void updatePrintFormatModeUI() {
		boolean linkExisting = radLinkPrintFormat.isSelected();
		rowExistingPrintFormat.setVisible(linkExisting);
		rowNewPrintFormatTable.setVisible(!linkExisting);
		rowNewPrintFormatName.setVisible(!linkExisting);
	}

	private void onNextStep() {
		if (currentStep == 0) {
			String formatted = buildFormattedJasperPath();
			ValidationResult syntax = JasperReportPathValidator.validate(formatted);
			if (!syntax.isValid() || Util.isEmpty(formatted, true)) {
				String err = syntax.isValid() ? "Please enter or select a Jasper Report path." : syntax.getLocalizedMessage(Env.getCtx());
				Dialog.error(m_WindowNo, "Error", err);
				return;
			}
			// Auto-inspect local/attachment/bundle/resource sources (skip automatic HTTP calls)
			if (verificationResult == null) {
				runStep1Verification(false);
			}
		} else if (currentStep == 1) {
			if (Util.isEmpty(txtValue.getValue(), true) || Util.isEmpty(txtName.getValue(), true)) {
				Dialog.error(m_WindowNo, "FillMandatory", Msg.translate(Env.getCtx(), "Value") + ", " + Msg.translate(Env.getCtx(), "Name"));
				return;
			}
			if (Util.isEmpty(txtMenuName.getValue(), true))
				txtMenuName.setValue(txtName.getValue().trim());
			if (Util.isEmpty(txtNewPrintFormatName.getValue(), true))
				txtNewPrintFormatName.setValue(txtName.getValue().trim());
		} else if (currentStep == 3) {
			if (chkConfigurePrintFormat.isChecked()) {
				if (radLinkPrintFormat.isSelected() && cmbExistingPrintFormat.getSelectedItem() == null) {
					Dialog.error(m_WindowNo, "FillMandatory", "System Print Format");
					return;
				}
				if (radCreatePrintFormat.isSelected() && (cmbPrintFormatTable.getSelectedItem() == null || Util.isEmpty(txtNewPrintFormatName.getValue(), true))) {
					Dialog.error(m_WindowNo, "FillMandatory", "Table and Print Format Name");
					return;
				}
			}
			buildReviewSummary();
		}
		goToStep(currentStep + 1);
	}

	private void goToStep(int step) {
		if (step < 0 || step >= TOTAL_STEPS)
			return;
		currentStep = step;
		for (int i = 0; i < TOTAL_STEPS; i++) {
			stepPanels.get(i).setVisible(i == currentStep);
			Label indicator = stepIndicators.get(i);
			if (i == currentStep)
				indicator.setStyle("font-weight: 700; color: #1976d2;");
			else if (i < currentStep)
				indicator.setStyle("font-weight: 600; color: #2e7d32;");
			else
				indicator.setStyle("color: #888;");
		}
		btnBack.setDisabled(currentStep == 0);
		btnNext.setVisible(currentStep < TOTAL_STEPS - 1);
		btnFinish.setVisible(currentStep == TOTAL_STEPS - 1);
	}

	private void buildReviewSummary() {
		List<ExtractedParameter> params = paramPanel.getEditedParameters();
		long selectedParams = params.stream().filter(ExtractedParameter::isSelected).count();

		StringBuilder html = new StringBuilder();
		html.append("<div style='font-size:13px; line-height:1.6;'>");
		html.append("<h4 style='margin-top:0;'>Review Configuration</h4>");
		html.append("<ul>");
		html.append("<li><b>Process:</b> ")
			.append(existingProcess != null ? "Update existing (" + escapeHtml(existingProcess.getName()) + ")" : "Create new AD_Process")
			.append(" &mdash; Value: <code>").append(escapeHtml(txtValue.getValue())).append("</code>, Name: <b>")
			.append(escapeHtml(txtName.getValue())).append("</b></li>");
		html.append("<li><b>Jasper Report Path:</b> <code>").append(escapeHtml(buildFormattedJasperPath())).append("</code> (IsReport=Y)</li>");
		if (!stagedFiles.isEmpty()) {
			html.append("<li><b>Attachments to Upload:</b> ").append(stagedFiles.size()).append(" file(s)</li>");
		}
		html.append("<li><b>Process Parameters:</b> ").append(selectedParams).append(" parameter(s) selected for sync</li>");
		if (chkCreateMenu.isChecked()) {
			String parent = cmbParentMenu.getSelectedItem() != null ? cmbParentMenu.getSelectedItem().getLabel() : "(Root)";
			html.append("<li><b>Menu Entry:</b> Create Report menu <b>").append(escapeHtml(txtMenuName.getValue()))
				.append("</b> under ").append(escapeHtml(parent)).append("</li>");
		}
		if (chkConfigurePrintFormat.isChecked()) {
			if (radLinkPrintFormat.isSelected() && cmbExistingPrintFormat.getSelectedItem() != null) {
				html.append("<li><b>Print Format:</b> Link to existing System Print Format <b>")
					.append(escapeHtml(cmbExistingPrintFormat.getSelectedItem().getLabel())).append("</b></li>");
			} else if (radCreatePrintFormat.isSelected() && cmbPrintFormatTable.getSelectedItem() != null) {
				html.append("<li><b>Print Format:</b> Create new System Print Format <b>")
					.append(escapeHtml(txtNewPrintFormatName.getValue())).append("</b> on table ")
					.append(escapeHtml(cmbPrintFormatTable.getSelectedItem().getLabel())).append("</li>");
			}
		}
		html.append("</ul></div>");
		htmlReviewSummary.setContent(html.toString());
	}

	private static String escapeHtml(String s) {
		if (s == null)
			return "";
		return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
	}

	private void onFinish() {
		final String jasperPath = buildFormattedJasperPath();
		final List<ExtractedParameter> editedParams = paramPanel.getEditedParameters();
		final boolean updateExistingParams = paramPanel.hasSelectedExistingParameters();
		final int[] savedProcessId = { 0 };
		final SyncResult[] syncResultHolder = { null };

		try {
			Trx.run(trxName -> {
				Properties ctx = Env.getCtx();
				MProcess process = existingProcess != null
						? new MProcess(ctx, existingProcess.getAD_Process_ID(), trxName)
						: new MProcess(ctx, 0, trxName);
				process.setValue(txtValue.getValue().trim());
				process.setName(txtName.getValue().trim());
				process.setDescription(Util.isEmpty(txtDescription.getValue(), true) ? null : txtDescription.getValue().trim());
				process.setHelp(Util.isEmpty(txtHelp.getValue(), true) ? null : txtHelp.getValue().trim());
				if (cmbAccessLevel.getSelectedItem() != null)
					process.setAccessLevel((String) cmbAccessLevel.getSelectedItem().getValue());
				if (cmbEntityType.getSelectedItem() != null)
					process.setEntityType((String) cmbEntityType.getSelectedItem().getValue());
				if (cmbShowHelp.getSelectedItem() != null)
					process.setShowHelp((String) cmbShowHelp.getSelectedItem().getValue());
				process.setIsReport(true);
				process.setIsDirectPrint(chkDirectPrint.isChecked());
				process.setJasperReport(jasperPath);
				process.setFileNamePattern(Util.isEmpty(txtFileNamePattern.getValue(), true) ? null : txtFileNamePattern.getValue().trim());
				process.setClassname(Util.isEmpty(txtClassname.getValue(), true) ? null : txtClassname.getValue().trim());
				process.saveEx(trxName);
				savedProcessId[0] = process.getAD_Process_ID();

				// Save staged attachments
				if (!stagedFiles.isEmpty()) {
					JasperReportHelper.saveStagedAttachments(process, stagedFiles);
				}

				// Sync parameters
				syncResultHolder[0] = JasperReportHelper.syncParameters(ctx, process, editedParams, updateExistingParams, trxName);

				// Optional Menu creation + parent folder placement
				if (chkCreateMenu.isChecked()) {
					MMenu menu = new MMenu(ctx, 0, trxName);
					menu.setName(Util.isEmpty(txtMenuName.getValue(), true) ? process.getName() : txtMenuName.getValue().trim());
					menu.setDescription(process.getDescription());
					menu.setAction(MMenu.ACTION_Report);
					menu.setAD_Process_ID(process.getAD_Process_ID());
					menu.setEntityType(process.getEntityType());
					menu.saveEx(trxName);

					if (cmbParentMenu.getSelectedItem() != null) {
						int parentMenuId = (Integer) cmbParentMenu.getSelectedItem().getValue();
						List<MTree_NodeMM> nodes = new Query(ctx, MTree_NodeMM.Table_Name, "Node_ID=?", trxName)
								.setParameters(menu.getAD_Menu_ID())
								.list();
						for (MTree_NodeMM node : nodes) {
							int nextSeq = DB.getSQLValueEx(trxName,
									"SELECT COALESCE(MAX(SeqNo),0)+10 FROM AD_TreeNodeMM WHERE AD_Tree_ID=? AND Parent_ID=?",
									node.getAD_Tree_ID(), parentMenuId);
							node.setParent_ID(parentMenuId);
							node.setSeqNo(nextSeq);
							node.saveEx(trxName);
						}
					}
				}

				// Optional System Print Format creation or linking
				if (chkConfigurePrintFormat.isChecked()) {
					if (radLinkPrintFormat.isSelected() && cmbExistingPrintFormat.getSelectedItem() != null) {
						int pfId = (Integer) cmbExistingPrintFormat.getSelectedItem().getValue();
						MPrintFormat pf = new MPrintFormat(ctx, pfId, trxName);
						pf.setJasperProcess_ID(process.getAD_Process_ID());
						pf.saveEx(trxName);
					} else if (radCreatePrintFormat.isSelected() && cmbPrintFormatTable.getSelectedItem() != null) {
						int tableId = (Integer) cmbPrintFormatTable.getSelectedItem().getValue();
						MPrintFormat pf = MPrintFormat.createFromTable(ctx, tableId, 0, trxName);
						pf.setName(txtNewPrintFormatName.getValue().trim());
						pf.setIsForm(chkPrintFormatIsForm.isChecked());
						pf.setJasperProcess_ID(process.getAD_Process_ID());
						pf.saveEx(trxName);
					}
				}
			});
		} catch (Exception e) {
			Dialog.error(m_WindowNo, "Error", e.getLocalizedMessage());
			return;
		}

		int processId = savedProcessId[0];
		SyncResult sr = syncResultHolder[0];
		StringBuilder doneMsg = new StringBuilder("Jasper Report Process saved successfully (AD_Process_ID=" + processId + ").");
		if (sr != null && (sr.getAdded() > 0 || sr.getUpdated() > 0)) {
			doneMsg.append("\n").append(JasperReportHelper.getMessage(Env.getCtx(), "JasperReportSyncParamsSuccess",
					"Synchronized Jasper parameters: {0} added, {1} updated, {2} skipped.",
					sr.getAdded(), sr.getUpdated(), sr.getSkipped()));
		}

		if (onSavedCallback != null) {
			onSavedCallback.accept(processId);
			Dialog.info(m_WindowNo, "Saved", doneMsg.toString());
			detach();
		} else {
			Dialog.ask(m_WindowNo, "Saved", doneMsg.toString() + "\nOpen in Report & Process window?", openIt -> {
				if (Boolean.TRUE.equals(openIt)) {
					AEnv.zoom(MQuery.getEqualQuery(MProcess.COLUMNNAME_AD_Process_ID, processId));
				}
				closeForm();
			});
		}
	}

	private void onCancel() {
		if (onSavedCallback != null) {
			detach();
		} else {
			closeForm();
		}
	}

	private void closeForm() {
		if (getParent() != null) {
			onClose();
		}
	}
}
