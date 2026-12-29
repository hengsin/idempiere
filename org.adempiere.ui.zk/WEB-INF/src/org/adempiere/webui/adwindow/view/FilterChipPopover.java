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
 * - hengsin                                                           *
 **********************************************************************/
package org.adempiere.webui.adwindow.view;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

import org.adempiere.webui.component.Button;
import org.adempiere.webui.component.Checkbox;
import org.adempiere.webui.component.Label;
import org.adempiere.webui.component.ListItem;
import org.adempiere.webui.component.Listbox;
import org.adempiere.webui.editor.WEditor;
import org.adempiere.webui.editor.WStringEditor;
import org.adempiere.webui.editor.WebEditorFactory;
import org.adempiere.webui.util.ZKUpdateUtil;
import org.compiere.model.GridField;
import org.compiere.model.MRefList;
import org.compiere.util.DisplayType;
import org.compiere.util.Env;
import org.compiere.util.Msg;
import org.compiere.util.Util;
import org.compiere.util.ValueNamePair;
import org.idempiere.view.FilterPredicate;
import org.zkoss.zk.ui.Component;
import org.zkoss.zk.ui.HtmlBasedComponent;
import org.zkoss.zk.ui.event.Events;
import org.zkoss.zk.ui.util.Clients;
import org.zkoss.zul.Div;
import org.zkoss.zul.Hlayout;
import org.zkoss.zul.Popup;
import org.zkoss.zul.Vlayout;
import org.zkoss.zul.impl.InputElement;

/**
 * Anchored popover for creating or editing a single {@link FilterPredicate} chip.
 * Reuses {@link WebEditorFactory} editors, multi-select checklists for List columns,
 * and relative date presets for Date/DateTime columns.
 */
public class FilterChipPopover extends Popup {

	private static final long serialVersionUID = 1L;

	private Component initialFocusTarget;

	public FilterChipPopover() {
		setSclass("saved-view-popover filter-chip-popover");
		addEventListener(Events.ON_CANCEL, e -> close());
	}

	public void openForField(Component anchor, GridField field, FilterPredicate existing,
			Consumer<FilterPredicate> onApply, Runnable onRemove) {
		getChildren().clear();
		initialFocusTarget = null;
		if (field == null)
			return;

		Vlayout body = new Vlayout();
		body.setSpacing("8px");
		body.setSclass("saved-view-popover-content");

		Label title = new Label(field.getHeader());
		title.setSclass("saved-view-settings-label");
		body.appendChild(title);

		int dt = field.getDisplayType();

		// 1. List column -> multi-select checklist (IN)
		if (DisplayType.List == dt && field.getAD_Reference_Value_ID() > 0) {
			buildListEditor(body, field, existing, onApply, onRemove);
		}
		// 2. Date / DateTime -> quick presets + custom range
		else if (DisplayType.isDate(dt)) {
			buildDateEditor(body, field, existing, onApply, onRemove);
		}
		// 3. Yes/No -> simple Yes/No/All choice
		else if (DisplayType.YesNo == dt) {
			buildYesNoEditor(body, field, existing, onApply, onRemove);
		}
		// 4. Generic column -> operator + WebEditorFactory editor
		else {
			buildGenericEditor(body, field, existing, onApply, onRemove);
		}

		appendChild(body);
		open(anchor, "after_start");
		deferFocus(initialFocusTarget);
	}

