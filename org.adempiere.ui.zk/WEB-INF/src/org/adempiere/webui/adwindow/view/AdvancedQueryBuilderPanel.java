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
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

import org.adempiere.webui.component.Button;
import org.adempiere.webui.component.Combobox;
import org.adempiere.webui.component.Label;
import org.adempiere.webui.component.Textbox;
import org.adempiere.webui.editor.WEditor;
import org.adempiere.webui.editor.WStringEditor;
import org.adempiere.webui.editor.WebEditorFactory;
import org.adempiere.webui.util.ZKUpdateUtil;
import org.compiere.model.GridField;
import org.compiere.model.MColumn;
import org.compiere.model.MTab;
import org.compiere.model.MTable;
import org.compiere.util.DisplayType;
import org.compiere.util.Env;
import org.compiere.util.Msg;
import org.compiere.util.Util;
import org.idempiere.view.FilterGroup;
import org.idempiere.view.FilterGroup.MatchMode;
import org.idempiere.view.FilterPredicate;
import org.zkoss.zk.ui.event.Events;
import org.zkoss.zk.ui.util.Clients;
import org.zkoss.zul.Comboitem;
import org.zkoss.zul.Div;
import org.zkoss.zul.Hlayout;
import org.zkoss.zul.Listbox;
import org.zkoss.zul.Listitem;
import org.zkoss.zul.Vlayout;

/**
 * Collapsible inline Advanced Query Builder directly beneath {@link InlineFilterBar}.
 * Supports nested {@code Match ALL (AND)} / {@code Match ANY (OR)} groups,
 * visible child-tab {@code EXISTS} filters (excluding hidden tabs per IDEMPIERE-6796),
 * and History presets.
 */
public class AdvancedQueryBuilderPanel extends Div {

	private static final long serialVersionUID = 1L;

	private final IViewDataSource dataSource;
	private final Vlayout body;
	private final Listbox historyList;

	private FilterGroup draftTree = new FilterGroup(MatchMode.ALL);
	private Combobox firstColumnCombo;
	private Consumer<FilterGroup> onApply;
	private Runnable onClose;
	private Runnable onLayoutChanged;

	public AdvancedQueryBuilderPanel(IViewDataSource dataSource) {
		this.dataSource = dataSource;
		setSclass("advanced-query-builder");
		setVisible(false);

		body = new Vlayout();
		body.setSpacing("8px");
		body.setSclass("aqb-body");
		ZKUpdateUtil.setHflex(body, "1");
		appendChild(body);

		// Footer bar: History | Reset | Cancel | OK
		Hlayout footer = new Hlayout();
		footer.setValign("middle");
		footer.setSpacing("8px");
		footer.setSclass("aqb-footer");
		ZKUpdateUtil.setHflex(footer, "1");

		Label hLbl = new Label(Msg.getMsg(Env.getCtx(), "History") + ":");
		historyList = new Listbox();
		historyList.setMold("select");
		historyList.setRows(1);
		historyList.setWidth("120px");
		String[][] hOpts = {
				{ "", " " },
				{ FilterPredicate.HISTORY_DAY, Msg.getMsg(Env.getCtx(), FilterPredicate.HISTORY_DAY) },
				{ FilterPredicate.HISTORY_WEEK, Msg.getMsg(Env.getCtx(), FilterPredicate.HISTORY_WEEK) },
				{ FilterPredicate.HISTORY_MONTH, Msg.getMsg(Env.getCtx(), FilterPredicate.HISTORY_MONTH) },
				{ FilterPredicate.HISTORY_YEAR, Msg.getMsg(Env.getCtx(), FilterPredicate.HISTORY_YEAR) },
				{ FilterPredicate.HISTORY_ALL, Msg.getMsg(Env.getCtx(), FilterPredicate.HISTORY_ALL) }
		};
		for (String[] o : hOpts) {
			Listitem li = historyList.appendItem(o[1], o[0]);
			li.setValue(o[0]);
		}
		historyList.setSelectedIndex(0);
		if (dataSource.supportsHistoryFilter()) {
			footer.appendChild(hLbl);
			footer.appendChild(historyList);
		}

		Div spacer = new Div();
		ZKUpdateUtil.setHflex(spacer, "1");
		footer.appendChild(spacer);

		Button btnClear = new Button(Msg.getMsg(Env.getCtx(), "Reset"));
		btnClear.setSclass("btn-small");
		btnClear.addEventListener(Events.ON_CLICK, e -> {
			draftTree = new FilterGroup(MatchMode.ALL);
			historyList.setSelectedIndex(0);
			renderTree();
		});
		footer.appendChild(btnClear);

		Button btnClose = new Button(Msg.getMsg(Env.getCtx(), "Cancel"));
		btnClose.setSclass("btn-small");
		btnClose.addEventListener(Events.ON_CLICK, e -> {
			setVisible(false);
			if (onClose != null)
				onClose.run();
		});
		footer.appendChild(btnClose);

		Button btnApply = new Button(Msg.getMsg(Env.getCtx(), "OK"));
		btnApply.setIconSclass("z-icon-check");
		btnApply.setSclass("btn-small saved-view-primary-btn");
		btnApply.addEventListener(Events.ON_CLICK, e -> applyAndClose());
		footer.appendChild(btnApply);

		appendChild(footer);
	}

