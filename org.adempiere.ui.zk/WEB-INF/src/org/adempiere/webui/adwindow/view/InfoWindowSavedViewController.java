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
import java.util.List;
import java.util.Map;

import org.adempiere.webui.component.Button;
import org.adempiere.webui.component.Checkbox;
import org.adempiere.webui.component.Label;
import org.adempiere.webui.component.WListbox;
import org.adempiere.webui.component.Window;
import org.adempiere.webui.info.InfoWindow;
import org.adempiere.webui.window.Dialog;
import org.compiere.minigrid.ColumnInfo;
import org.compiere.model.GridField;
import org.compiere.model.MUserQuery;
import org.compiere.model.MUserQuery.ShareScope;
import org.compiere.util.Env;
import org.compiere.util.Msg;
import org.compiere.util.Util;
import org.idempiere.db.util.SQLFragment;
import org.idempiere.view.FilterGroup;
import org.idempiere.view.FilterGroup.MatchMode;
import org.idempiere.view.FilterPredicate;
import org.idempiere.view.SavedViewConfig;
import org.idempiere.view.SavedViewConfig.ColumnConfig;
import org.idempiere.view.SavedViewConfig.ParameterValue;
import org.idempiere.view.SavedViewQueryCompiler;
import org.zkoss.zk.ui.event.Events;
import org.zkoss.zk.ui.util.Clients;
import org.zkoss.zul.Div;
import org.zkoss.zul.Hlayout;
import org.zkoss.zul.Listheader;
import org.zkoss.zul.Span;
import org.zkoss.zul.Vlayout;

/**
 * Coordinates the Unified Saved Views experience for an {@link InfoWindow} ({@code AD_InfoWindow}):
 * compact {@link SavedViewBar} (Saved Views dropdown, removable Group By &amp; Advanced filter chips,
 * {@code Advanced} query builder respecting {@code AD_InfoColumn.IsQueryCriteria}, layout switcher,
 * View Settings, Save View), active {@link IViewLayoutRenderer} (Table + Server-side Group By or
 * OSGi plugin layout), {@code parameterGrid} state persistence, and column visibility customization.
 *
 * <p>Intentionally omits {@code All records} and {@code + Add Filter} because {@link InfoWindow}
 * already provides its own query parameter panel and Reset button.</p>
 */
public class InfoWindowSavedViewController {

	private final InfoWindow infoWindow;
	private final InfoWindowViewDataSource dataSource;

	private final Vlayout headerContainer;
	private final SavedViewBar savedViewBar;
	private final Div inlineSlot;
	private final Div chipsContainer;
	private final Button btnAdvanced;
	private final AdvancedQueryBuilderPanel advancedBuilder;
	private final Div rendererHost;

	private MUserQuery[] views = new MUserQuery[0];
	private MUserQuery activeView;
	private String activeLayout = SavedViewConfig.LAYOUT_TABLE;
	private SavedViewConfig currentConfig = new SavedViewConfig();
	private FilterGroup activeFilterTree = new FilterGroup();
	private boolean dirty;
	private boolean applyingView;
	private IViewLayoutRenderer activeRenderer;