	private void buildListEditor(Vlayout body, GridField field, FilterPredicate existing,
			Consumer<FilterPredicate> onApply, Runnable onRemove) {
		ValueNamePair[] items = MRefList.getList(Env.getCtx(), field.getAD_Reference_Value_ID(), false);
		Set<String> selectedValues = new HashSet<>();
		if (existing != null) {
			if (existing.getValues() != null) {
				for (Object v : existing.getValues()) {
					if (v != null)
						selectedValues.add(v.toString());
				}
			} else if (existing.getValue() != null) {
				selectedValues.add(existing.getValue().toString());
			}
		}

		Vlayout listBox = new Vlayout();
		listBox.setSclass("filter-chip-checklist");
		List<Checkbox> checkboxes = new ArrayList<>();
		for (ValueNamePair vnp : items) {
			Checkbox cb = new Checkbox();
			cb.setLabel(vnp.getName());
			cb.setAttribute("val", vnp.getValue());
			cb.setAttribute("label", vnp.getName());
			cb.setChecked(selectedValues.contains(vnp.getValue()));
			checkboxes.add(cb);
			listBox.appendChild(cb);
		}
		body.appendChild(listBox);
		if (!checkboxes.isEmpty()) {
			initialFocusTarget = checkboxes.get(0);
		}

		appendFooter(body, existing != null, () -> {
			List<Object> chosen = new ArrayList<>();
			List<String> labels = new ArrayList<>();
			for (Checkbox cb : checkboxes) {
				if (cb.isChecked()) {
					chosen.add(cb.getAttribute("val"));
					labels.add((String) cb.getAttribute("label"));
				}
			}
			if (chosen.isEmpty()) {
				close();
				if (onRemove != null)
					onRemove.run();
				return;
			}
			FilterPredicate p = existing != null ? existing.copy() : new FilterPredicate();
			p.setColumnName(field.getColumnName());
			p.setInfoName(field.getHeader());
			if (chosen.size() == 1) {
				p.setOperator(FilterPredicate.OP_EQUAL);
				p.setValue(chosen.get(0));
				p.setValues(null);
			} else {
				p.setOperator(FilterPredicate.OP_IN);
				p.setValue(null);
				p.setValues(chosen);
			}
			p.setDisplayValue(String.join(", ", labels));
			close();
			if (onApply != null)
				onApply.accept(p);
		}, onRemove);
	}

	private void buildDateEditor(Vlayout body, GridField field, FilterPredicate existing,
			Consumer<FilterPredicate> onApply, Runnable onRemove) {
		// Relative date presets strip
		Div presets = new Div();
		presets.setSclass("filter-date-presets");
		String[][] presetDefs = {
				{ FilterPredicate.PRESET_TODAY, "DatePresetToday" },
				{ FilterPredicate.PRESET_YESTERDAY, "DatePresetYesterday" },
				{ FilterPredicate.PRESET_THIS_WEEK, "DatePresetThisWeek" },
				{ FilterPredicate.PRESET_THIS_MONTH, "DatePresetThisMonth" },
				{ FilterPredicate.PRESET_LAST_30_DAYS, "DatePresetLast30Days" },
				{ FilterPredicate.PRESET_THIS_YEAR, "DatePresetThisYear" }
		};
		for (String[] def : presetDefs) {
			Button b = new Button(Msg.getMsg(Env.getCtx(), def[1]));
			boolean active = existing != null && def[0].equalsIgnoreCase(existing.getDatePreset());
			b.setSclass(active ? "filter-preset-btn active" : "filter-preset-btn");
			b.addEventListener(Events.ON_CLICK, e -> {
				FilterPredicate p = existing != null ? existing.copy() : new FilterPredicate();
				p.setColumnName(field.getColumnName());
				p.setInfoName(field.getHeader());
				p.setOperator(FilterPredicate.OP_DATE_PRESET);
				p.setDatePreset(def[0]);
				p.setValue(def[0]);
				p.setValueTo(null);
				p.setDisplayValue(Msg.getMsg(Env.getCtx(), def[1]));
				close();
				if (onApply != null)
					onApply.accept(p);
			});
			presets.appendChild(b);
		}
		body.appendChild(presets);

		Label rangeLbl = new Label(Msg.getMsg(Env.getCtx(), "DatePresetCustomRange"));
		rangeLbl.setSclass("saved-view-settings-label");
		body.appendChild(rangeLbl);

		WEditor fromEd = WebEditorFactory.getEditor(field, true);
		WEditor toEd = WebEditorFactory.getEditor(field, true);
		fromEd.setReadWrite(true);
		toEd.setReadWrite(true);
		if (existing != null && !FilterPredicate.OP_DATE_PRESET.equals(existing.getOperator())) {
			fromEd.setValue(existing.getValue());
			toEd.setValue(existing.getValueTo());
		}
		if (fromEd.getComponent() instanceof org.zkoss.zk.ui.HtmlBasedComponent hf)
			ZKUpdateUtil.setHflex(hf, "1");
		if (toEd.getComponent() instanceof org.zkoss.zk.ui.HtmlBasedComponent ht)
			ZKUpdateUtil.setHflex(ht, "1");
		body.appendChild(fromEd.getComponent());
		body.appendChild(toEd.getComponent());

		Runnable applyAction = () -> {
			Object v1 = fromEd.getValue();
			Object v2 = toEd.getValue();
			if (v1 == null && v2 == null) {
				close();
				return;
			}
			FilterPredicate p = existing != null ? existing.copy() : new FilterPredicate();
			p.setColumnName(field.getColumnName());
			p.setInfoName(field.getHeader());
			p.setDatePreset(null);
			if (v1 != null && v2 != null) {
				p.setOperator(FilterPredicate.OP_BETWEEN);
				p.setValue(v1);
				p.setValueTo(v2);
				p.setDisplayValue(fromEd.getDisplay() + " – " + toEd.getDisplay());
			} else if (v1 != null) {
				p.setOperator(FilterPredicate.OP_GREATER_EQUAL);
				p.setValue(v1);
				p.setValueTo(null);
				p.setDisplayValue("≥ " + fromEd.getDisplay());
			} else {
				p.setOperator(FilterPredicate.OP_LESS_EQUAL);
				p.setValue(v2);
				p.setValueTo(null);
				p.setDisplayValue("≤ " + toEd.getDisplay());
			}
			close();
			if (onApply != null)
				onApply.accept(p);
		};
		bindEnterToApply(fromEd.getComponent(), applyAction);
		bindEnterToApply(toEd.getComponent(), applyAction);
		initialFocusTarget = findFirstInput(fromEd.getComponent());
		appendFooter(body, existing != null, applyAction, onRemove);
	}