	public void setOnApply(Consumer<FilterGroup> onApply) {
		this.onApply = onApply;
	}

	public void setOnClose(Runnable onClose) {
		this.onClose = onClose;
	}

	public void setOnLayoutChanged(Runnable onLayoutChanged) {
		this.onLayoutChanged = onLayoutChanged;
	}

	public void openWith(FilterGroup existing) {
		this.draftTree = existing != null ? existing.copy() : new FilterGroup(MatchMode.ALL);
		this.historyList.setSelectedIndex(0);

		// Extract history predicate into the footer dropdown
		boolean hadHistory = draftTree.getPredicates().removeIf(p -> {
			String op = FilterPredicate.normalizeOperator(p.getOperator());
			if (FilterPredicate.OP_HISTORY.equals(op)) {
				String hv = p.getValue() != null ? p.getValue().toString() : "";
				for (Listitem li : historyList.getItems()) {
					Object cv = li.getValue();
					if (cv != null && hv.equalsIgnoreCase(cv.toString())) {
						historyList.setSelectedItem(li);
						break;
					}
				}
				return true;
			}
			return false;
		});

		// Unwrap a single child group when History was previously ANDed with an OR group
		if (hadHistory && draftTree.getMatchMode() == MatchMode.ALL
				&& draftTree.getPredicates().isEmpty() && draftTree.getGroups().size() == 1) {
			this.draftTree = draftTree.getGroups().get(0);
		}

		if (draftTree.isEmpty()) {
			draftTree.addPredicate(new FilterPredicate());
		}
		renderTree();
		setVisible(true);
		deferFocusFirstColumn();
	}

	private void deferFocusFirstColumn() {
		if (firstColumnCombo == null)
			return;
		String uuid = firstColumnCombo.getUuid();
		Clients.evalJavaScript("setTimeout(function(){"
				+ "var w=zk.Widget.$('" + uuid + "');"
				+ "if(w){var el=w.$n('real')||w.$n();if(el){try{el.focus();}catch(e){}}}"
				+ "},30);");
	}

	private void applyAndClose() {
		FilterGroup result = draftTree.copy();
		pruneEmptyPredicates(result);
		markAdvancedOnlyIfComplex(result);

		Listitem hItem = historyList.getSelectedItem();
		Object hObj = hItem != null ? hItem.getValue() : null;
		String hVal = hObj != null ? hObj.toString() : "";
		if (!Util.isEmpty(hVal, true)) {
			// Ensure History filter is ANDed with an OR root group rather than ORed into it
			if (result.getMatchMode() == MatchMode.ANY && !result.isEmpty()) {
				FilterGroup wrapper = new FilterGroup(MatchMode.ALL);
				wrapper.addGroup(result);
				result = wrapper;
			}
			FilterPredicate hp = FilterPredicate.history(hVal);
			hp.setDisplayValue(Msg.getMsg(Env.getCtx(), hVal));
			result.addPredicate(hp);
		}

		setVisible(false);
		if (onApply != null)
			onApply.accept(result);
	}

