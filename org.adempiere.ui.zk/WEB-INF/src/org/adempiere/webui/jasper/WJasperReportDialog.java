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
package org.adempiere.webui.jasper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

import org.adempiere.report.jasper.JasperReportHelper;
import org.adempiere.report.jasper.JasperReportHelper.StagedFile;
import org.adempiere.report.jasper.JasperReportHelper.SyncResult;
import org.adempiere.report.jasper.JasperReportHelper.VerificationResult;
import org.adempiere.webui.AdempiereWebUI;
import org.adempiere.webui.apps.AEnv;
import org.adempiere.webui.component.Button;
import org.adempiere.webui.component.Checkbox;
import org.adempiere.webui.component.Combobox;
import org.adempiere.webui.component.ConfirmPanel;
import org.adempiere.webui.component.Grid;
import org.adempiere.webui.component.Label;
import org.adempiere.webui.component.Listbox;
import org.adempiere.webui.component.Row;
import org.adempiere.webui.component.Rows;
import org.adempiere.webui.component.Textbox;
import org.adempiere.webui.component.Window;
import org.adempiere.webui.window.Dialog;
import org.compiere.model.GridTab;
import org.compiere.model.MProcess;
import org.compiere.util.Env;
import org.compiere.util.JasperReportPathValidator;
import org.compiere.util.JasperReportPathValidator.ParsedEntry;
import org.compiere.util.JasperReportPathValidator.SourceType;
import org.compiere.util.JasperReportPathValidator.ValidationResult;
import org.compiere.util.Util;
import org.zkoss.util.media.Media;
import org.zkoss.zk.ui.event.Events;
import org.zkoss.zk.ui.event.UploadEvent;
import org.zkoss.zul.Caption;
import org.zkoss.zul.Comboitem;
import org.zkoss.zul.Div;
import org.zkoss.zul.Groupbox;
import org.zkoss.zul.Hlayout;
import org.zkoss.zul.Html;
import org.zkoss.zul.Listitem;
import org.zkoss.zul.Separator;
import org.zkoss.zul.Vlayout;

/**
 * Helper dialog for editing, picking, uploading, and verifying {@code AD_Process.JasperReport} paths.
 * Supports single and semicolon-separated multi-report (batch) entries, source-type pickers,
 * direct attachment upload, collapsible syntax reference, cross-field warnings, and on-demand test compilation.
 */
public class WJasperReportDialog extends Window {

	private static final long serialVersionUID = 1L;

	private final GridTab gridTab;
	private final Consumer<String> onApply;
	private final List<EntryItem> entries = new ArrayList<>();
	private int selectedIndex = 0;

	private Div warningBanner;
	private Div batchSection;
	private Listbox lstBatch;
	private Combobox cmbSourceType;
	private Row rowBundle;
	private Combobox cmbBundle;
	private Checkbox chkOnlyReportBundles;
	private Row rowPicker;
	private Label lblPicker;
	private Combobox cmbResourcePicker;
	private Row rowUpload;
	private Button btnUpload;
	private Label lblUploadHint;
	private Row rowPath;
	private Textbox txtPath;
	private Button btnLocalHttp;
	private Textbox txtPreview;
	private Div testResultBox;
	private Button btnSyncParams;
	private VerificationResult lastVerification;

	private static final class EntryItem {
		SourceType sourceType;
		String bundleSymbolicName;
		String path;

		EntryItem(SourceType sourceType, String bundleSymbolicName, String path) {
			this.sourceType = sourceType != null ? sourceType : SourceType.ATTACHMENT;
			this.bundleSymbolicName = bundleSymbolicName;
			this.path = path != null ? path : "";
		}

		String format() {
			return JasperReportPathValidator.formatEntry(sourceType, bundleSymbolicName, path);
		}
	}