	private void buildYesNoEditor(Vlayout body, GridField field, FilterPredicate existing,
			Consumer<FilterPredicate> onApply, Runnable onRemove) {
		Hlayout row = new Hlayout();
		row.setSpacing("6px");
		Button bYes = new Button(Msg.getMsg(Env.getCtx(), "Yes"));
		bYes.setSclass("btn-small");
		bYes.addEventListener(Events.ON_CLICK, e -> {
			FilterPredicate p = existing != null ? existing.copy() : new FilterPredicate();
			p.setColumnName(field.getColumnName());
			p.setInfoName(field.getHeader());
			p.setOperator(FilterPredicate.OP_EQUAL);
			p.setValue("Y");
			p.setDisplayValue(Msg.getMsg(Env.getCtx(), "Yes"));
			close();
			if (onApply != null)
				onApply.accept(p);
		});
		Button bNo = new Button(Msg.getMsg(Env.getCtx(), "No"));
		bNo.setSclass("btn-small");
		bNo.addEventListener(Events.ON_CLICK, e -> {
			FilterPredicate p = existing != null ? existing.copy() : new FilterPredicate();
			p.setColumnName(field.getColumnName());
			p.setInfoName(field.getHeader());
			p.setOperator(FilterPredicate.OP_EQUAL);
			p.setValue("N");
			p.setDisplayValue(Msg.getMsg(Env.getCtx(), "No"));
			close();
			if (onApply != null)
				onApply.accept(p);
		});
		row.appendChild(bYes);
		row.appendChild(bNo);
		body.appendChild(row);
		initialFocusTarget = bYes;
		if (existing != null) {
			appendFooter(body, true, this::close, onRemove);
		}
	}