	private void pruneEmptyPredicates(FilterGroup group) {
		group.getPredicates().removeIf(p -> {
			String op = FilterPredicate.normalizeOperator(p.getOperator());
			if (FilterPredicate.OP_RAW_SQL.equals(op) || FilterPredicate.OP_HISTORY.equals(op))
				return false;
			if (Util.isEmpty(p.getColumnName(), true))
				return true;
			if (p.isNullaryOperator())
				return false;
			if (p.isBetweenOperator())
				return p.getValue() == null && p.getValueTo() == null;
			return p.getValue() == null && (p.getValues() == null || p.getValues().isEmpty());
		});
		for (FilterGroup child : new ArrayList<>(group.getGroups())) {
			pruneEmptyPredicates(child);
			if (child.isEmpty())
				group.getGroups().remove(child);
		}
	}

	private void markAdvancedOnlyIfComplex(FilterGroup root) {
		if (!root.getGroups().isEmpty() || root.getMatchMode() == MatchMode.ANY) {
			for (FilterPredicate p : root.getPredicates()) {
				p.setAdvancedOnly(true);
			}
		}
	}

	private void renderTree() {
		firstColumnCombo = null;
		body.getChildren().clear();
		body.appendChild(renderGroup(draftTree, null, 0));
		if (onLayoutChanged != null)
			onLayoutChanged.run();
	}

	private Div renderGroup(FilterGroup group, FilterGroup parent, int depth) {
		Div box = new Div();
		box.setSclass(depth == 0 ? "query-group-box root" : "query-group-box nested");

		// Group header: Match ALL / Match ANY | + Add rule | + Add group | Remove group
		Hlayout header = new Hlayout();
		header.setValign("middle");
		header.setSpacing("6px");
		header.setSclass("query-group-header");

		Listbox modeList = new Listbox();
		modeList.setMold("select");
		modeList.setRows(1);
		modeList.setSclass("saved-view-select");
		modeList.setWidth("155px");
		Listitem allItem = modeList.appendItem(Msg.getMsg(Env.getCtx(), "MatchAll"), MatchMode.ALL.name());
		allItem.setValue(MatchMode.ALL);
		Listitem anyItem = modeList.appendItem(Msg.getMsg(Env.getCtx(), "MatchAny"), MatchMode.ANY.name());
		anyItem.setValue(MatchMode.ANY);
		modeList.setSelectedItem(group.getMatchMode() == MatchMode.ANY ? anyItem : allItem);
		modeList.addEventListener(Events.ON_SELECT, e -> {
			Listitem si = modeList.getSelectedItem();
			if (si != null && si.getValue() instanceof MatchMode m) {
				group.setMatchMode(m);
			}
		});
		header.appendChild(modeList);

		Button addRule = new Button(Msg.getMsg(Env.getCtx(), "AddRule"));
		addRule.setIconSclass("z-icon-plus");
		addRule.setSclass("btn-small");
		addRule.addEventListener(Events.ON_CLICK, e -> {
			group.addPredicate(new FilterPredicate());
			renderTree();
		});
		header.appendChild(addRule);

		if (depth < 3) {
			Button addGroup = new Button(Msg.getMsg(Env.getCtx(), "AddGroup"));
			addGroup.setIconSclass("z-icon-indent");
			addGroup.setSclass("btn-small");
			addGroup.addEventListener(Events.ON_CLICK, e -> {
				FilterGroup child = new FilterGroup(
						group.getMatchMode() == MatchMode.ALL ? MatchMode.ANY : MatchMode.ALL);
				child.addPredicate(new FilterPredicate());
				group.addGroup(child);
				renderTree();
			});
			header.appendChild(addGroup);
		}

		if (parent != null) {
			Button removeGrp = new Button();
			removeGrp.setIconSclass("z-icon-trash");
			removeGrp.setSclass("btn-small saved-view-danger-btn");
			removeGrp.addEventListener(Events.ON_CLICK, e -> {
				parent.getGroups().remove(group);
				renderTree();
			});
			header.appendChild(removeGrp);
		}
		box.appendChild(header);

		Vlayout rulesBox = new Vlayout();
		rulesBox.setSpacing("4px");
		rulesBox.setSclass("query-group-rules");
		for (FilterPredicate p : new ArrayList<>(group.getPredicates())) {
			rulesBox.appendChild(renderRuleRow(group, p));
		}
		for (FilterGroup child : new ArrayList<>(group.getGroups())) {
			rulesBox.appendChild(renderGroup(child, group, depth + 1));
		}
		box.appendChild(rulesBox);
		return box;
	}