	/**
	 * @param gridTab parent AD_Process GridTab (may be null)
	 * @param initialValue current JasperReport string
	 * @param onApply callback invoked with formatted string when user clicks OK
	 */
	public WJasperReportDialog(GridTab gridTab, String initialValue, Consumer<String> onApply) {
		this.gridTab = gridTab;
		this.onApply = onApply;

		List<ParsedEntry> parsed = JasperReportPathValidator.parseBestEffort(initialValue);
		if (parsed.isEmpty()) {
			entries.add(new EntryItem(SourceType.ATTACHMENT, null, ""));
		} else {
			for (ParsedEntry pe : parsed) {
				entries.add(new EntryItem(pe.getSourceType(), pe.getBundleSymbolicName(), pe.getPath()));
			}
		}

		setTitle(JasperReportHelper.getMessage(Env.getCtx(), "JasperReportWizardTitle", "Configure Jasper Report"));
		setWidth("760px");
		setClosable(true);
		setSizable(true);
		setBorder("normal");
		setAttribute(Window.MODE_KEY, Window.MODE_HIGHLIGHTED);

		initUI();
		loadSelectedEntryToForm();
		refreshBatchList();
		refreshPreview();
		refreshWarnings();
	}

	private void initUI() {
		Vlayout root = new Vlayout();
		root.setWidth("100%");
		root.setSpacing("8px");
		root.setStyle("padding: 8px; max-height: 80vh; overflow-y: auto;");
		appendChild(root);

		// Cross-field warning banner
		warningBanner = new Div();
		warningBanner.setVisible(false);
		warningBanner.setStyle("background: #fff8e1; border: 1px solid #f0ad4e; padding: 6px 10px; border-radius: 4px; color: #8a6d3b;");
		root.appendChild(warningBanner);

		// Multi-report (batch) section (shown when >1 report or user clicks Add Batch Report)
		batchSection = new Div();
		batchSection.setWidth("100%");
		Label lblBatch = new Label("Report Entries (semicolon-separated batch reports):");
		lblBatch.setStyle("font-weight: 600;");
		batchSection.appendChild(lblBatch);

		Hlayout batchRow = new Hlayout();
		batchRow.setWidth("100%");
		batchRow.setSpacing("6px");
		lstBatch = new Listbox();
		lstBatch.setRows(3);
		lstBatch.setHflex("1");
		lstBatch.addEventListener(Events.ON_SELECT, e -> {
			saveFormToSelectedEntry();
			if (lstBatch.getSelectedIndex() >= 0 && lstBatch.getSelectedIndex() < entries.size()) {
				selectedIndex = lstBatch.getSelectedIndex();
				loadSelectedEntryToForm();
			}
		});
		batchRow.appendChild(lstBatch);

		Vlayout batchBtns = new Vlayout();
		batchBtns.setSpacing("4px");
		Button btnRemove = new Button("Remove");
		btnRemove.addEventListener(Events.ON_CLICK, e -> {
			if (entries.size() > 1) {
				entries.remove(selectedIndex);
				if (selectedIndex >= entries.size())
					selectedIndex = entries.size() - 1;
				loadSelectedEntryToForm();
				refreshBatchList();
				refreshPreview();
			}
		});
		Button btnUp = new Button("Up");
		btnUp.addEventListener(Events.ON_CLICK, e -> moveSelectedEntry(-1));
		Button btnDown = new Button("Down");
		btnDown.addEventListener(Events.ON_CLICK, e -> moveSelectedEntry(1));
		batchBtns.appendChild(btnRemove);
		batchBtns.appendChild(btnUp);
		batchBtns.appendChild(btnDown);
		batchRow.appendChild(batchBtns);
		batchSection.appendChild(batchRow);
		root.appendChild(batchSection);

		// Active entry configuration form
		Grid form = new Grid();
		form.setWidth("100%");
		Rows rows = new Rows();
		form.appendChild(rows);

		// Source type row
		Row rowType = new Row();
		rowType.appendChild(new Label("Source Type"));
		Hlayout typeBox = new Hlayout();
		typeBox.setHflex("1");
		typeBox.setSpacing("8px");
		typeBox.setValign("middle");
		cmbSourceType = new Combobox();
		cmbSourceType.setReadonly(true);
		cmbSourceType.setHflex("1");
		addSourceTypeItem(SourceType.ATTACHMENT, "Process Attachment (attachment:)");
		addSourceTypeItem(SourceType.BUNDLE, "OSGi Bundle (bundle:)");
		addSourceTypeItem(SourceType.RESOURCE, "Classpath Resource (resource:)");
		addSourceTypeItem(SourceType.RELATIVE_PATH, "Report Home (REPORT_HOME relative)");
		addSourceTypeItem(SourceType.FILE_URI, "File URI (file:/)");
		addSourceTypeItem(SourceType.ABSOLUTE_PATH, "Server Absolute Path (/...)");
		addSourceTypeItem(SourceType.HTTP_URL, "Web URL (http:// or https://)");
		cmbSourceType.addEventListener(Events.ON_SELECT, e -> onSourceTypeChanged());
		typeBox.appendChild(cmbSourceType);

		Button btnAddBatch = new Button("+ Add Report (Batch)");
		btnAddBatch.addEventListener(Events.ON_CLICK, e -> {
			saveFormToSelectedEntry();
			entries.add(new EntryItem(SourceType.ATTACHMENT, null, ""));
			selectedIndex = entries.size() - 1;
			loadSelectedEntryToForm();
			refreshBatchList();
			refreshPreview();
		});
		typeBox.appendChild(btnAddBatch);
		rowType.appendChild(typeBox);
		rows.appendChild(rowType);

		// OSGi Bundle selector row (for BUNDLE / RESOURCE)
		rowBundle = new Row();
		rowBundle.appendChild(new Label("OSGi Bundle"));
		Hlayout bundleBox = new Hlayout();
		bundleBox.setHflex("1");
		bundleBox.setSpacing("6px");
		bundleBox.setValign("middle");
		cmbBundle = new Combobox();
		cmbBundle.setHflex("1");
		cmbBundle.setAutocomplete(true);
		cmbBundle.setPlaceholder("Optional bundle symbolic name (default: org.adempiere.report.jasper)");
		cmbBundle.addEventListener(Events.ON_CHANGE, e -> onBundleChanged());
		cmbBundle.addEventListener(Events.ON_SELECT, e -> onBundleChanged());
		bundleBox.appendChild(cmbBundle);

		chkOnlyReportBundles = new Checkbox("Only bundles with reports");
		chkOnlyReportBundles.setChecked(true);
		chkOnlyReportBundles.addEventListener(Events.ON_CHECK, e -> populateBundles());
		bundleBox.appendChild(chkOnlyReportBundles);
		rowBundle.appendChild(bundleBox);
		rows.appendChild(rowBundle);

		// Resource picker row (attachments, bundle entries, REPORT_HOME files)
		rowPicker = new Row();
		lblPicker = new Label("Available Reports");
		rowPicker.appendChild(lblPicker);
		cmbResourcePicker = new Combobox();
		cmbResourcePicker.setHflex("1");
		cmbResourcePicker.setAutocomplete(true);
		cmbResourcePicker.setPlaceholder("Pick a discovered .jrxml or .jasper file...");
		cmbResourcePicker.addEventListener(Events.ON_SELECT, e -> {
			if (cmbResourcePicker.getSelectedItem() != null) {
				String chosen = cmbResourcePicker.getSelectedItem().getLabel();
				txtPath.setValue(chosen);
				saveFormToSelectedEntry();
				refreshPreview();
			}
		});
		rowPicker.appendChild(cmbResourcePicker);
		rows.appendChild(rowPicker);

		// Attachment upload row
		rowUpload = new Row();
		rowUpload.appendChild(new Label("Upload Files"));
		Hlayout uploadBox = new Hlayout();
		uploadBox.setHflex("1");
		uploadBox.setSpacing("8px");
		uploadBox.setValign("middle");
		btnUpload = new Button("Upload .jrxml / .jasper / Resources...");
		btnUpload.setUpload(AdempiereWebUI.getUploadSetting() + ",multiple=true");
		btnUpload.addEventListener(Events.ON_UPLOAD, this::onUploadFiles);
		uploadBox.appendChild(btnUpload);
		lblUploadHint = new Label("Uploads directly to this Process's Attachment (supports main report, subreports, .properties, images).");
		lblUploadHint.setStyle("color: #666; font-size: 12px;");
		uploadBox.appendChild(lblUploadHint);
		rowUpload.appendChild(uploadBox);
		rows.appendChild(rowUpload);

		// Report path / URL input row
		rowPath = new Row();
		rowPath.appendChild(new Label("Report Path / URL"));
		Hlayout pathBox = new Hlayout();
		pathBox.setHflex("1");
		pathBox.setSpacing("6px");
		txtPath = new Textbox();
		txtPath.setHflex("1");
		txtPath.addEventListener(Events.ON_CHANGE, e -> {
			saveFormToSelectedEntry();
			refreshBatchList();
			refreshPreview();
		});
		pathBox.appendChild(txtPath);

		btnLocalHttp = new Button("Insert @#LocalHttpAddr@");
		btnLocalHttp.addEventListener(Events.ON_CLICK, e -> {
			String cur = txtPath.getValue() != null ? txtPath.getValue().trim() : "";
			if (!cur.startsWith(JasperReportPathValidator.LOCAL_HTTP_ADDR_TOKEN)) {
				txtPath.setValue(JasperReportPathValidator.LOCAL_HTTP_ADDR_TOKEN + (cur.startsWith("/") ? cur : "/" + cur));
				saveFormToSelectedEntry();
				refreshPreview();
			}
		});
		pathBox.appendChild(btnLocalHttp);
		rowPath.appendChild(pathBox);
		rows.appendChild(rowPath);

		// Formatted preview row
		Row rowPreview = new Row();
		rowPreview.appendChild(new Label("Resulting Value"));
		txtPreview = new Textbox();
		txtPreview.setHflex("1");
		txtPreview.setReadonly(true);
		txtPreview.setStyle("background: #f5f5f5; font-family: monospace;");
		rowPreview.appendChild(txtPreview);
		rows.appendChild(rowPreview);

		root.appendChild(form);

		// Action bar: Test / Validate + Sync Parameters
		Hlayout testBar = new Hlayout();
		testBar.setSpacing("8px");
		testBar.setValign("middle");
		Button btnTest = new Button("Test & Compile Report");
		btnTest.addEventListener(Events.ON_CLICK, e -> runVerification());
		testBar.appendChild(btnTest);

		btnSyncParams = new Button("Sync Parameters...");
		btnSyncParams.setVisible(false);
		btnSyncParams.addEventListener(Events.ON_CLICK, e -> openSyncParametersDialog());
		testBar.appendChild(btnSyncParams);
		root.appendChild(testBar);

		testResultBox = new Div();
		testResultBox.setVisible(false);
		testResultBox.setWidth("100%");
		root.appendChild(testResultBox);

		// Collapsible syntax help reference
		Groupbox gbHelp = new Groupbox();
		gbHelp.setMold("3d");
		gbHelp.setOpen(false);
		gbHelp.setClosable(true);
		gbHelp.appendChild(new Caption("Jasper Report Path Syntax & Tips"));
		Html helpHtml = new Html(
				"<div style='font-size:12px; line-height:1.5; padding:4px;'>"
				+ "<b>Supported Formats:</b>"
				+ "<ul style='margin:4px 0 6px 18px; padding:0;'>"
				+ "<li><code>attachment:MyReport.jrxml</code> &mdash; Attached to this Process record (also attach subreports, images &amp; <code>.properties</code> bundles).</li>"
				+ "<li><code>bundle:org.example.plugin:/reports/MyReport.jrxml</code> &mdash; Packaged inside an OSGi bundle or fragment.</li>"
				+ "<li><code>resource:org.example.plugin:org/example/MyReport.jrxml</code> &mdash; Loaded from OSGi bundle classpath.</li>"
				+ "<li><code>MyReport.jrxml</code> &mdash; Relative path under <code>REPORT_HOME</code> (default: <code>&lt;IDEMPIERE_HOME&gt;/reports</code>).</li>"
				+ "<li><code>file:///path/to/MyReport.jrxml</code> or <code>/abs/path/MyReport.jrxml</code> &mdash; Server filesystem path.</li>"
				+ "<li><code>https://host/reports/MyReport.jrxml</code> or <code>@#LocalHttpAddr@/reports/MyReport.jrxml</code> &mdash; Web URL.</li>"
				+ "</ul>"
				+ "<b>Tips:</b> Separate multiple reports with <code>;</code> for batch output. "
				+ "Leave <code>Classname</code> blank unless you run a pre-report Java process. "
				+ "Use <code>$P{SUBREPORT_DIR}</code> / <code>$P{RESOURCE_DIR}</code> for subreports and <code>Param1</code>/<code>Param2</code> for range parameters."
				+ "</div>");
		gbHelp.appendChild(helpHtml);
		root.appendChild(gbHelp);

		root.appendChild(new Separator());

		ConfirmPanel confirmPanel = new ConfirmPanel(true);
		confirmPanel.addActionListener(e -> {
			if (ConfirmPanel.A_OK.equals(e.getTarget().getId())) {
				onConfirm();
			} else {
				detach();
			}
		});
		root.appendChild(confirmPanel);
	}

