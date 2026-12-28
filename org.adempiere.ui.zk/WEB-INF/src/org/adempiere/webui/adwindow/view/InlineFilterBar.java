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
import java.util.Map;
import java.util.function.Consumer;

import org.adempiere.webui.component.Button;
import org.adempiere.webui.component.Label;
import org.adempiere.webui.component.Textbox;
import org.adempiere.webui.util.ZKUpdateUtil;
import org.compiere.model.GridField;
import org.compiere.util.DisplayType;
import org.compiere.util.Env;
import org.compiere.util.Msg;
import org.compiere.util.Util;
import org.idempiere.view.FilterGroup;
import org.idempiere.view.FilterPredicate;
import org.idempiere.view.SavedViewQueryCompiler;
import org.zkoss.zk.ui.event.Events;
import org.zkoss.zk.ui.event.InputEvent;
import org.zkoss.zk.ui.event.KeyEvent;
import org.zkoss.zk.ui.event.OpenEvent;
import org.zkoss.zk.ui.util.Clients;
import org.zkoss.zul.Div;
import org.zkoss.zul.Hlayout;
import org.zkoss.zul.Popup;
import org.zkoss.zul.Span;
import org.zkoss.zul.Vlayout;

/**
 * Compact inline filter controls mounted inside {@link SavedViewBar}'s single row.
 * Hosts interactive {@code MQuery}-backed filter chips, {@code + Add Filter} field picker,
 * and {@code Advanced} toggle. Also provides the optional High Volume prompt banner.
 */
public class InlineFilterBar extends Div {

	private static final long serialVersionUID = 1L;

	private final IViewDataSource dataSource;
	private final Div chipsContainer;
	private final Button btnAddFilter;
	private final Button btnAdvanced;
	private final Popup fieldPickerPopup;
	private final FilterChipPopover chipPopover;
	private final Div highVolumeBanner;

	private FilterGroup filterTree = new FilterGroup();
	private String groupByColumn;
	private Consumer<FilterGroup> onFilterTreeChanged;
	private Runnable onToggleAdvanced;
	private Runnable onClearGroupBy;
	private Runnable onLoadAll;
	private Runnable onNewRecord;

	public InlineFilterBar(IViewDataSource dataSource) {
		this.dataSource = dataSource;
		setSclass("inline-filter-bar-inline");

		Div bar = new Div();
		bar.setSclass("inline-filter-bar");
		appendChild(bar);

		// Interactive filter chips
		chipsContainer = new Div();
		chipsContainer.setSclass("filter-chips-container");
		bar.appendChild(chipsContainer);

		Div actions = new Div();
		actions.setSclass("inline-filter-actions");
		bar.appendChild(actions);

		// + Add filter
		btnAddFilter = new Button(Msg.getMsg(Env.getCtx(), "AddFilter"));
		btnAddFilter.setIconSclass("z-icon-plus");
		btnAddFilter.setSclass("filter-bar-btn");
		btnAddFilter.addEventListener(Events.ON_CLICK, e -> openFieldPicker());
		// Typing printable characters while Add Filter is focused opens the column picker and captures input
		btnAddFilter.setWidgetListener("onBind",
				"if(!this._savedViewKeyBound){this._savedViewKeyBound=true;var w=this;jq(this.$n()).on('keydown.svQuickType',function(e){"
						+ "if(e.ctrlKey||e.metaKey||e.altKey)return;"
						+ "var k=e.key;"
						+ "if(!k||k.length!==1||k===' ')return;"
						+ "e.preventDefault();e.stopPropagation();"
						+ "if(w._openingPicker){w._pendingExtra=(w._pendingExtra||'')+k;return;}"
						+ "w._openingPicker=true;w._pendingExtra='';"
						+ "zAu.send(new zk.Event(w,'onQuickTypeFilter',{ch:k},{toServer:true}));"
						+ "});}");
		btnAddFilter.addEventListener("onQuickTypeFilter", e -> {
			String ch = "";
			if (e.getData() instanceof Map<?, ?> m && m.get("ch") != null) {
				ch = m.get("ch").toString();
			}
			openFieldPicker(ch);
		});
		actions.appendChild(btnAddFilter);

		// Advanced toggle
		btnAdvanced = new Button(Msg.getMsg(Env.getCtx(), "Advanced"));
		btnAdvanced.setIconSclass("z-icon-sliders");
		btnAdvanced.setSclass("filter-bar-btn");
		btnAdvanced.setTooltiptext("Ctrl+Shift+F");
		btnAdvanced.addEventListener(Events.ON_CLICK, e -> {
			if (onToggleAdvanced != null)
				onToggleAdvanced.run();
		});
		actions.appendChild(btnAdvanced);

		fieldPickerPopup = new Popup();
		fieldPickerPopup.setSclass("saved-view-popover field-picker-popover");
		fieldPickerPopup.addEventListener(Events.ON_OPEN, e -> {
			if (e instanceof OpenEvent oe && !oe.isOpen()) {
				resetAddFilterQuickTypeState();
			}
		});
		appendChild(fieldPickerPopup);

		chipPopover = new FilterChipPopover();
		appendChild(chipPopover);

		// High Volume deferred load banner (rendered below the single row when visible)
		highVolumeBanner = new Div();
		highVolumeBanner.setSclass("high-volume-banner");
		highVolumeBanner.setVisible(false);
		Hlayout hvRow = new Hlayout();
		hvRow.setValign("middle");
		hvRow.setSpacing("10px");
		Span infoIcon = new Span();
		infoIcon.setSclass("z-icon-info-circle");
		hvRow.appendChild(infoIcon);
		Label hvLbl = new Label(Msg.getMsg(Env.getCtx(), "HighVolumePrompt"));
		ZKUpdateUtil.setHflex(hvLbl, "1");
		hvRow.appendChild(hvLbl);

		Button btnLoadAll = new Button(Msg.getMsg(Env.getCtx(), "LoadAll"));
		btnLoadAll.setSclass("btn-small");
		btnLoadAll.addEventListener(Events.ON_CLICK, e -> {
			if (onLoadAll != null)
				onLoadAll.run();
		});
		hvRow.appendChild(btnLoadAll);

		if (dataSource.isAllowCreateNew()) {
			Button btnNew = new Button(Msg.getMsg(Env.getCtx(), "New"));
			btnNew.setIconSclass("z-icon-plus");
			btnNew.setSclass("btn-small saved-view-primary-btn");
			btnNew.addEventListener(Events.ON_CLICK, e -> {
				if (onNewRecord != null)
					onNewRecord.run();
			});
			hvRow.appendChild(btnNew);
		}
		highVolumeBanner.appendChild(hvRow);
	}