	private Hlayout renderRuleRow(FilterGroup parentGroup, FilterPredicate p) {
		Hlayout row = new Hlayout();
		row.setValign("middle");
		row.setSpacing("6px");
		row.setSclass("query-rule-row");
		ZKUpdateUtil.setHflex(row, "1");

		// 1. Tab selector (main tab + visible child tabs only, excluding hidden tabs)
		List<MTab> childTabs = dataSource.getVisibleChildTabs();
		Listbox tabList = new Listbox();
		tabList.setMold("select");
		tabList.setRows(1);
		tabList.setSclass("saved-view-select");
		tabList.setWidth("135px");
		Listitem mainTabItem = tabList.appendItem(dataSource.getTabName(), "");
		mainTabItem.setValue("");
		Listitem selectedTab = mainTabItem;
		for (MTab ct : childTabs) {
			Listitem li = tabList.appendItem(ct.getName(), ct.getAD_Tab_UU());
			li.setValue(ct.getAD_Tab_UU());
			if (!Util.isEmpty(p.getTabUU(), true) && p.getTabUU().equals(ct.getAD_Tab_UU()))
				selectedTab = li;
		}
		tabList.setSelectedItem(selectedTab);
		tabList.setVisible(!childTabs.isEmpty());
		row.appendChild(tabList);

		// 2. Column selector
		Combobox colCombo = new Combobox();
		colCombo.setWidth("210px");
		colCombo.setAutocomplete(true);
		colCombo.setAutodrop(true);
		if (firstColumnCombo == null) {
			firstColumnCombo = colCombo;
		}
		row.appendChild(colCombo);

		// 3. Operator selector (native <select> so it never clips inside scrollable headers)
		Listbox opList = new Listbox();
		opList.setMold("select");
		opList.setRows(1);
		opList.setSclass("saved-view-select");
		opList.setWidth("115px");
		row.appendChild(opList);

		// 4. Value & ValueTo editor host
		Div valueHost = new Div();
		ZKUpdateUtil.setHflex(valueHost, "1");
		Hlayout valLayout = new Hlayout();
		valLayout.setValign("middle");
		valLayout.setSpacing("4px");
		ZKUpdateUtil.setHflex(valLayout, "1");
		valueHost.appendChild(valLayout);
		row.appendChild(valueHost);

		Runnable rebuildEditors = () -> {
			valLayout.getChildren().clear();
			Listitem selOpItem = opList.getSelectedItem();
			String op = selOpItem != null && selOpItem.getValue() != null
					? selOpItem.getValue().toString()
					: FilterPredicate.OP_EQUAL;
			p.setOperator(op);
			boolean nullary = FilterPredicate.OP_IS_NULL.equals(op) || FilterPredicate.OP_IS_NOT_NULL.equals(op);
			if (nullary)
				return;

			boolean isBetween = FilterPredicate.OP_BETWEEN.equals(op);
			GridField field = Util.isEmpty(p.getTabUU(), true) ? dataSource.getFilterField(p.getColumnName()) : null;
			if (field != null) {
				WEditor ed1 = WebEditorFactory.getEditor(field, true);
				if (ed1 == null)
					ed1 = new WStringEditor(field);
				ed1.setReadWrite(true);
				if (p.getValue() != null)
					ed1.setValue(p.getValue());
				final WEditor ed1Ref = ed1;
				ed1.addValueChangeListener(ev -> {
					p.setValue(ev.getNewValue());
					p.setDisplayValue(resolveEditorDisplay(field, ed1Ref, ev.getNewValue()));
				});
				if (ed1.getComponent() instanceof org.zkoss.zul.Textbox tb1) {
					tb1.addEventListener(Events.ON_OK, ev -> {
						p.setValue(tb1.getValue());
						p.setDisplayValue(tb1.getValue());
						applyAndClose();
					});
				}
				if (ed1.getComponent() instanceof org.zkoss.zk.ui.HtmlBasedComponent h1)
					ZKUpdateUtil.setHflex(h1, "1");
				valLayout.appendChild(ed1.getComponent());

				if (isBetween) {
					WEditor ed2 = WebEditorFactory.getEditor(field, true);
					if (ed2 == null)
						ed2 = new WStringEditor(field);
					ed2.setReadWrite(true);
					if (p.getValueTo() != null)
						ed2.setValue(p.getValueTo());
					final WEditor ed2Ref = ed2;
					ed2.addValueChangeListener(ev -> {
						p.setValueTo(ev.getNewValue());
						p.setDisplayValueTo(resolveEditorDisplay(field, ed2Ref, ev.getNewValue()));
					});
					if (ed2.getComponent() instanceof org.zkoss.zul.Textbox tb2) {
						tb2.addEventListener(Events.ON_OK, ev -> {
							p.setValueTo(tb2.getValue());
							p.setDisplayValueTo(tb2.getValue());
							applyAndClose();
						});
					}
					if (ed2.getComponent() instanceof org.zkoss.zk.ui.HtmlBasedComponent h2)
						ZKUpdateUtil.setHflex(h2, "1");
					valLayout.appendChild(ed2.getComponent());
				}
			} else {
				Textbox t1 = new Textbox(p.getValue() != null ? p.getValue().toString() : "");
				ZKUpdateUtil.setHflex(t1, "1");
				t1.addEventListener(Events.ON_CHANGE, e -> {
					p.setValue(t1.getValue());
					p.setDisplayValue(t1.getValue());
				});
				t1.addEventListener(Events.ON_OK, e -> {
					p.setValue(t1.getValue());
					p.setDisplayValue(t1.getValue());
					applyAndClose();
				});
				valLayout.appendChild(t1);
				if (isBetween) {
					Textbox t2 = new Textbox(p.getValueTo() != null ? p.getValueTo().toString() : "");
					ZKUpdateUtil.setHflex(t2, "1");
					t2.addEventListener(Events.ON_CHANGE, e -> {
						p.setValueTo(t2.getValue());
						p.setDisplayValueTo(t2.getValue());
					});
					t2.addEventListener(Events.ON_OK, e -> {
						p.setValueTo(t2.getValue());
						p.setDisplayValueTo(t2.getValue());
						applyAndClose();
					});
					valLayout.appendChild(t2);
				}
			}
		};

		Runnable populateOperators = () -> {
			opList.getItems().clear();
			GridField field = Util.isEmpty(p.getTabUU(), true) ? dataSource.getFilterField(p.getColumnName()) : null;
			String[] ops = getOperatorsForField(field);
			String normOp = FilterPredicate.normalizeOperator(p.getOperator());
			Listitem selOp = null;
			for (String op : ops) {
				Listitem li = opList.appendItem(op.trim(), op);
				li.setValue(op);
				if (op.equals(normOp))
					selOp = li;
			}
			opList.setSelectedItem(selOp != null ? selOp : opList.getItemAtIndex(0));
			rebuildEditors.run();
		};

		Runnable populateColumns = () -> {
			colCombo.getItems().clear();
			Listitem tabSel = tabList.getSelectedItem();
			String tabUU = tabSel != null && tabSel.getValue() != null ? tabSel.getValue().toString() : "";
			p.setTabUU(Util.isEmpty(tabUU, true) ? null : tabUU);
			Comboitem selCol = null;
			if (Util.isEmpty(tabUU, true)) {
				List<GridField> fields = new ArrayList<>();
				java.util.Set<String> seenCols = new java.util.HashSet<>();
				for (GridField f : dataSource.getFilterFields()) {
					if (f == null || f.isEncrypted() || f.isEncryptedColumn() || f.isHeading()
							|| DisplayType.Button == f.getDisplayType() || f.isToolbarOnlyButton())
						continue;
					if (Util.isEmpty(f.getHeader(), true) || Util.isEmpty(f.getColumnName(), true))
						continue;
					if (!seenCols.add(f.getColumnName().toUpperCase()))
						continue;
					fields.add(f);
				}
				fields.sort(Comparator.comparing(GridField::getHeader, String.CASE_INSENSITIVE_ORDER));
				for (GridField f : fields) {
					Comboitem ci = colCombo.appendItem(f.getHeader());
					ci.setValue(f.getColumnName());
					if (f.getColumnName().equalsIgnoreCase(p.getColumnName()))
						selCol = ci;
				}
			} else {
				for (MTab ct : childTabs) {
					if (tabUU.equals(ct.getAD_Tab_UU())) {
						MTable tbl = MTable.get(Env.getCtx(), ct.getAD_Table_ID());
						if (tbl != null) {
							for (MColumn col : tbl.getColumns(false)) {
								if (!col.isActive() || col.isEncrypted())
									continue;
								String lbl = Msg.translate(Env.getCtx(), col.getColumnName());
								Comboitem ci = colCombo.appendItem(lbl);
								ci.setValue(col.getColumnName());
								if (col.getColumnName().equalsIgnoreCase(p.getColumnName()))
									selCol = ci;
							}
						}
						break;
					}
				}
			}
			if (selCol != null)
				colCombo.setSelectedItem(selCol);
			populateOperators.run();
		};

		tabList.addEventListener(Events.ON_SELECT, e -> {
			p.setColumnName(null);
			p.setValue(null);
			p.setValueTo(null);
			populateColumns.run();
		});
		Runnable applyColumnSelection = () -> {
			Comboitem si = colCombo.getSelectedItem();
			if (si == null && !Util.isEmpty(colCombo.getValue(), true)) {
				String typed = colCombo.getValue().trim();
				for (Comboitem item : colCombo.getItems()) {
					if (typed.equalsIgnoreCase(item.getLabel())) {
						colCombo.setSelectedItem(item);
						si = item;
						break;
					}
				}
			}
			if (si != null) {
				String newCol = (String) si.getValue();
				if (newCol != null && newCol.equalsIgnoreCase(p.getColumnName()))
					return;
				p.setColumnName(newCol);
				p.setInfoName(si.getLabel());
				p.setValue(null);
				p.setValueTo(null);
				// Default free-text columns to LIKE for natural search (never for lookups or multi-select)
				GridField selectedField = Util.isEmpty(p.getTabUU(), true)
						? dataSource.getFilterField(p.getColumnName()) : null;
				if (selectedField != null && isFreeTextDisplayType(selectedField.getDisplayType())) {
					p.setOperator(FilterPredicate.OP_LIKE);
				} else {
					p.setOperator(FilterPredicate.OP_EQUAL);
				}
				populateOperators.run();
			}
		};
		colCombo.addEventListener(Events.ON_SELECT, e -> applyColumnSelection.run());
		colCombo.addEventListener(Events.ON_CHANGE, e -> applyColumnSelection.run());
		opList.addEventListener(Events.ON_SELECT, e -> rebuildEditors.run());
		populateColumns.run();

		// 5. Remove rule button
		Button delBtn = new Button();
		delBtn.setIconSclass("z-icon-times");
		delBtn.setSclass("btn-small saved-view-danger-btn");
		delBtn.addEventListener(Events.ON_CLICK, e -> {
			parentGroup.getPredicates().remove(p);
			renderTree();
		});
		row.appendChild(delBtn);

		return row;
	}

