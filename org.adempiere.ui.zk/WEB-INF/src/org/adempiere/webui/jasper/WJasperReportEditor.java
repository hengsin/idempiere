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

import java.util.List;

import org.adempiere.report.jasper.JasperReportHelper;
import org.adempiere.webui.ValuePreference;
import org.adempiere.webui.apps.AEnv;
import org.adempiere.webui.component.EditorBox;
import org.adempiere.webui.editor.IEditorConfiguration;
import org.adempiere.webui.editor.WEditor;
import org.adempiere.webui.editor.WEditorPopupMenu;
import org.adempiere.webui.event.ContextMenuEvent;
import org.adempiere.webui.event.ContextMenuListener;
import org.adempiere.webui.event.ValueChangeEvent;
import org.adempiere.webui.theme.ThemeManager;
import org.adempiere.webui.util.Icon;
import org.adempiere.webui.window.WFieldRecordInfo;
import org.compiere.model.GridField;
import org.compiere.model.GridTab;
import org.compiere.model.MProcess;
import org.compiere.util.Env;
import org.compiere.util.JasperReportPathValidator;
import org.compiere.util.JasperReportPathValidator.ValidationResult;
import org.compiere.util.Util;
import org.zkoss.zk.ui.event.Event;
import org.zkoss.zk.ui.event.Events;

/**
 * Custom ZK field editor for {@code AD_Process.JasperReport}.
 * Provides inline syntax validation feedback, placeholder hints, automatic {@code IsReport=Y}
 * defaulting on the tab, and a helper button launching {@link WJasperReportDialog}.
 */
public class WJasperReportEditor extends WEditor implements ContextMenuListener {

	private static final String[] LISTENER_EVENTS = { Events.ON_CLICK, Events.ON_CHANGE, Events.ON_OK };

	private final GridTab gridTab;
	private String oldValue;

	/**
	 * @param gridField field metadata
	 */
	public WJasperReportEditor(GridField gridField) {
		this(gridField != null ? gridField.getGridTab() : null, gridField, false, null);
	}

	/**
	 * @param gridTab parent GridTab (may be null)
	 * @param gridField field metadata
	 * @param tableEditor true when used as grid cell editor
	 * @param editorConfiguration optional editor configuration
	 */
	public WJasperReportEditor(GridTab gridTab, GridField gridField, boolean tableEditor,
			IEditorConfiguration editorConfiguration) {
		super(new EditorBox(), gridField, tableEditor, editorConfiguration);
		this.gridTab = gridTab != null ? gridTab : (gridField != null ? gridField.getGridTab() : null);
		init();
	}

	private void init() {
		if (ThemeManager.isUseFontIconForImage())
			getComponent().getButton().setIconSclass(Icon.getIconSclass(Icon.REPORT));
		else
			getComponent().setButtonImage(ThemeManager.getThemeResource("images/Report16.png"));

		getComponent().getButton().setTooltiptext(JasperReportHelper.getMessage(Env.getCtx(),
				"JasperReportWizardTitle", "Configure / Test Jasper Report"));

		String placeholder = gridField != null ? gridField.getPlaceholder() : null;
		if (Util.isEmpty(placeholder, true)) {
			placeholder = JasperReportHelper.getMessage(Env.getCtx(),
					"JasperReportPlaceholder",
					"e.g. attachment:report.jrxml or bundle:plugin:path/report.jrxml");
		}
		getComponent().getTextbox().setPlaceholder(placeholder);

		if (gridField != null && gridField.getFieldLength() > 0) {
			getComponent().getTextbox().setMaxlength(gridField.getFieldLength());
		}

		popupMenu = new WEditorPopupMenu(false, false, isShowPreference());
		popupMenu.addMenuListener(this);
		addChangeLogMenu(popupMenu);
	}

	@Override
	public EditorBox getComponent() {
		return (EditorBox) component;
	}

	@Override
	public void setValue(Object value) {
		if (value == null) {
			oldValue = null;
			getComponent().setText("");
		} else {
			oldValue = String.valueOf(value);
			getComponent().setText(oldValue);
		}
		updateValidationFeedback(oldValue);
	}

	@Override
	public Object getValue() {
		String text = getComponent().getText();
		return Util.isEmpty(text, true) ? null : text.trim();
	}