	public Div getHighVolumeBanner() {
		return highVolumeBanner;
	}

	public void setOnFilterTreeChanged(Consumer<FilterGroup> onFilterTreeChanged) {
		this.onFilterTreeChanged = onFilterTreeChanged;
	}

	public void setOnToggleAdvanced(Runnable onToggleAdvanced) {
		this.onToggleAdvanced = onToggleAdvanced;
	}

	public void setOnClearGroupBy(Runnable onClearGroupBy) {
		this.onClearGroupBy = onClearGroupBy;
	}

	public void setGroupByColumn(String columnName) {
		this.groupByColumn = columnName;
		renderFilterTree(this.filterTree);
	}

	public void setOnLoadAll(Runnable onLoadAll) {
		this.onLoadAll = onLoadAll;
	}

	public void setOnNewRecord(Runnable onNewRecord) {
		this.onNewRecord = onNewRecord;
	}

	public void focusAddFilter() {
		String uuid = btnAddFilter.getUuid();
		Clients.evalJavaScript("setTimeout(function(){var w=zk.Widget.$('" + uuid
				+ "');if(w&&w.$n()){try{w.$n().focus();}catch(e){}}},0);");
	}

	private void resetAddFilterQuickTypeState() {
		String uuid = btnAddFilter.getUuid();
		Clients.evalJavaScript("var w=zk.Widget.$('" + uuid
				+ "');if(w){w._openingPicker=false;w._pendingExtra='';}");
	}

	public void setHighVolumeBannerVisible(boolean visible) {
		highVolumeBanner.setVisible(visible);
	}

	public void setAdvancedExpanded(boolean expanded) {
		btnAdvanced.setSclass(expanded ? "filter-bar-btn active" : "filter-bar-btn");
	}