	private void addSourceTypeItem(SourceType type, String label) {
		Comboitem item = cmbSourceType.appendItem(label);
		item.setValue(type);
	}

	private void selectSourceType(SourceType type) {
		for (Comboitem item : cmbSourceType.getItems()) {
			if (type == item.getValue()) {
				cmbSourceType.setSelectedItem(item);
				break;
			}
		}
	}

	private void loadSelectedEntryToForm() {
		EntryItem item = entries.get(selectedIndex);
		selectSourceType(item.sourceType);
		txtPath.setValue(item.path != null ? item.path : "");
		updateVisibilityForSourceType(item.sourceType, item.bundleSymbolicName);
	}

	private void saveFormToSelectedEntry() {
		if (selectedIndex < 0 || selectedIndex >= entries.size())
			return;
		EntryItem item = entries.get(selectedIndex);
		if (cmbSourceType.getSelectedItem() != null) {
			item.sourceType = (SourceType) cmbSourceType.getSelectedItem().getValue();
		}
		item.bundleSymbolicName = (item.sourceType == SourceType.BUNDLE || item.sourceType == SourceType.RESOURCE)
				? (cmbBundle.getValue() != null ? cmbBundle.getValue().trim() : null)
				: null;
		item.path = txtPath.getValue() != null ? txtPath.getValue().trim() : "";
	}