	private void buildGenericEditor(Vlayout body, GridField field, FilterPredicate existing,
			Consumer<FilterPredicate> onApply, Runnable onRemove) {
		int dt = field.getDisplayType();
		Listbox opList = new Listbox();
		opList.setMold("select");
		opList.setSclass("saved-view-select");
		ZKUpdateUtil.setHflex(opList, "1");
		String[] ops = AdvancedQueryBuilderPanel.isFreeTextDisplayType(dt)
				? new String[] { FilterPredicate.OP_LIKE, FilterPredicate.OP_EQUAL, FilterPredicate.OP_NOT_EQUAL,
						FilterPredicate.OP_NOT_LIKE, FilterPredicate.OP_IS_NULL, FilterPredicate.OP_IS_NOT_NULL }
				: DisplayType.isNumeric(dt)
						? new String[] { FilterPredicate.OP_EQUAL, FilterPredicate.OP_NOT_EQUAL,
								FilterPredicate.OP_GREATER, FilterPredicate.OP_GREATER_EQUAL,
								FilterPredicate.OP_LESS, FilterPredicate.OP_LESS_EQUAL,
								FilterPredicate.OP_IS_NULL, FilterPredicate.OP_IS_NOT_NULL }
						: new String[] { FilterPredicate.OP_EQUAL, FilterPredicate.OP_NOT_EQUAL,
								FilterPredicate.OP_IS_NULL, FilterPredicate.OP_IS_NOT_NULL };

		String initialOp = existing != null ? FilterPredicate.normalizeOperator(existing.getOperator()) : ops[0];
		ListItem selectedOp = null;
		for (String op : ops) {
			ListItem li = opList.appendItem(op.trim(), op);
			if (op.equals(initialOp))
				selectedOp = li;
		}
		opList.setSelectedItem(selectedOp != null ? selectedOp : opList.getItemAtIndex(0));
		body.appendChild(opList);

		WEditor editor = WebEditorFactory.getEditor(field, true);
		if (editor == null)
			editor = new WStringEditor(field);
		editor.setReadWrite(true);
		if (existing != null && existing.getValue() != null)
			editor.setValue(existing.getValue());
		if (editor.getComponent() instanceof HtmlBasedComponent he)
			ZKUpdateUtil.setHflex(he, "1");
		body.appendChild(editor.getComponent());

		final WEditor edRef = editor;
		opList.addEventListener(Events.ON_SELECT, e -> {
			ListItem si = opList.getSelectedItem();
			String op = si != null && si.getValue() != null ? si.getValue().toString() : FilterPredicate.OP_EQUAL;
			boolean nullary = FilterPredicate.OP_IS_NULL.equals(op) || FilterPredicate.OP_IS_NOT_NULL.equals(op);
			edRef.setVisible(!nullary);
		});

		Runnable applyAction = () -> {
			ListItem si = opList.getSelectedItem();
			String op = si != null && si.getValue() != null ? si.getValue().toString() : FilterPredicate.OP_EQUAL;
			boolean nullary = FilterPredicate.OP_IS_NULL.equals(op) || FilterPredicate.OP_IS_NOT_NULL.equals(op);
			Object val = nullary ? null : edRef.getValue();
			if (!nullary && (val == null || Util.isEmpty(val.toString(), true))) {
				close();
				return;
			}
			FilterPredicate p = existing != null ? existing.copy() : new FilterPredicate();
			p.setColumnName(field.getColumnName());
			p.setInfoName(field.getHeader());
			p.setOperator(op);
			p.setValue(val);
			String disp = nullary ? op.trim() : edRef.getDisplay();
			if (!nullary && Util.isEmpty(disp, true)) {
				disp = AdvancedQueryBuilderPanel.resolveLookupDisplay(field, val);
			}
			p.setDisplayValue(disp);
			close();
			if (onApply != null)
				onApply.accept(p);
		};
		bindEnterToApply(editor.getComponent(), applyAction);
		Component firstInput = findFirstInput(editor.getComponent());
		initialFocusTarget = firstInput != null ? firstInput : opList;

		appendFooter(body, existing != null, applyAction, onRemove);
	}

	private void bindEnterToApply(Component comp, Runnable applyAction) {
		if (comp == null || applyAction == null)
			return;
		if (comp instanceof InputElement ie) {
			ie.addEventListener(Events.ON_OK, e -> {
				if (!ie.isReadonly()) {
					Events.sendEvent(new org.zkoss.zk.ui.event.InputEvent(Events.ON_CHANGE, ie, ie.getRawText(), null));
				}
				applyAction.run();
			});
			return;
		}
		for (Component child : comp.getChildren()) {
			bindEnterToApply(child, applyAction);
		}
	}

	private Component findFirstInput(Component comp) {
		if (comp == null)
			return null;
		if (comp instanceof InputElement ie && ie.isVisible()) {
			return ie;
		}
		for (Component child : comp.getChildren()) {
			Component found = findFirstInput(child);
			if (found != null)
				return found;
		}
		return null;
	}

	private void deferFocus(Component target) {
		if (target == null)
			return;
		String uuid = target.getUuid();
		Clients.evalJavaScript("setTimeout(function(){"
				+ "var w=zk.Widget.$('" + uuid + "');"
				+ "if(w){var el=w.$n('real')||w.$n();if(el){try{el.focus();}catch(e){}}}"
				+ "},30);");
	}

	private void appendFooter(Vlayout body, boolean showRemove, Runnable onApply, Runnable onRemove) {
		Hlayout footer = new Hlayout();
		footer.setSpacing("6px");
		footer.setSclass("filter-chip-footer");
		Button applyBtn = new Button(Msg.getMsg(Env.getCtx(), "OK"));
		applyBtn.setSclass("btn-small saved-view-primary-btn");
		applyBtn.addEventListener(Events.ON_CLICK, e -> onApply.run());
		footer.appendChild(applyBtn);

		if (showRemove && onRemove != null) {
			Button removeBtn = new Button(Msg.getMsg(Env.getCtx(), "Delete"));
			removeBtn.setSclass("btn-small saved-view-danger-btn");
			removeBtn.addEventListener(Events.ON_CLICK, e -> {
				close();
				onRemove.run();
			});
			footer.appendChild(removeBtn);
		}
		body.appendChild(footer);
	}
}