	public void renderFilterTree(FilterGroup tree) {
		this.filterTree = tree != null ? tree : new FilterGroup();
		chipsContainer.getChildren().clear();

		// Complex nested/OR group renders as a single summary chip, while keeping History chips visible
		boolean hasComplexRoot = !filterTree.getGroups().isEmpty()
				|| filterTree.getMatchMode() == FilterGroup.MatchMode.ANY;

		if (hasComplexRoot) {
			Div advChip = new Div();
			advChip.setSclass("filter-chip filter-chip-advanced");
			Label lbl = new Label(SavedViewQueryCompiler.summarizeGroup(Env.getCtx(), filterTree));
			lbl.setSclass("filter-chip-label");
			lbl.addEventListener(Events.ON_CLICK, e -> {
				if (onToggleAdvanced != null)
					onToggleAdvanced.run();
			});
			advChip.appendChild(lbl);

			Span close = new Span();
			close.setSclass("z-icon-times filter-chip-remove");
			close.addEventListener(Events.ON_CLICK, e -> {
				e.stopPropagation();
				filterTree = new FilterGroup();
				if (onFilterTreeChanged != null)
					onFilterTreeChanged.accept(filterTree);
			});
			advChip.appendChild(close);
			chipsContainer.appendChild(advChip);

			for (FilterPredicate p : filterTree.getPredicates()) {
				if (FilterPredicate.OP_HISTORY.equals(FilterPredicate.normalizeOperator(p.getOperator()))) {
					chipsContainer.appendChild(createPredicateChip(p));
				}
			}
			appendGroupByChipIfSet();
			return;
		}

		int advancedCount = 0;
		for (FilterPredicate p : filterTree.getPredicates()) {
			if (p.isAdvancedOnly() || !Util.isEmpty(p.getTabUU(), true)
					|| FilterPredicate.OP_RAW_SQL.equals(FilterPredicate.normalizeOperator(p.getOperator()))) {
				advancedCount++;
				continue;
			}
			chipsContainer.appendChild(createPredicateChip(p));
		}

		if (advancedCount > 0) {
			Div advChip = new Div();
			advChip.setSclass("filter-chip filter-chip-advanced");
			Label lbl = new Label(Msg.getMsg(Env.getCtx(), "Advanced") + ": " + advancedCount);
			lbl.setSclass("filter-chip-label");
			lbl.addEventListener(Events.ON_CLICK, e -> {
				if (onToggleAdvanced != null)
					onToggleAdvanced.run();
			});
			advChip.appendChild(lbl);
			Span close = new Span();
			close.setSclass("z-icon-times filter-chip-remove");
			close.addEventListener(Events.ON_CLICK, e -> {
				e.stopPropagation();
				filterTree.getPredicates().removeIf(p -> p.isAdvancedOnly()
						|| !Util.isEmpty(p.getTabUU(), true)
						|| FilterPredicate.OP_RAW_SQL.equals(FilterPredicate.normalizeOperator(p.getOperator())));
				if (onFilterTreeChanged != null)
					onFilterTreeChanged.accept(filterTree);
			});
			advChip.appendChild(close);
			chipsContainer.appendChild(advChip);
		}
		appendGroupByChipIfSet();
	}

	private void appendGroupByChipIfSet() {
		if (Util.isEmpty(groupByColumn, true))
			return;
		GridField gf = dataSource.getField(groupByColumn);
		String colLabel = gf != null && !Util.isEmpty(gf.getHeader(), true) ? gf.getHeader() : groupByColumn;

		Div chip = new Div();
		chip.setSclass("filter-chip filter-chip-group");
		Label lbl = new Label(Msg.getMsg(Env.getCtx(), "SavedViewGroupBy") + ": " + colLabel);
		lbl.setSclass("filter-chip-label");
		chip.appendChild(lbl);

		Span remove = new Span();
		remove.setSclass("z-icon-times filter-chip-remove");
		remove.addEventListener(Events.ON_CLICK, e -> {
			e.stopPropagation();
			if (onClearGroupBy != null)
				onClearGroupBy.run();
		});
		chip.appendChild(remove);
		chipsContainer.appendChild(chip);
	}

	/**
	 * Programmatically open the filter popover for a column (e.g. from GridView column menu).
	 */
	public void openFilterForColumn(String columnName) {
		GridField field = dataSource.getField(columnName);
		if (field == null)
			return;
		FilterPredicate existing = null;
		for (FilterPredicate p : filterTree.getPredicates()) {
			if (columnName.equalsIgnoreCase(p.getColumnName()) && Util.isEmpty(p.getTabUU(), true)) {
				existing = p;
				break;
			}
		}
		final FilterPredicate exRef = existing;
		chipPopover.openForField(btnAddFilter, field, existing, updated -> {
			if (exRef != null) {
				filterTree.getPredicates().removeIf(x -> exRef.getId().equals(x.getId()));
			}
			filterTree.addPredicate(updated);
			if (onFilterTreeChanged != null)
				onFilterTreeChanged.accept(filterTree);
		}, () -> {
			if (exRef != null) {
				filterTree.removePredicateById(exRef.getId());
				if (onFilterTreeChanged != null)
					onFilterTreeChanged.accept(filterTree);
			}
		});
	}