	private void onSourceTypeChanged() {
		if (cmbSourceType.getSelectedItem() == null)
			return;
		SourceType newType = (SourceType) cmbSourceType.getSelectedItem().getValue();
		EntryItem item = entries.get(selectedIndex);
		item.sourceType = newType;
		updateVisibilityForSourceType(newType, item.bundleSymbolicName);
		saveFormToSelectedEntry();
		refreshBatchList();
		refreshPreview();
	}

	private void updateVisibilityForSourceType(SourceType type, String bundleName) {
		boolean isBundleOrResource = (type == SourceType.BUNDLE || type == SourceType.RESOURCE);
		boolean isAttachment = (type == SourceType.ATTACHMENT);
		boolean isRelative = (type == SourceType.RELATIVE_PATH);
		boolean isHttp = (type == SourceType.HTTP_URL);

		rowBundle.setVisible(isBundleOrResource);
		rowUpload.setVisible(isAttachment);
		rowPicker.setVisible(isAttachment || isBundleOrResource || isRelative);
		btnLocalHttp.setVisible(isHttp);

		if (isAttachment) {
			lblPicker.setValue("Process Attachments");
			txtPath.setPlaceholder("MyReport.jrxml");
			populateAttachments();
		} else if (isBundleOrResource) {
			lblPicker.setValue(type == SourceType.BUNDLE ? "Bundle Reports" : "Classpath Reports");
			txtPath.setPlaceholder(type == SourceType.BUNDLE ? "/reports/MyReport.jrxml" : "org/example/MyReport.jrxml");
			populateBundles();
			cmbBundle.setValue(bundleName != null ? bundleName : "");
			populateBundleReports(bundleName, type == SourceType.RESOURCE);
		} else if (isRelative) {
			lblPicker.setValue("REPORT_HOME Files");
			txtPath.setPlaceholder("MyReport.jrxml");
			populateReportHomeFiles();
		} else if (type == SourceType.FILE_URI) {
			txtPath.setPlaceholder("file:///path/to/MyReport.jrxml");
		} else if (type == SourceType.ABSOLUTE_PATH) {
			txtPath.setPlaceholder("/opt/idempiere/reports/MyReport.jrxml");
		} else if (isHttp) {
			txtPath.setPlaceholder("https://example.com/reports/MyReport.jrxml");
		}
	}