	static boolean isFreeTextDisplayType(int dt) {
		return DisplayType.isText(dt)
				&& !DisplayType.isLookup(dt)
				&& !DisplayType.isChosenMultipleSelection(dt)
				&& !DisplayType.isEditableChosenMultipleSelection(dt)
				&& !DisplayType.isMultiID(dt)
				&& dt != DisplayType.RadiogroupList;
	}

	static String resolveLookupDisplay(GridField field, Object value) {
		if (value == null)
			return "";
		if (field != null && field.getLookup() != null) {
			int dt = field.getDisplayType();
			if (DisplayType.isChosenMultipleSelection(dt) || DisplayType.isMultiID(dt)) {
				String csv = String.valueOf(value).trim();
				if (csv.isEmpty())
					return "";
				boolean numericId = DisplayType.isMultiID(dt) || dt != DisplayType.ChosenMultipleSelectionList;
				StringBuilder sb = new StringBuilder();
				for (String rawTok : csv.split(",")) {
					String tok = rawTok.trim();
					if (tok.isEmpty())
						continue;
					Object key = tok;
					if (numericId) {
						try {
							key = Integer.valueOf(tok);
						} catch (NumberFormatException ignored) {
							key = tok;
						}
					}
					String disp = field.getLookup().getDisplay(key);
					if (Util.isEmpty(disp, true) && key instanceof Integer) {
						disp = field.getLookup().getDisplay(tok);
					}
					if (sb.length() > 0)
						sb.append(", ");
					sb.append(!Util.isEmpty(disp, true) ? disp : tok);
				}
				return sb.toString();
			}
			String disp = field.getLookup().getDisplay(value);
			if (!Util.isEmpty(disp, true))
				return disp;
		}
		return "";
	}