	@Override
	public String getDisplay() {
		return getComponent().getText();
	}

	@Override
	public boolean isReadWrite() {
		return getComponent().isEnabled();
	}

	@Override
	public void setReadWrite(boolean readWrite) {
		getComponent().setEnabled(readWrite);
	}

	@Override
	public String[] getEvents() {
		return LISTENER_EVENTS;
	}

	@Override
	public void onEvent(Event event) {
		if (Events.ON_CLICK.equals(event.getName())) {
			openHelperDialog();
		} else if (Events.ON_CHANGE.equals(event.getName()) || Events.ON_OK.equals(event.getName())) {
			String raw = getComponent().getText();
			String newValue = Util.isEmpty(raw, true) ? null : raw.trim();
			if (!Util.isEmpty(raw) && newValue != null && !raw.equals(newValue)) {
				getComponent().setText(newValue);
			}
			applyNewValue(newValue);
		}
	}

	private void openHelperDialog() {
		WJasperReportDialog dialog = new WJasperReportDialog(gridTab, getCurrentText(), updatedValue -> {
			getComponent().setText(updatedValue != null ? updatedValue : "");
			applyNewValue(updatedValue);
		});
		AEnv.showWindow(dialog);
	}

	private String getCurrentText() {
		String text = getComponent().getText();
		return Util.isEmpty(text, true) ? null : text.trim();
	}

	private void applyNewValue(String newValue) {
		updateValidationFeedback(newValue);
		if (oldValue == null && newValue == null)
			return;
		if (oldValue != null && oldValue.equals(newValue))
			return;

		ValueChangeEvent changeEvent = new ValueChangeEvent(this, getColumnName(), oldValue, newValue);
		fireValueChange(changeEvent);
		oldValue = newValue;

		// Auto-enable IsReport on the tab when a JasperReport value is provided
		if (!Util.isEmpty(newValue, true) && gridTab != null) {
			Object isReportVal = gridTab.getValue(MProcess.COLUMNNAME_IsReport);
			if (!Boolean.TRUE.equals(isReportVal) && !"Y".equals(isReportVal)) {
				gridTab.setValue(MProcess.COLUMNNAME_IsReport, Boolean.TRUE);
			}
		}
	}

	private void updateValidationFeedback(String value) {
		if (Util.isEmpty(value, true)) {
			getComponent().getTextbox().setStyle("");
			getComponent().getTextbox().setTooltiptext(gridField != null ? gridField.getDescription() : "");
			return;
		}
		ValidationResult result = JasperReportPathValidator.validate(value);
		if (!result.isValid()) {
			getComponent().getTextbox().setStyle("border-color: #d9534f;");
			getComponent().getTextbox().setTooltiptext(result.getLocalizedMessage(Env.getCtx()));
			return;
		}

		// Non-blocking cross-field hints
		List<String> warnings = getTabCrossFieldWarnings();
		if (!warnings.isEmpty()) {
			getComponent().getTextbox().setStyle("border-color: #f0ad4e;");
			getComponent().getTextbox().setTooltiptext(String.join(" ", warnings));
		} else {
			getComponent().getTextbox().setStyle("");
			getComponent().getTextbox().setTooltiptext(gridField != null ? gridField.getDescription() : "");
		}
	}

	private List<String> getTabCrossFieldWarnings() {
		if (gridTab == null)
			return List.of();
		String classname = gridTab.get_ValueAsString(MProcess.COLUMNNAME_Classname);
		int pfId = toInt(gridTab.getValue(MProcess.COLUMNNAME_AD_PrintFormat_ID));
		int rvId = toInt(gridTab.getValue(MProcess.COLUMNNAME_AD_ReportView_ID));
		return JasperReportHelper.getCrossFieldWarnings(Env.getCtx(), classname, pfId, rvId);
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

	@Override
	public void onMenu(ContextMenuEvent evt) {
		if (WEditorPopupMenu.PREFERENCE_EVENT.equals(evt.getContextEvent())) {
			if (isShowPreference())
				ValuePreference.start(getComponent(), this.getGridField(), getValue());
		} else if (WEditorPopupMenu.CHANGE_LOG_EVENT.equals(evt.getContextEvent())) {
			WFieldRecordInfo.start(gridField);
		}
	}
}