	public InfoWindowSavedViewController(InfoWindow infoWindow) {
		this.infoWindow = infoWindow;
		this.dataSource = new InfoWindowViewDataSource(infoWindow);

		this.headerContainer = new Vlayout();
		this.headerContainer.setSpacing("0px");
		this.headerContainer.setSclass("saved-views-header info-saved-views-header");

		this.savedViewBar = new SavedViewBar(dataSource);
		this.savedViewBar.setShowAllRecordsPill(false);
		this.savedViewBar.setCloseButtonVisible(false);

		this.inlineSlot = new Div();
		this.inlineSlot.setSclass("inline-filter-bar");

		this.chipsContainer = new Div();
		this.chipsContainer.setSclass("filter-chips-container");
		this.inlineSlot.appendChild(chipsContainer);

		Div actions = new Div();
		actions.setSclass("inline-filter-actions");
		this.btnAdvanced = new Button(Msg.getMsg(Env.getCtx(), "Advanced"));
		this.btnAdvanced.setIconSclass("z-icon-sliders");
		this.btnAdvanced.setSclass("filter-bar-btn");
		this.btnAdvanced.addEventListener(Events.ON_CLICK, e -> toggleAdvancedBuilder());
		this.btnAdvanced.setVisible(dataSource.getFilterFields().length > 0);
		actions.appendChild(btnAdvanced);
		this.inlineSlot.appendChild(actions);

		this.advancedBuilder = new AdvancedQueryBuilderPanel(dataSource);

		this.savedViewBar.setInlineFilterComponent(inlineSlot);
		this.headerContainer.appendChild(savedViewBar);
		this.headerContainer.appendChild(advancedBuilder);

		this.rendererHost = new Div();
		this.rendererHost.setSclass("saved-view-renderer-host");
		this.rendererHost.setVisible(false);

		wireListeners();
		reloadSavedViews();
	}

	private void wireListeners() {
		savedViewBar.setOnSelectView(this::selectSavedView);
		savedViewBar.setOnSelectLayout(this::switchLayout);
		savedViewBar.setOnCustomizeColumns(this::openCustomizeColumns);
		savedViewBar.setOnSaveView(this::saveView);
		savedViewBar.setOnDeleteView(this::deleteActiveView);
		savedViewBar.setSettingsProvider((cfg, onChanged) -> {
			IViewLayoutRenderer renderer = ensureActiveRenderer();
			if (renderer != null) {
				return renderer.createSettingsPanel(cfg, () -> {
					renderChips();
					updateStateAfterChange();
					if (onChanged != null)
						onChanged.run();
					syncRendererHostVisibility();
					refreshActiveRenderer();
				});
			}
			return null;
		});

		advancedBuilder.setOnApply(tree -> {
			this.activeFilterTree = tree != null ? tree : new FilterGroup();
			setAdvancedExpanded(false);
			renderChips();
			updateStateAfterChange();
			executeCompiledFilter();
			resizeInfoContent();
		});
		advancedBuilder.setOnClose(() -> {
			setAdvancedExpanded(false);
			resizeInfoContent();
		});
		advancedBuilder.setOnLayoutChanged(this::resizeInfoContent);
	}

	public Vlayout getHeaderContainer() {
		return headerContainer;
	}

	public Div getRendererHost() {
		return rendererHost;
	}

	public InfoWindowViewDataSource getDataSource() {
		return dataSource;
	}

	public MUserQuery getActiveView() {
		return activeView;
	}

	/**
	 * Apply the default saved view on open (typically in standalone InfoWindow mode
	 * when no pre-filled {@code queryValue} was supplied).
	 * @return true if a default view was found and applied
	 */
	public boolean applyDefaultSavedViewIfPresent() {
		MUserQuery def = dataSource.getDefaultSavedView();
		if (def == null)
			return false;
		selectSavedView(def);
		return true;
	}

	/**
	 * Reload saved views accessible to the current user for this InfoWindow.
	 */
	public void reloadSavedViews() {
		this.views = dataSource.loadSavedViews();
		syncSavedViewBar();
	}

	/**
	 * Called by {@link InfoWindow#valueChange} when the user changes a {@code parameterGrid} editor.
	 */
	public void onParameterChanged() {
		if (applyingView)
			return;
		btnAdvanced.setVisible(dataSource.getFilterFields().length > 0);
		updateStateAfterChange();
	}

	/**
	 * Called by {@link InfoWindow#resetParameters()} when the user clicks the Reset button.
	 */
	public void onParametersReset() {
		if (applyingView)
			return;
		this.activeView = null;
		this.activeLayout = SavedViewConfig.LAYOUT_TABLE;
		this.currentConfig = new SavedViewConfig();
		this.activeFilterTree = new FilterGroup();
		this.dirty = false;
		infoWindow.setSavedViewFilter(null);
		advancedBuilder.setVisible(false);
		setAdvancedExpanded(false);
		dataSource.applyColumnConfigs(null);
		renderChips();
		syncRendererHostVisibility();
		refreshActiveRenderer();
		syncSavedViewBar();
	}