	public void openFieldPicker() {
		openFieldPicker(null);
	}

	public void openFieldPicker(String initialText) {
		fieldPickerPopup.getChildren().clear();
		Vlayout content = new Vlayout();
		content.setSpacing("6px");
		content.setSclass("saved-view-popover-content");

		Textbox search = new Textbox();
		search.setPlaceholder(Msg.translate(Env.getCtx(), "AD_Column_ID") + "...");
		search.setClientAttribute("type", "search");
		search.setClientAttribute("autocomplete", "off");
		search.setClientAttribute("data-1p-ignore", "true");
		search.setClientAttribute("data-lpignore", "true");
		search.setClientAttribute("data-bwignore", "true");
		search.setClientAttribute("data-form-type", "other");
		search.setClientAttribute("data-protonpass-ignore", "true");
		search.setCtrlKeys("#down#up");
		if (!Util.isEmpty(initialText, false)) {
			search.setValue(initialText);
		}
		ZKUpdateUtil.setHflex(search, "1");
		content.appendChild(search);

		Vlayout list = new Vlayout();
		list.setSclass("field-picker-list");
		list.setSpacing("2px");
		content.appendChild(list);

		List<GridField> activeCandidates = new ArrayList<>();
		List<Button> activeButtons = new ArrayList<>();
		int[] activeIdx = { -1 };

		Consumer<GridField> selectField = f -> {
			resetAddFilterQuickTypeState();
			fieldPickerPopup.close();
			chipPopover.openForField(btnAddFilter, f, null, added -> {
				filterTree.addPredicate(added);
				if (onFilterTreeChanged != null)
					onFilterTreeChanged.accept(filterTree);
			}, null);
		};

		Consumer<Integer> setActiveIndex = newIdx -> {
			if (activeButtons.isEmpty()) {
				activeIdx[0] = -1;
				return;
			}
			int clamped = Math.max(0, Math.min(activeButtons.size() - 1, newIdx));
			if (activeIdx[0] >= 0 && activeIdx[0] < activeButtons.size()) {
				activeButtons.get(activeIdx[0]).setSclass("field-picker-item");
			}
			activeIdx[0] = clamped;
			Button activeBtn = activeButtons.get(clamped);
			activeBtn.setSclass("field-picker-item is-active");
			Clients.evalJavaScript("var w=zk.Widget.$('" + activeBtn.getUuid()
					+ "');if(w&&w.$n()&&w.$n().scrollIntoView){w.$n().scrollIntoView({block:'nearest'});}");
		};

		Runnable populate = () -> {
			list.getChildren().clear();
			activeCandidates.clear();
			activeButtons.clear();
			activeIdx[0] = -1;
			String term = search.getValue() != null ? search.getValue().trim().toLowerCase() : "";
			for (GridField f : dataSource.getFields()) {
				if (f == null || f.isEncrypted() || f.isEncryptedColumn() || f.isHeading()
						|| DisplayType.Button == f.getDisplayType()
						|| f.isToolbarOnlyButton())
					continue;
				if (!f.isDisplayed() && !f.isDisplayedGrid() && !f.isSelectionColumn()
						&& !SavedViewQueryCompiler.isIdentifier(f))
					continue;
				String header = f.getHeader();
				if (Util.isEmpty(header, true))
					continue;
				if (!term.isEmpty() && !header.toLowerCase().contains(term)
						&& !f.getColumnName().toLowerCase().contains(term))
					continue;
				activeCandidates.add(f);
			}
			activeCandidates.sort(Comparator.comparing((GridField f) -> !f.isSelectionColumn())
					.thenComparing(GridField::getHeader, String.CASE_INSENSITIVE_ORDER));
			for (int i = 0; i < activeCandidates.size(); i++) {
				final GridField f = activeCandidates.get(i);
				Button item = new Button(f.getHeader());
				item.setSclass(i == 0 ? "field-picker-item is-active" : "field-picker-item");
				ZKUpdateUtil.setHflex(item, "1");
				item.addEventListener(Events.ON_CLICK, e -> selectField.accept(f));
				activeButtons.add(item);
				list.appendChild(item);
			}
			if (!activeButtons.isEmpty()) {
				activeIdx[0] = 0;
			}
		};

		search.addEventListener(Events.ON_CHANGING, e -> {
			search.setValue(((InputEvent) e).getValue());
			populate.run();
		});
		search.addEventListener(Events.ON_OK, e -> {
			if (activeIdx[0] >= 0 && activeIdx[0] < activeCandidates.size()) {
				selectField.accept(activeCandidates.get(activeIdx[0]));
			}
		});
		search.addEventListener(Events.ON_CTRL_KEY, e -> {
			if (!(e instanceof KeyEvent ke))
				return;
			if (ke.getKeyCode() == KeyEvent.DOWN) {
				setActiveIndex.accept(activeIdx[0] < 0 ? 0 : activeIdx[0] + 1);
			} else if (ke.getKeyCode() == KeyEvent.UP) {
				setActiveIndex.accept(activeIdx[0] <= 0 ? 0 : activeIdx[0] - 1);
			}
		});
		search.addEventListener(Events.ON_CANCEL, e -> {
			resetAddFilterQuickTypeState();
			fieldPickerPopup.close();
			focusAddFilter();
		});
		populate.run();

		fieldPickerPopup.appendChild(content);
		fieldPickerPopup.open(btnAddFilter, "after_start");
		String searchUuid = search.getUuid();
		String btnUuid = btnAddFilter.getUuid();
		Clients.evalJavaScript("setTimeout(function(){"
				+ "var bw=zk.Widget.$('" + btnUuid + "');"
				+ "var sw=zk.Widget.$('" + searchUuid + "');"
				+ "var inp=sw?sw.$n():null;"
				+ "if(inp){"
				+ "var extra=(bw&&bw._pendingExtra)?bw._pendingExtra:'';"
				+ "if(extra){inp.value=(inp.value||'')+extra;zAu.send(new zk.Event(sw,'onChanging',{value:inp.value,start:inp.value.length},{toServer:true}));}"
				+ "inp.focus();"
				+ "var len=(inp.value||'').length;"
				+ "try{inp.setSelectionRange(len,len);}catch(e){}"
				+ "}"
				+ "if(bw){bw._openingPicker=false;bw._pendingExtra='';}"
				+ "},0);");
	}