	private static String resolveEditorDisplay(GridField field, WEditor editor, Object value) {
		if (value == null)
			return "";
		String lookupDisp = resolveLookupDisplay(field, value);
		if (!Util.isEmpty(lookupDisp, true))
			return lookupDisp;
		if (editor != null) {
			String edDisp = editor.getDisplay();
			if (!Util.isEmpty(edDisp, true))
				return edDisp;
		}
		return String.valueOf(value);
	}

	private static String[] getOperatorsForField(GridField field) {
		if (field == null) {
			return new String[] {
					FilterPredicate.OP_EQUAL, FilterPredicate.OP_NOT_EQUAL,
					FilterPredicate.OP_GREATER, FilterPredicate.OP_GREATER_EQUAL,
					FilterPredicate.OP_LESS, FilterPredicate.OP_LESS_EQUAL,
					FilterPredicate.OP_LIKE, FilterPredicate.OP_NOT_LIKE,
					FilterPredicate.OP_BETWEEN, FilterPredicate.OP_IS_NULL, FilterPredicate.OP_IS_NOT_NULL
			};
		}
		int dt = field.getDisplayType();
		if (isFreeTextDisplayType(dt)) {
			return new String[] {
					FilterPredicate.OP_LIKE, FilterPredicate.OP_NOT_LIKE,
					FilterPredicate.OP_EQUAL, FilterPredicate.OP_NOT_EQUAL,
					FilterPredicate.OP_IS_NULL, FilterPredicate.OP_IS_NOT_NULL
			};
		}
		if (DisplayType.isNumeric(dt) || DisplayType.isDate(dt)) {
			return new String[] {
					FilterPredicate.OP_EQUAL, FilterPredicate.OP_NOT_EQUAL,
					FilterPredicate.OP_GREATER, FilterPredicate.OP_GREATER_EQUAL,
					FilterPredicate.OP_LESS, FilterPredicate.OP_LESS_EQUAL,
					FilterPredicate.OP_BETWEEN, FilterPredicate.OP_IS_NULL, FilterPredicate.OP_IS_NOT_NULL
			};
		}
		// ID / Lookup / List / YesNo / Multi-select
		return new String[] {
				FilterPredicate.OP_EQUAL, FilterPredicate.OP_NOT_EQUAL,
				FilterPredicate.OP_IS_NULL, FilterPredicate.OP_IS_NOT_NULL
		};
	}
}