	/**
	 * Called by {@link InfoWindow} after {@code executeQuery()} / {@code onQueryCallback()} finishes,
	 * ensuring active grouped/plugin layouts and column overrides stay synchronized.
	 */
	public void onQueryExecuted() {
		if (currentConfig.getColumns() != null && !currentConfig.getColumns().isEmpty()) {
			dataSource.applyColumnConfigs(currentConfig.getColumns());
		}
		if (isCustomOrGroupedLayout()) {
			syncRendererHostVisibility();
			refreshActiveRenderer();
		}
	}

	/**
	 * Select a saved view, or pass {@code null} to reset back to default parameters and layout.
	 * @param view saved view or null
	 */
	public void selectSavedView(MUserQuery view) {
		this.applyingView = true;
		try {
			this.activeView = view;
			this.dirty = false;
			if (view == null) {
				this.activeLayout = SavedViewConfig.LAYOUT_TABLE;
				this.currentConfig = new SavedViewConfig();
				this.activeFilterTree = new FilterGroup();
				dataSource.applyParameterValues(null, null);
				dataSource.applyColumnConfigs(null);
			} else {
				this.activeLayout = view.getEffectiveViewLayout();
				this.currentConfig = view.getSavedViewConfig();
				try {
					this.activeFilterTree = SavedViewQueryCompiler.parseUserQuery(view, dataSource.getHiddenChildTabUUs());
				} catch (IllegalArgumentException ex) {
					Clients.showNotification(ex.getMessage(), Clients.NOTIFICATION_TYPE_WARNING,
							savedViewBar, "bottom_center", 3500);
					this.activeFilterTree = new FilterGroup();
				}
				dataSource.applyParameterValues(currentConfig.getParameterValues(), currentConfig.getMatchAllCriteria());
			}
			advancedBuilder.setVisible(false);
			setAdvancedExpanded(false);
			renderChips();
			syncSavedViewBar();
		} finally {
			this.applyingView = false;
		}

		executeCompiledFilter();

		if (!Util.isEmpty(currentConfig.getSortColumn(), true)) {
			dataSource.applySort(currentConfig.getSortColumn(), currentConfig.isSortAscending());
		}
		if (currentConfig.getColumns() != null && !currentConfig.getColumns().isEmpty()) {
			dataSource.applyColumnConfigs(currentConfig.getColumns());
		}

		activateLayoutRenderer(activeLayout);
	}

	public void toggleAdvancedBuilder() {
		boolean show = !advancedBuilder.isVisible();
		if (show) {
			advancedBuilder.openWith(activeFilterTree);
		} else {
			advancedBuilder.setVisible(false);
		}
		setAdvancedExpanded(show);
		resizeInfoContent();
	}

	private void resizeInfoContent() {
		org.zkoss.zk.ui.Component shell = headerContainer.getParent();
		if (shell != null) {
			Clients.resize(shell);
		} else {
			WListbox contentPanel = infoWindow.getInfoContentPanel();
			if (contentPanel != null && contentPanel.isVisible()) {
				Clients.resize(contentPanel);
			}
		}
	}

	private void setAdvancedExpanded(boolean expanded) {
		btnAdvanced.setSclass(expanded ? "filter-bar-btn active" : "filter-bar-btn");
	}

	public void switchLayout(String layoutId) {
		String normalized = Util.isEmpty(layoutId, true) ? SavedViewConfig.LAYOUT_TABLE : layoutId.trim().toLowerCase();
		if (normalized.equalsIgnoreCase(activeLayout))
			return;
		this.activeLayout = normalized;
		updateStateAfterChange();
		activateLayoutRenderer(normalized);
	}