	private void populateAttachments() {
		cmbResourcePicker.getItems().clear();
		MProcess process = getSavedProcess();
		if (process == null) {
			cmbResourcePicker.setPlaceholder("Save Process record first to browse attachments");
			return;
		}
		cmbResourcePicker.setPlaceholder("Pick an attached .jrxml or .jasper file...");
		for (String name : JasperReportHelper.listAttachments(process)) {
			if (JasperReportPathValidator.hasSupportedExtension(name)) {
				cmbResourcePicker.appendItem(name);
			}
		}
	}

	private void populateBundles() {
		String current = cmbBundle.getValue();
		cmbBundle.getItems().clear();
		for (String b : JasperReportHelper.listInstalledBundles(chkOnlyReportBundles.isChecked())) {
			cmbBundle.appendItem(b);
		}
		if (current != null)
			cmbBundle.setValue(current);
	}

	private void onBundleChanged() {
		SourceType type = cmbSourceType.getSelectedItem() != null
				? (SourceType) cmbSourceType.getSelectedItem().getValue()
				: SourceType.BUNDLE;
		populateBundleReports(cmbBundle.getValue(), type == SourceType.RESOURCE);
		saveFormToSelectedEntry();
		refreshBatchList();
		refreshPreview();
	}

	private void populateBundleReports(String symbolicName, boolean classpathResource) {
		cmbResourcePicker.getItems().clear();
		for (String path : JasperReportHelper.listBundleReports(symbolicName, classpathResource)) {
			cmbResourcePicker.appendItem(path);
		}
	}