	private Div createPredicateChip(FilterPredicate p) {
		Div chip = new Div();
		chip.setSclass("filter-chip");

		String op = FilterPredicate.normalizeOperator(p.getOperator());
		boolean isHistory = FilterPredicate.OP_HISTORY.equals(op);
		String name = isHistory ? Msg.getMsg(Env.getCtx(), "History")
				: (!Util.isEmpty(p.getInfoName(), true) ? p.getInfoName() : p.getColumnName());
		String valText;
		if (isHistory) {
			String rawVal = p.getValue() != null ? p.getValue().toString() : "";
			valText = !Util.isEmpty(rawVal, true) ? Msg.getMsg(Env.getCtx(), rawVal) : p.getDisplayValue();
		} else {
			valText = !Util.isEmpty(p.getDisplayValue(), true) ? p.getDisplayValue()
					: (p.getValue() != null ? p.getValue().toString() : p.getOperator());
		}
		String prefix = (FilterPredicate.OP_EQUAL.equals(op) || FilterPredicate.OP_IN.equals(op)
				|| FilterPredicate.OP_DATE_PRESET.equals(op) || isHistory
				|| FilterPredicate.OP_BETWEEN.equals(op)) ? ": " : " " + op.trim() + " ";

		Label lbl = new Label(name + prefix + valText);
		lbl.setSclass("filter-chip-label");
		lbl.setTooltiptext(name + prefix + valText);
		lbl.addEventListener(Events.ON_CLICK, e -> {
			if (isHistory) {
				if (onToggleAdvanced != null)
					onToggleAdvanced.run();
				return;
			}
			GridField field = dataSource.getField(p.getColumnName());
			if (field != null) {
				chipPopover.openForField(chip, field, p, updated -> {
					filterTree.removePredicateById(p.getId());
					filterTree.addPredicate(updated);
					if (onFilterTreeChanged != null)
						onFilterTreeChanged.accept(filterTree);
				}, () -> {
					filterTree.removePredicateById(p.getId());
					if (onFilterTreeChanged != null)
						onFilterTreeChanged.accept(filterTree);
				});
			}
		});
		chip.appendChild(lbl);

		Span remove = new Span();
		remove.setSclass("z-icon-times filter-chip-remove");
		remove.addEventListener(Events.ON_CLICK, e -> {
			e.stopPropagation();
			filterTree.removePredicateById(p.getId());
			if (onFilterTreeChanged != null)
				onFilterTreeChanged.accept(filterTree);
		});
		chip.appendChild(remove);
		return chip;
	}
}