	public IViewLayoutRenderer ensureActiveRenderer() {
		if (activeRenderer != null)
			return activeRenderer;
		IViewLayoutRendererFactory factory = ViewLayoutRendererRegistry.getFactory(activeLayout, dataSource);
		if (factory == null)
			return null;
		activeRenderer = factory.createRenderer(createRendererContext());
		rendererHost.getChildren().clear();
		rendererHost.appendChild(activeRenderer.getComponent());
		return activeRenderer;
	}

	public void activateLayoutRenderer(String layoutId) {
		if (activeRenderer != null && !activeRenderer.getId().equalsIgnoreCase(layoutId)) {
			activeRenderer.deactivate();
		}
		IViewLayoutRendererFactory factory = ViewLayoutRendererRegistry.getFactory(layoutId, dataSource);
		if (factory == null)
			return;
		if (activeRenderer == null || !activeRenderer.getId().equalsIgnoreCase(factory.getId())) {
			activeRenderer = factory.createRenderer(createRendererContext());
			rendererHost.getChildren().clear();
			rendererHost.appendChild(activeRenderer.getComponent());
		}
		syncRendererHostVisibility();
		if (isCustomOrGroupedLayout()) {
			activeRenderer.activate(currentConfig);
		} else {
			activeRenderer.deactivate();
			dataSource.setStandardTableVisible(true);
		}
		syncSavedViewBar();
	}

	public void refreshActiveRenderer() {
		if (activeRenderer != null && isCustomOrGroupedLayout()) {
			activeRenderer.activate(currentConfig);
		} else if (activeRenderer != null) {
			activeRenderer.deactivate();
			dataSource.setStandardTableVisible(true);
		}
	}

	private void renderChips() {
		chipsContainer.getChildren().clear();

		// 1. Advanced filter chips (if any)
		if (activeFilterTree != null && !activeFilterTree.isEmpty()) {
			List<FilterPredicate> historyPredicates = new ArrayList<>();
			for (FilterPredicate p : activeFilterTree.getPredicates()) {
				if (FilterPredicate.OP_HISTORY.equals(FilterPredicate.normalizeOperator(p.getOperator())))
					historyPredicates.add(p);
			}
			boolean hasComplex = !activeFilterTree.getGroups().isEmpty()
					|| activeFilterTree.getMatchMode() == MatchMode.ANY;

			if (hasComplex) {
				int nonHistoryCount = activeFilterTree.countPredicates() - historyPredicates.size();
				if (nonHistoryCount > 0) {
					String summary = Msg.getMsg(Env.getCtx(), "Advanced") + ": " + nonHistoryCount;
					chipsContainer.appendChild(createChip(summary, "filter-chip filter-chip-advanced",
							this::toggleAdvancedBuilder, () -> {
								FilterGroup kept = new FilterGroup(MatchMode.ALL);
								for (FilterPredicate hp : historyPredicates)
									kept.addPredicate(hp);
								activeFilterTree = kept;
								renderChips();
								updateStateAfterChange();
								executeCompiledFilter();
							}));
				}
				for (FilterPredicate hp : historyPredicates) {
					chipsContainer.appendChild(createPredicateChip(hp));
				}
			} else {
				for (FilterPredicate p : new ArrayList<>(activeFilterTree.getPredicates())) {
					chipsContainer.appendChild(createPredicateChip(p));
				}
			}
		}

		// 2. Removable Group By chip (if active)
		String groupCol = currentConfig.getGroupByColumn();
		if (!Util.isEmpty(groupCol, true)) {
			GridField gf = dataSource.getGroupField(groupCol);
			String colLabel = (gf != null && !Util.isEmpty(gf.getHeader(), true)) ? gf.getHeader() : groupCol;
			String text = Msg.getMsg(Env.getCtx(), "SavedViewGroupBy") + ": " + colLabel;
			chipsContainer.appendChild(createChip(text, "filter-chip filter-chip-group", null, () -> {
				currentConfig.setGroupByColumn(null);
				renderChips();
				updateStateAfterChange();
				syncRendererHostVisibility();
				refreshActiveRenderer();
			}));
		}
	}