	private void populateReportHomeFiles() {
		cmbResourcePicker.getItems().clear();
		for (String rel : JasperReportHelper.listReportHomeFiles()) {
			cmbResourcePicker.appendItem(rel);
		}
	}

	private void onUploadFiles(UploadEvent event) {
		Media[] medias = event.getMedias();
		if (medias == null || medias.length == 0)
			return;

		MProcess process = ensureSavedProcess();
		if (process == null) {
			Dialog.warn(0, JasperReportHelper.getMessage(Env.getCtx(), "JasperReportSaveBeforeUpload",
					"Please save the Process record first before uploading attachments, or upload inside the Jasper Report Wizard."));
			return;
		}

		List<StagedFile> toSave = new ArrayList<>();
		String firstReportName = null;
		for (Media media : medias) {
			if (media == null || Util.isEmpty(media.getName(), true))
				continue;
			byte[] data = readMediaBytes(media);
			if (data != null) {
				toSave.add(new StagedFile(media.getName(), data));
				if (firstReportName == null && JasperReportPathValidator.hasSupportedExtension(media.getName())) {
					firstReportName = media.getName();
				}
			}
		}

		if (!toSave.isEmpty()) {
			JasperReportHelper.saveStagedAttachments(process, toSave);
			populateAttachments();
			if (firstReportName != null) {
				txtPath.setValue(firstReportName);
				saveFormToSelectedEntry();
				refreshBatchList();
				refreshPreview();
			}
			lblUploadHint.setValue("Uploaded " + toSave.size() + " file(s) to Process Attachment.");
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

	private void moveSelectedEntry(int delta) {
		saveFormToSelectedEntry();
		int target = selectedIndex + delta;
		if (target < 0 || target >= entries.size())
			return;
		EntryItem item = entries.remove(selectedIndex);
		entries.add(target, item);
		selectedIndex = target;
		refreshBatchList();
		refreshPreview();
	}

	private void refreshBatchList() {
		batchSection.setVisible(entries.size() > 1);
		lstBatch.getItems().clear();
		for (int i = 0; i < entries.size(); i++) {
			String formatted = entries.get(i).format();
			Listitem li = lstBatch.appendItem((i + 1) + ". " + (Util.isEmpty(formatted, true) ? "(empty)" : formatted), String.valueOf(i));
			if (i == selectedIndex)
				lstBatch.setSelectedItem(li);
		}
	}

	private void refreshPreview() {
		txtPreview.setValue(buildCombinedValue());
	}

	private String buildCombinedValue() {
		StringBuilder sb = new StringBuilder();
		for (EntryItem item : entries) {
			String formatted = item.format();
			if (Util.isEmpty(formatted, true))
				continue;
			if (sb.length() > 0)
				sb.append(';');
			sb.append(formatted);
		}
		return sb.toString();
	}

	private void refreshWarnings() {
		warningBanner.getChildren().clear();
		List<String> warnings = new ArrayList<>();
		if (gridTab != null) {
			String classname = gridTab.get_ValueAsString(MProcess.COLUMNNAME_Classname);
			int pfId = toInt(gridTab.getValue(MProcess.COLUMNNAME_AD_PrintFormat_ID));
			int rvId = toInt(gridTab.getValue(MProcess.COLUMNNAME_AD_ReportView_ID));
			warnings.addAll(JasperReportHelper.getCrossFieldWarnings(Env.getCtx(), classname, pfId, rvId));
		}
		if (warnings.isEmpty()) {
			warningBanner.setVisible(false);
		} else {
			warningBanner.setVisible(true);
			for (String w : warnings) {
				Div line = new Div();
				line.appendChild(new Label("Warning: " + w));
				warningBanner.appendChild(line);
			}
		}
	}

	private void runVerification() {
		saveFormToSelectedEntry();
		refreshPreview();
		String value = buildCombinedValue();
		MProcess process = getSavedProcess();

		lastVerification = JasperReportHelper.verify(Env.getCtx(), process, value, Collections.emptyList(), true);
		testResultBox.getChildren().clear();
		testResultBox.setVisible(true);

		if (lastVerification.isSuccess()) {
			testResultBox.setStyle("background: #e8f5e9; border: 1px solid #4caf50; padding: 8px 10px; border-radius: 4px; color: #2e7d32;");
			String okMsg = JasperReportHelper.getMessage(Env.getCtx(), "JasperReportTestSuccess",
					"Jasper Report resolved and compiled successfully ({0} user parameter(s) found).",
					lastVerification.getParameters().size());
			Div d = new Div();
			d.appendChild(new Label(okMsg));
			testResultBox.appendChild(d);
		} else {
			testResultBox.setStyle("background: #fdecea; border: 1px solid #d9534f; padding: 8px 10px; border-radius: 4px; color: #a94442;");
			for (String err : lastVerification.getErrors()) {
				Div d = new Div();
				d.appendChild(new Label(err));
				testResultBox.appendChild(d);
			}
		}

		for (String warn : lastVerification.getWarnings()) {
			Div d = new Div();
			d.setStyle("color: #8a6d3b; margin-top: 3px;");
			d.appendChild(new Label("Warning: " + warn));
			testResultBox.appendChild(d);
		}

		btnSyncParams.setVisible(lastVerification.isSuccess()
				&& process != null
				&& !lastVerification.getParameters().isEmpty());
	}

	private void openSyncParametersDialog() {
		MProcess process = getSavedProcess();
		if (process == null || lastVerification == null)
			return;
		Window modal = new Window();
		modal.setTitle("Sync Jasper Report Parameters");
		modal.setWidth("860px");
		modal.setClosable(true);
		modal.setSizable(true);
		modal.setBorder("normal");
		modal.setAttribute(Window.MODE_KEY, Window.MODE_HIGHLIGHTED);

		Vlayout box = new Vlayout();
		box.setWidth("100%");
		box.setSpacing("8px");
		box.setStyle("padding: 8px;");
		WJasperReportParamPanel paramPanel = new WJasperReportParamPanel();
		paramPanel.setParameters(lastVerification.getParameters());
		box.appendChild(paramPanel);

		ConfirmPanel cp = new ConfirmPanel(true);
		cp.addActionListener(e -> {
			if (ConfirmPanel.A_OK.equals(e.getTarget().getId())) {
				boolean updateExisting = paramPanel.hasSelectedExistingParameters();
				SyncResult sr = JasperReportHelper.syncParameters(
						Env.getCtx(), process, paramPanel.getEditedParameters(), updateExisting, null);
				modal.detach();
				Dialog.info(0, JasperReportHelper.getMessage(Env.getCtx(), "JasperReportSyncParamsSuccess",
						"Synchronized Jasper parameters: {0} added, {1} updated, {2} skipped.",
						sr.getAdded(), sr.getUpdated(), sr.getSkipped()));
			} else {
				modal.detach();
			}
		});
		box.appendChild(cp);
		modal.appendChild(box);
		AEnv.showWindow(modal);
	}

	private void onConfirm() {
		saveFormToSelectedEntry();
		refreshPreview();
		String combined = buildCombinedValue();
		if (!Util.isEmpty(combined, true)) {
			ValidationResult vr = JasperReportPathValidator.validate(combined);
			if (!vr.isValid()) {
				Dialog.error(0, "Error", vr.getLocalizedMessage(Env.getCtx()));
				return;
			}
		}
		if (onApply != null) {
			onApply.accept(Util.isEmpty(combined, true) ? null : combined);
		}
		detach();
	}

	private MProcess getSavedProcess() {
		if (gridTab == null || gridTab.getRecord_ID() <= 0)
			return null;
		return new MProcess(Env.getCtx(), gridTab.getRecord_ID(), null);
	}

	private MProcess ensureSavedProcess() {
		MProcess existing = getSavedProcess();
		if (existing != null)
			return existing;
		if (gridTab != null) {
			if (gridTab.dataSave(false) && gridTab.getRecord_ID() > 0) {
				return new MProcess(Env.getCtx(), gridTab.getRecord_ID(), null);
			}
		}
		return null;
	}

	private static int toInt(Object val) {
		if (val instanceof Number n)
			return n.intValue();
		if (val instanceof String s && !s.isEmpty()) {
			try {
				return Integer.parseInt(s);
			} catch (NumberFormatException ignored) {
			}
		}
		return 0;
	}
}
