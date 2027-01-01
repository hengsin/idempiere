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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.adempiere.report.jasper.JasperReportHelper.ExtractedParameter;
import org.adempiere.webui.component.Button;
import org.adempiere.webui.component.Checkbox;
import org.adempiere.webui.component.Column;
import org.adempiere.webui.component.Columns;
import org.adempiere.webui.component.Combobox;
import org.adempiere.webui.component.Grid;
import org.adempiere.webui.component.Label;
import org.adempiere.webui.component.Row;
import org.adempiere.webui.component.Rows;
import org.adempiere.webui.component.Textbox;
import org.compiere.util.DisplayType;
import org.compiere.util.Env;
import org.compiere.util.Msg;
import org.zkoss.zk.ui.event.Events;
import org.zkoss.zul.Comboitem;
import org.zkoss.zul.Div;
import org.zkoss.zul.Hlayout;
import org.zkoss.zul.Intbox;
import org.zkoss.zul.Vlayout;

/**
 * Reusable editable preview grid for reviewing and customizing extracted Jasper Report
 * parameters before creating/updating {@code AD_Process_Para} records.
 */
public class WJasperReportParamPanel extends Div {

	private static final long serialVersionUID = 1L;

	private static final Map<Integer, String> REFERENCE_OPTIONS = new LinkedHashMap<>();
	static {
		REFERENCE_OPTIONS.put(DisplayType.String, "String");
		REFERENCE_OPTIONS.put(DisplayType.Text, "Text");
		REFERENCE_OPTIONS.put(DisplayType.Integer, "Integer");
		REFERENCE_OPTIONS.put(DisplayType.Number, "Number");
		REFERENCE_OPTIONS.put(DisplayType.Amount, "Amount");
		REFERENCE_OPTIONS.put(DisplayType.Date, "Date");
		REFERENCE_OPTIONS.put(DisplayType.DateTime, "Date+Time");
		REFERENCE_OPTIONS.put(DisplayType.YesNo, "Yes-No");
		REFERENCE_OPTIONS.put(DisplayType.TableDir, "Table Direct");
		REFERENCE_OPTIONS.put(DisplayType.TableDirUU, "Table Direct (UU)");
		REFERENCE_OPTIONS.put(DisplayType.Search, "Search");
		REFERENCE_OPTIONS.put(DisplayType.SearchUU, "Search (UU)");
		REFERENCE_OPTIONS.put(DisplayType.Table, "Table");
		REFERENCE_OPTIONS.put(DisplayType.List, "List");
	}

	private final List<ExtractedParameter> allParameters = new ArrayList<>();
	private final List<RowBinding> bindings = new ArrayList<>();

	private final Checkbox chkShowNonPrompting = new Checkbox();
	private final Label lblSummary = new Label();
	private final Grid grid = new Grid();
	private final Rows rows = new Rows();

	private static final class RowBinding {
		final ExtractedParameter param;
		final Checkbox chkSelect;
		final Textbox txtName;
		final Combobox cmbReference;
		final Checkbox chkRange;
		final Checkbox chkMandatory;
		final Textbox txtDefault;
		final Intbox intSeqNo;

		RowBinding(ExtractedParameter param, Checkbox chkSelect, Textbox txtName, Combobox cmbReference,
				Checkbox chkRange, Checkbox chkMandatory, Textbox txtDefault, Intbox intSeqNo) {
			this.param = param;
			this.chkSelect = chkSelect;
			this.txtName = txtName;
			this.cmbReference = cmbReference;
			this.chkRange = chkRange;
			this.chkMandatory = chkMandatory;
			this.txtDefault = txtDefault;
			this.intSeqNo = intSeqNo;
		}
	}

	public WJasperReportParamPanel() {
		setWidth("100%");
		initUI();
	}

	private void initUI() {
		Vlayout layout = new Vlayout();
		layout.setWidth("100%");
		layout.setSpacing("6px");
		appendChild(layout);

		Hlayout toolbar = new Hlayout();
		toolbar.setValign("middle");
		toolbar.setSpacing("10px");

		Button btnSelectNew = new Button("Select New");
		btnSelectNew.addEventListener(Events.ON_CLICK, e -> {
			for (RowBinding b : bindings) {
				boolean sel = !b.param.isExistsOnProcess();
				b.chkSelect.setChecked(sel);
				b.param.setSelected(sel);
			}
		});

		Button btnSelectAll = new Button("Select All");
		btnSelectAll.addEventListener(Events.ON_CLICK, e -> {
			for (RowBinding b : bindings) {
				b.chkSelect.setChecked(true);
				b.param.setSelected(true);
			}
		});

		Button btnSelectNone = new Button("Select None");
		btnSelectNone.addEventListener(Events.ON_CLICK, e -> {
			for (RowBinding b : bindings) {
				b.chkSelect.setChecked(false);
				b.param.setSelected(false);
			}
		});

		chkShowNonPrompting.setLabel("Show non-prompting parameters");
		chkShowNonPrompting.setChecked(false);
		chkShowNonPrompting.addEventListener(Events.ON_CHECK, e -> {
			syncEditsToModel();
			renderRows();
		});

		toolbar.appendChild(btnSelectNew);
		toolbar.appendChild(btnSelectAll);
		toolbar.appendChild(btnSelectNone);
		toolbar.appendChild(chkShowNonPrompting);
		layout.appendChild(toolbar);

		lblSummary.setStyle("color: #555; font-size: 12px;");
		layout.appendChild(lblSummary);

		grid.setWidth("100%");
		grid.setHeight("300px");
		grid.setEmptyMessage("No user-defined Jasper parameters found.");

		Columns cols = new Columns();
		cols.setSizable(true);
		cols.appendChild(createColumn("", "36px"));
		cols.appendChild(createColumn("Status", "70px"));
		cols.appendChild(createColumn(Msg.translate(Env.getCtx(), "ColumnName"), "150px"));
		cols.appendChild(createColumn(Msg.translate(Env.getCtx(), "Name"), "160px"));
		cols.appendChild(createColumn(Msg.translate(Env.getCtx(), "AD_Reference_ID"), "135px"));
		cols.appendChild(createColumn(Msg.translate(Env.getCtx(), "IsRange"), "55px"));
		cols.appendChild(createColumn(Msg.translate(Env.getCtx(), "IsMandatory"), "75px"));
		cols.appendChild(createColumn(Msg.translate(Env.getCtx(), "DefaultValue"), "120px"));
		cols.appendChild(createColumn(Msg.translate(Env.getCtx(), "SeqNo"), "65px"));
		grid.appendChild(cols);
		grid.appendChild(rows);
		layout.appendChild(grid);
	}