	private Div createPredicateChip(FilterPredicate p) {
		String text = formatPredicateLabel(p);
		String sclass = p.isAdvancedOnly() ? "filter-chip filter-chip-advanced" : "filter-chip";
		return createChip(text, sclass, this::toggleAdvancedBuilder, () -> {
			activeFilterTree.getPredicates().remove(p);
			renderChips();
			updateStateAfterChange();
			executeCompiledFilter();
		});
	}

	private Div createChip(String text, String sclass, Runnable onClickLabel, Runnable onRemove) {
		Div chip = new Div();
		chip.setSclass(sclass);
		chip.setTooltiptext(text);

		Label lbl = new Label(text);
		lbl.setSclass("filter-chip-label");
		if (onClickLabel != null) {
			lbl.addEventListener(Events.ON_CLICK, e -> onClickLabel.run());
		}
		chip.appendChild(lbl);

		Span remove = new Span();
		remove.setSclass("z-icon-times filter-chip-remove");
		remove.setTooltiptext(Msg.getMsg(Env.getCtx(), "Delete"));
		remove.addEventListener(Events.ON_CLICK, e -> {
			e.stopPropagation();
			if (onRemove != null)
				onRemove.run();
		});
		chip.appendChild(remove);
		return chip;
	}

	private String formatPredicateLabel(FilterPredicate p) {
		String op = FilterPredicate.normalizeOperator(p.getOperator());
		boolean isHistory = FilterPredicate.OP_HISTORY.equals(op);
		GridField field = isHistory ? null : dataSource.getFilterField(p.getColumnName());
		String name = isHistory ? Msg.getMsg(Env.getCtx(), "History")
				: (field != null ? field.getHeader() : p.getColumnName());
		if (FilterPredicate.OP_IS_NULL.equals(op))
			return name + ": Empty";
		if (FilterPredicate.OP_IS_NOT_NULL.equals(op))
			return name + ": Not Empty";

		String val;
		if (isHistory && p.getValue() != null) {
			val = Msg.getMsg(Env.getCtx(), String.valueOf(p.getValue()));
		} else if (!Util.isEmpty(p.getDisplayValue(), true)
				&& (field == null || field.getLookup() == null
						|| !p.getDisplayValue().trim().equals(String.valueOf(p.getValue()).trim()))) {
			val = p.getDisplayValue();
		} else if (field != null && field.getLookup() != null && p.getValue() != null) {
			String resolved = AdvancedQueryBuilderPanel.resolveLookupDisplay(field, p.getValue());
			val = !Util.isEmpty(resolved, true) ? resolved : String.valueOf(p.getValue());
		} else if (p.getValues() != null && !p.getValues().isEmpty()) {
			val = String.valueOf(p.getValues().size()) + " selected";
		} else {
			val = p.getValue() != null ? String.valueOf(p.getValue()) : "";
		}

		if (FilterPredicate.OP_EQUAL.equals(op) || isHistory || FilterPredicate.OP_DATE_PRESET.equals(op))
			return name + ": " + val;
		if (FilterPredicate.OP_BETWEEN.equals(op)) {
			String val2 = !Util.isEmpty(p.getDisplayValueTo(), true) ? p.getDisplayValueTo()
					: (p.getValueTo() != null ? String.valueOf(p.getValueTo()) : "");
			return name + ": " + val + " – " + val2;
		}
		return name + " " + op.trim() + " " + val;
	}

	private boolean isCustomOrGroupedLayout() {
		return !SavedViewConfig.LAYOUT_TABLE.equalsIgnoreCase(activeLayout)
				|| !Util.isEmpty(currentConfig.getGroupByColumn(), true);
	}

	private void syncRendererHostVisibility() {
		boolean showRenderer = isCustomOrGroupedLayout();
		rendererHost.setVisible(showRenderer);
		dataSource.setStandardTableVisible(!showRenderer);
		resizeInfoContent();
	}

	private ViewRendererContext createRendererContext() {
		return new ViewRendererContext(
				dataSource,
				null,
				null,
				infoWindow::zoomToRecordId,
				null,
				null,
				recordId -> refreshActiveRenderer());
	}

	private void executeCompiledFilter() {
		SQLFragment filter = SavedViewQueryCompiler.compileToSQLFragment(
				Env.getCtx(),
				dataSource.getMainTableAlias(),
				activeFilterTree,
				dataSource.getAllFields(),
				dataSource.getColumnSqlMap());
		dataSource.applySqlFilter(filter != null && !Util.isEmpty(filter.sqlClause(), true) ? filter : null);
	}

	private void saveView(String name, ShareScope scope, boolean isDefault, boolean saveAsNew) {
		MUserQuery target = (!saveAsNew && activeView != null && activeView.userCanEdit())
				? activeView
				: new MUserQuery(Env.getCtx(), 0, null);

		target.setName(name);
		target.setAD_Tab_ID(0);
		target.setAD_Window_ID(0);
		target.setAD_InfoWindow_ID(dataSource.getInfoWindowId());
		target.setAD_Table_ID(dataSource.getTableId());

		if (scope == ShareScope.PRIVATE) {
			target.setAD_User_ID(Env.getAD_User_ID(Env.getCtx()));
			target.set_ValueOfColumn(MUserQuery.COLUMNNAME_AD_Role_ID, null);
		} else if (scope == ShareScope.ROLE) {
			target.set_ValueOfColumn(MUserQuery.COLUMNNAME_AD_User_ID, null);
			target.setAD_Role_ID(Env.getAD_Role_ID(Env.getCtx()));
		} else if (scope == ShareScope.TENANT) {
			target.set_ValueOfColumn(MUserQuery.COLUMNNAME_AD_User_ID, null);
			target.set_ValueOfColumn(MUserQuery.COLUMNNAME_AD_Role_ID, null);
		}

		currentConfig.setFilterTree(activeFilterTree.isEmpty() ? null : activeFilterTree.copy());
		Map<String, ParameterValue> paramValues = dataSource.captureParameterValues();
		currentConfig.setParameterValues(paramValues);
		currentConfig.setMatchAllCriteria(dataSource.captureMatchAllCriteria());
		if (!Util.isEmpty(dataSource.getSortColumn(), true)) {
			currentConfig.setSortColumn(dataSource.getSortColumn());
			currentConfig.setSortAscending(dataSource.isSortAscending());
		}

		target.setViewLayout(activeLayout);
		target.setSavedViewConfig(currentConfig);
		target.setCode(SavedViewQueryCompiler.toLegacyCode(activeFilterTree));
		target.setIsDefault(isDefault);

		if (target.save()) {
			if (isDefault && scope == ShareScope.PRIVATE) {
				MUserQuery prev = target.getDefaultQueryForUserAndInfoWindow();
				if (prev != null) {
					prev.setIsDefault(false);
					prev.save();
				}
			}
			this.activeView = target;
			this.dirty = false;
			reloadSavedViews();
			Clients.showNotification(Msg.getMsg(Env.getCtx(), "Saved"),
					Clients.NOTIFICATION_TYPE_INFO, savedViewBar, "bottom_center", 1500);
		} else {
			Clients.showNotification(Msg.getMsg(Env.getCtx(), "SaveError"),
					Clients.NOTIFICATION_TYPE_ERROR, savedViewBar, "bottom_center", 3000);
		}
	}

	private void deleteActiveView() {
		if (activeView == null || !activeView.userCanEdit())
			return;
		String name = activeView.getName();
		Dialog.ask(dataSource.getWindowNo(), "DeleteRecord?", name, confirmed -> {
			if (confirmed && activeView.delete(true)) {
				this.activeView = null;
				this.dirty = false;
				reloadSavedViews();
				selectSavedView(null);
			}
		});
	}