	private Column createColumn(String label, String width) {
		Column col = new Column(label);
		col.setWidth(width);
		return col;
	}

	/**
	 * Load extracted parameters into the grid.
	 * @param parameters extracted parameters
	 */
	public void setParameters(List<ExtractedParameter> parameters) {
		allParameters.clear();
		if (parameters != null)
			allParameters.addAll(parameters);
		renderRows();
	}

	private void renderRows() {
		rows.getChildren().clear();
		bindings.clear();

		boolean showNonPrompting = chkShowNonPrompting.isChecked();
		int shown = 0;
		int newCount = 0;
		int existingCount = 0;

		for (ExtractedParameter param : allParameters) {
			if (!showNonPrompting && !param.isForPrompting())
				continue;
			shown++;
			if (param.isExistsOnProcess())
				existingCount++;
			else
				newCount++;

			Row row = new Row();
			Checkbox chkSelect = new Checkbox();
			chkSelect.setChecked(param.isSelected());

			Label lblStatus = new Label(param.isExistsOnProcess() ? "Exists" : "New");
			lblStatus.setStyle(param.isExistsOnProcess()
					? "color: #6c757d; font-weight: 600;"
					: "color: #2e7d32; font-weight: 600;");

			Label lblCol = new Label(param.getColumnName());
			lblCol.setTooltiptext(param.getJavaTypeName() != null ? "Java type: " + param.getJavaTypeName() : "");

			Textbox txtName = new Textbox(param.getName() != null ? param.getName() : "");
			txtName.setHflex("1");

			Combobox cmbRef = createReferenceCombobox(param.getAD_Reference_ID());

			Checkbox chkRange = new Checkbox();
			chkRange.setChecked(param.isRange());

			Checkbox chkMandatory = new Checkbox();
			chkMandatory.setChecked(param.isMandatory());

			Textbox txtDefault = new Textbox(param.getDefaultValue() != null ? param.getDefaultValue() : "");
			txtDefault.setHflex("1");

			Intbox intSeq = new Intbox(param.getSeqNo());
			intSeq.setWidth("50px");

			row.appendChild(chkSelect);
			row.appendChild(lblStatus);
			row.appendChild(lblCol);
			row.appendChild(txtName);
			row.appendChild(cmbRef);
			row.appendChild(chkRange);
			row.appendChild(chkMandatory);
			row.appendChild(txtDefault);
			row.appendChild(intSeq);
			rows.appendChild(row);

			bindings.add(new RowBinding(param, chkSelect, txtName, cmbRef, chkRange, chkMandatory, txtDefault, intSeq));
		}

		lblSummary.setValue(String.format("Showing %d parameter(s): %d new, %d already configured on process.",
				shown, newCount, existingCount));
	}

	private Combobox createReferenceCombobox(int selectedRefId) {
		Combobox cmb = new Combobox();
		cmb.setReadonly(true);
		cmb.setHflex("1");
		Comboitem selected = null;
		for (Map.Entry<Integer, String> entry : REFERENCE_OPTIONS.entrySet()) {
			Comboitem item = cmb.appendItem(entry.getValue());
			item.setValue(entry.getKey());
			if (entry.getKey().intValue() == selectedRefId)
				selected = item;
		}
		if (selected != null)
			cmb.setSelectedItem(selected);
		else if (cmb.getItemCount() > 0)
			cmb.setSelectedIndex(0);
		return cmb;
	}

	private void syncEditsToModel() {
		for (RowBinding b : bindings) {
			b.param.setSelected(b.chkSelect.isChecked());
			b.param.setName(b.txtName.getValue());
			if (b.cmbReference.getSelectedItem() != null) {
				b.param.setAD_Reference_ID((Integer) b.cmbReference.getSelectedItem().getValue());
			}
			b.param.setRange(b.chkRange.isChecked());
			b.param.setMandatory(b.chkMandatory.isChecked());
			b.param.setDefaultValue(b.txtDefault.getValue());
			if (b.intSeqNo.getValue() != null) {
				b.param.setSeqNo(b.intSeqNo.getValue());
			}
		}
	}

	/**
	 * Collect user-edited parameter definitions ready for synchronization.
	 * @return list of all visible/edited parameters (with {@code selected} reflecting checkboxes)
	 */
	public List<ExtractedParameter> getEditedParameters() {
		syncEditsToModel();
		List<ExtractedParameter> list = new ArrayList<>(bindings.size());
		for (RowBinding b : bindings) {
			list.add(b.param);
		}
		return list;
	}

	/**
	 * @return true if any existing parameter row is checked (indicating user requested updating existing rows)
	 */
	public boolean hasSelectedExistingParameters() {
		syncEditsToModel();
		for (RowBinding b : bindings) {
			if (b.param.isSelected() && b.param.isExistsOnProcess())
				return true;
		}
		return false;
	}
}