	private void openCustomizeColumns() {
		WListbox listbox = infoWindow.getInfoContentPanel();
		ColumnInfo[] layoutCols = infoWindow.getInfoLayoutColumns();
		if (listbox == null || listbox.getListhead() == null || layoutCols == null)
			return;

		Window dlg = new Window();
		dlg.setTitle(Msg.getMsg(Env.getCtx(), "CustomizeGrid"));
		dlg.setBorder("normal");
		dlg.setClosable(true);
		dlg.setWidth("340px");
		dlg.setSclass("saved-view-columns-dialog");
		dlg.addEventListener(Events.ON_CANCEL, e -> dlg.detach());

		Vlayout container = new Vlayout();
		container.setSpacing("8px");
		container.setStyle("padding: 12px;");

		Vlayout listBox = new Vlayout();
		listBox.setSpacing("4px");
		listBox.setStyle("max-height: 320px; overflow-y: auto; padding: 4px 2px;");

		List<Listheader> headers = listbox.getListhead().getChildren();
		int n = Math.min(headers.size(), layoutCols.length);
		List<Checkbox> checkboxes = new ArrayList<>();
		List<ColumnInfo> colRefs = new ArrayList<>();

		for (int i = 1; i < n; i++) {
			ColumnInfo ci = layoutCols[i];
			Listheader lh = headers.get(i);
			if (ci == null || Util.isEmpty(ci.getColumnName(), true))
				continue;
			String label = !Util.isEmpty(ci.getColHeader(), true) ? ci.getColHeader() : ci.getColumnName();
			Checkbox cb = new Checkbox();
			cb.setLabel(label);
			cb.setChecked(lh.isVisible());
			checkboxes.add(cb);
			colRefs.add(ci);
			listBox.appendChild(cb);
		}
		container.appendChild(listBox);

		Hlayout footer = new Hlayout();
		footer.setSpacing("6px");
		footer.setStyle("justify-content: flex-end; display: flex; padding-top: 6px;");

		Button btnReset = new Button(Msg.getMsg(Env.getCtx(), "Reset"));
		btnReset.setSclass("btn-small");
		btnReset.addEventListener(Events.ON_CLICK, e -> {
			for (Checkbox cb : checkboxes)
				cb.setChecked(true);
		});
		footer.appendChild(btnReset);

		Button btnCancel = new Button(Msg.getMsg(Env.getCtx(), "Cancel"));
		btnCancel.setSclass("btn-small");
		btnCancel.addEventListener(Events.ON_CLICK, e -> dlg.detach());
		footer.appendChild(btnCancel);

		Button btnOk = new Button(Msg.getMsg(Env.getCtx(), "OK"));
		btnOk.setSclass("btn-small saved-view-primary-btn");
		btnOk.addEventListener(Events.ON_CLICK, e -> {
			List<ColumnConfig> updated = new ArrayList<>();
			boolean anyHidden = false;
			for (int i = 0; i < checkboxes.size(); i++) {
				boolean vis = checkboxes.get(i).isChecked();
				if (!vis)
					anyHidden = true;
				updated.add(new ColumnConfig(0, colRefs.get(i).getColumnName(), vis, null));
			}
			currentConfig.setColumns(anyHidden ? updated : null);
			dataSource.applyColumnConfigs(currentConfig.getColumns());
			updateStateAfterChange();
			dlg.detach();
		});
		footer.appendChild(btnOk);

		container.appendChild(footer);
		dlg.appendChild(container);
		dlg.setParent(infoWindow);
		dlg.doHighlighted();
	}

	private boolean hasActiveState() {
		return !activeFilterTree.isEmpty()
				|| !Util.isEmpty(currentConfig.getGroupByColumn(), true)
				|| !SavedViewConfig.LAYOUT_TABLE.equalsIgnoreCase(activeLayout)
				|| (currentConfig.getColumns() != null && !currentConfig.getColumns().isEmpty())
				|| !dataSource.captureParameterValues().isEmpty();
	}

	private void updateStateAfterChange() {
		if (!hasActiveState()) {
			if (activeView != null) {
				this.activeView = null;
			}
			this.dirty = false;
			syncSavedViewBar();
		} else {
			this.dirty = true;
			syncSavedViewBar();
		}
	}

	private void syncSavedViewBar() {
		savedViewBar.updateState(views, activeView, activeLayout, currentConfig, dirty, hasActiveState());
	}
}
