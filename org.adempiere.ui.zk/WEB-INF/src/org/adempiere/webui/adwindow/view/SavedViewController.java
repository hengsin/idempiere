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

import org.adempiere.webui.adwindow.ADTabpanel;
import org.adempiere.webui.adwindow.AbstractADWindowContent;
import org.adempiere.webui.adwindow.GridView;
import org.adempiere.webui.window.CustomizeGridViewDialog;
import org.adempiere.webui.window.Dialog;
import org.compiere.model.GridField;
import org.compiere.model.MQuery;
import org.compiere.model.MUserQuery;
import org.compiere.model.MUserQuery.ShareScope;
import org.compiere.util.Env;
import org.compiere.util.Msg;
import org.compiere.util.Util;
import org.idempiere.view.FilterGroup;
import org.idempiere.view.SavedViewConfig;
import org.idempiere.view.SavedViewQueryCompiler;
import org.zkoss.zk.ui.Component;
import org.zkoss.zk.ui.util.Clients;
import org.zkoss.zul.Div;
import org.zkoss.zul.Vlayout;

/**
 * Coordinates the Unified Saved Views experience for a single header tab:
 * {@link SavedViewBar}, {@link InlineFilterBar}, {@link AdvancedQueryBuilderPanel},
 * active {@link IViewLayoutRenderer}, {@link RecordDetailDrawer}, and {@link FloatingActionBar}.
 */
public class SavedViewController {

	private final ADTabpanel tabPanel;
	private final AbstractADWindowContent windowPanel;
	private final GridTabViewDataSource dataSource;
	private final GridView gridView;
	private final Component liveForm;
	private final Component originalFormParent;

	private final Vlayout headerContainer;
	private final SavedViewBar savedViewBar;
	private final InlineFilterBar inlineFilterBar;
	private final AdvancedQueryBuilderPanel advancedBuilder;
	private final Div rendererHost;
	private final RecordDetailDrawer detailDrawer;
	private final FloatingActionBar floatingActionBar;

	private MUserQuery[] views = new MUserQuery[0];
	private MUserQuery activeView;
	private String activeLayout = SavedViewConfig.LAYOUT_TABLE;
	private SavedViewConfig currentConfig = new SavedViewConfig();
	private FilterGroup activeFilterTree = new FilterGroup();
	private boolean dirty;
	private boolean highVolumeDeferred;
	private boolean drawerPinnedOpen;
	private IViewLayoutRenderer activeRenderer;

	public SavedViewController(ADTabpanel tabPanel, AbstractADWindowContent windowPanel,
			GridView gridView, Component liveForm, Component originalFormParent) {
		this.tabPanel = tabPanel;
		this.windowPanel = windowPanel;
		this.gridView = gridView;
		this.liveForm = liveForm;
		this.originalFormParent = originalFormParent;
		this.dataSource = new GridTabViewDataSource(tabPanel, tabPanel.getGridTab(), windowPanel);

		this.headerContainer = new Vlayout();
		this.headerContainer.setSpacing("0px");
		this.headerContainer.setSclass("saved-views-header");

		this.savedViewBar = new SavedViewBar(dataSource);
		this.inlineFilterBar = new InlineFilterBar(dataSource);
		this.advancedBuilder = new AdvancedQueryBuilderPanel(dataSource);
		this.savedViewBar.setInlineFilterComponent(inlineFilterBar);
		this.headerContainer.appendChild(savedViewBar);
		this.headerContainer.appendChild(inlineFilterBar.getHighVolumeBanner());
		this.headerContainer.appendChild(advancedBuilder);

		this.rendererHost = new Div();
		this.rendererHost.setSclass("saved-view-renderer-host");

		this.detailDrawer = new RecordDetailDrawer(
				this::handleDrawerSave,
				this::openFullFormFromDrawer,
				this::closeDetailDrawer);

		this.floatingActionBar = new FloatingActionBar(dataSource, tabPanel, windowPanel);

		wireListeners();
		reloadSavedViews();
		updateHeaderVisibility();
	}

	private void wireListeners() {
		savedViewBar.setOnSelectView(this::selectSavedView);
		savedViewBar.setOnSelectLayout(this::switchLayout);
		savedViewBar.setOnCustomizeColumns(this::openCustomizeColumns);
		savedViewBar.setOnSaveView(this::saveView);
		savedViewBar.setOnDeleteView(this::deleteActiveView);
		savedViewBar.setOnCloseDrawer(() -> {
			drawerPinnedOpen = false;
			advancedBuilder.setVisible(false);
			inlineFilterBar.setAdvancedExpanded(false);
			updateHeaderVisibility();
		});
		savedViewBar.setSettingsProvider((cfg, onChanged) -> {
			IViewLayoutRenderer renderer = ensureActiveRenderer();
			if (renderer != null) {
				return renderer.createSettingsPanel(cfg, () -> {
					inlineFilterBar.setGroupByColumn(currentConfig.getGroupByColumn());
					updateStateAfterFilterChange();
					updateHeaderVisibility();
					if (onChanged != null)
						onChanged.run();
					if (!Util.isEmpty(currentConfig.getGroupByColumn(), true)) {
						tabPanel.showGridView();
					} else {
						if (detailDrawer.isOpen()) {
							closeDetailDrawer();
						}
						if (!tabPanel.isGridView()) {
							tabPanel.switchRowPresentation();
						} else {
							refreshActiveRenderer();
						}
					}
					syncStatusBarInfoVisibility();
				});
			}
			return null;
		});

		inlineFilterBar.setOnFilterTreeChanged(tree -> {
			this.activeFilterTree = tree != null ? tree : new FilterGroup();
			clearHighVolumeDeferred();
			inlineFilterBar.renderFilterTree(activeFilterTree);
			updateStateAfterFilterChange();
			updateHeaderVisibility();
			executeCompiledQuery();
		});

		inlineFilterBar.setOnToggleAdvanced(this::toggleAdvancedBuilder);
		inlineFilterBar.setOnClearGroupBy(() -> {
			currentConfig.setGroupByColumn(null);
			inlineFilterBar.setGroupByColumn(null);
			updateStateAfterFilterChange();
			updateHeaderVisibility();
			if (detailDrawer.isOpen()) {
				closeDetailDrawer();
			}
			refreshActiveRenderer();
			syncStatusBarInfoVisibility();
		});
		inlineFilterBar.setOnLoadAll(() -> {
			clearHighVolumeDeferred();
			drawerPinnedOpen = false;
			advancedBuilder.setVisible(false);
			inlineFilterBar.setAdvancedExpanded(false);
			syncSavedViewBar();
			updateHeaderVisibility();
			executeCompiledQuery();
		});
		inlineFilterBar.setOnNewRecord(() -> {
			clearHighVolumeDeferred();
			drawerPinnedOpen = false;
			advancedBuilder.setVisible(false);
			inlineFilterBar.setAdvancedExpanded(false);
			syncSavedViewBar();
			updateHeaderVisibility();
			if (windowPanel != null)
				windowPanel.onNew();
		});

		advancedBuilder.setOnApply(tree -> {
			this.activeFilterTree = tree != null ? tree : new FilterGroup();
			clearHighVolumeDeferred();
			inlineFilterBar.setAdvancedExpanded(false);
			inlineFilterBar.renderFilterTree(activeFilterTree);
			updateStateAfterFilterChange();
			updateHeaderVisibility();
			executeCompiledQuery();
		});
		advancedBuilder.setOnClose(() -> inlineFilterBar.setAdvancedExpanded(false));

		dataSource.addSelectionChangeListener(() -> {
			int count = dataSource.getSelectedRecordIds().length;
			floatingActionBar.updateSelectionCount(count);
		});
	}

	public Component getHeaderComponent() {
		return headerContainer;
	}

	public Component getRendererHost() {
		return rendererHost;
	}

	public RecordDetailDrawer getDetailDrawer() {
		return detailDrawer;
	}

	public FloatingActionBar getFloatingActionBar() {
		return floatingActionBar;
	}

	public GridTabViewDataSource getDataSource() {
		return dataSource;
	}

	public MUserQuery getActiveView() {
		return activeView;
	}

	public String getActiveLayout() {
		return activeLayout;
	}

	public SavedViewConfig getCurrentConfig() {
		return currentConfig;
	}

	public boolean isCustomLayoutActive() {
		return !SavedViewConfig.LAYOUT_TABLE.equalsIgnoreCase(activeLayout)
				|| !Util.isEmpty(currentConfig.getGroupByColumn(), true);
	}

	/**
	 * True when viewing a grouped multi-record table without the split detail drawer open.
	 */
	public boolean isGroupedTableWithoutDrawer() {
		return !Util.isEmpty(currentConfig.getGroupByColumn(), true)
				&& tabPanel.isGridView()
				&& !detailDrawer.isOpen();
	}

	public void syncStatusBarInfoVisibility() {
		if (windowPanel != null && windowPanel.getStatusBar() != null) {
			windowPanel.getStatusBar().setInfoVisible(!isGroupedTableWithoutDrawer());
		}
	}

	public void reloadSavedViews() {
		this.views = dataSource.loadSavedViews();
		syncSavedViewBar();
	}

	private boolean hasAdHocFilter() {
		return activeView == null
				&& (!activeFilterTree.isEmpty()
						|| !Util.isEmpty(currentConfig.getGroupByColumn(), true)
						|| highVolumeDeferred);
	}

	private void syncSavedViewBar() {
		savedViewBar.updateState(views, activeView, activeLayout, currentConfig, dirty, hasAdHocFilter());
	}

	public boolean hasActiveFilterState() {
		return !activeFilterTree.isEmpty()
				|| activeView != null
				|| !Util.isEmpty(currentConfig.getGroupByColumn(), true)
				|| highVolumeDeferred;
	}

	public void updateHeaderVisibility() {
		boolean active = hasActiveFilterState();
		boolean visible = active || drawerPinnedOpen;
		headerContainer.setVisible(visible);
		headerContainer.setSclass(visible ? "saved-views-header is-open" : "saved-views-header");
		savedViewBar.setCloseButtonVisible(!active);
		if (windowPanel != null && windowPanel.getToolbar() != null) {
			windowPanel.getToolbar().setPressed("Find", visible);
		}
	}

	/**
	 * Toggle the slide-down search/saved-views drawer when the toolbar Search icon is clicked.
	 * If closed, opens and focuses + Add Filter. If open with no active filter, closes cleanly.
	 * If open with an active filter, stays visible and focuses + Add Filter.
	 */
	public void toggleSearchDrawer() {
		if (!headerContainer.isVisible()) {
			drawerPinnedOpen = true;
			updateHeaderVisibility();
			inlineFilterBar.focusAddFilter();
		} else if (!hasActiveFilterState()) {
			drawerPinnedOpen = false;
			advancedBuilder.setVisible(false);
			inlineFilterBar.setAdvancedExpanded(false);
			updateHeaderVisibility();
		} else {
			inlineFilterBar.focusAddFilter();
		}
	}

	public void focusQuickSearch() {
		drawerPinnedOpen = true;
		updateHeaderVisibility();
		inlineFilterBar.focusAddFilter();
	}

	public void toggleAdvancedBuilder() {
		boolean opening = !advancedBuilder.isVisible();
		if (opening) {
			drawerPinnedOpen = true;
			updateHeaderVisibility();
			advancedBuilder.openWith(activeFilterTree);
		} else {
			advancedBuilder.setVisible(false);
		}
		inlineFilterBar.setAdvancedExpanded(opening);
	}

	public void openFilterForColumn(String columnName) {
		drawerPinnedOpen = true;
		updateHeaderVisibility();
		inlineFilterBar.openFilterForColumn(columnName);
	}

	/**
	 * Enter High Volume deferred prompt state (replaces modal FindWindow on initial open).
	 */
	public void enterHighVolumePromptState() {
		this.highVolumeDeferred = true;
		if (windowPanel != null)
			windowPanel.setHighVolumeDeferred(true);
		inlineFilterBar.setHighVolumeBannerVisible(true);
		syncSavedViewBar();
		updateHeaderVisibility();
		inlineFilterBar.focusAddFilter();
	}

	private void clearHighVolumeDeferred() {
		this.highVolumeDeferred = false;
		if (windowPanel != null)
			windowPanel.setHighVolumeDeferred(false);
		inlineFilterBar.setHighVolumeBannerVisible(false);
	}

	/**
	 * Sync an incoming {@link MQuery} (e.g. from ZoomAcross or drilldown) into visible filter chips.
	 */
	public void syncIncomingQuery(MQuery query) {
		clearHighVolumeDeferred();
		this.activeFilterTree = SavedViewQueryCompiler.parseMQuery(query, dataSource.getFields());
		this.dirty = false;
		inlineFilterBar.renderFilterTree(activeFilterTree);
		syncSavedViewBar();
		updateHeaderVisibility();
	}

	/**
	 * Apply a saved view ({@code null} resets to "All Records" default table view).
	 */
	public void selectSavedView(MUserQuery uq) {
		this.activeView = uq;
		this.dirty = false;
		clearHighVolumeDeferred();
		if (detailDrawer.isOpen()) {
			closeDetailDrawer();
		}

		if (uq == null) {
			this.currentConfig = new SavedViewConfig();
			this.activeFilterTree = new FilterGroup();
			this.activeLayout = SavedViewConfig.LAYOUT_TABLE;
		} else {
			try {
				this.activeFilterTree = SavedViewQueryCompiler.parseUserQuery(uq, dataSource.getHiddenChildTabUUs());
			} catch (IllegalArgumentException ex) {
				Clients.showNotification(ex.getMessage(),
						Clients.NOTIFICATION_TYPE_WARNING, headerContainer, "top_center", 4000);
				this.activeFilterTree = new FilterGroup();
			}
			this.currentConfig = uq.getSavedViewConfig();
			this.activeLayout = uq.getEffectiveViewLayout();
		}

		inlineFilterBar.setGroupByColumn(currentConfig.getGroupByColumn());
		inlineFilterBar.renderFilterTree(activeFilterTree);
		syncSavedViewBar();
		updateHeaderVisibility();
		executeCompiledQuery();
		if (SavedViewConfig.LAYOUT_TABLE.equalsIgnoreCase(activeLayout) && gridView != null) {
			gridView.applySavedViewColumns(currentConfig.getColumns());
		}
		if (!Util.isEmpty(currentConfig.getGroupByColumn(), true)) {
			tabPanel.showGridView();
		} else {
			activateLayoutRenderer(activeLayout);
		}
		syncStatusBarInfoVisibility();
	}

	public void switchLayout(String layoutId) {
		String normalized = !Util.isEmpty(layoutId, true) ? layoutId.trim().toLowerCase() : SavedViewConfig.LAYOUT_TABLE;
		if (normalized.equalsIgnoreCase(activeLayout) && activeRenderer != null)
			return;
		this.activeLayout = normalized;
		markDirty();
		if (SavedViewConfig.LAYOUT_TABLE.equals(normalized) && Util.isEmpty(currentConfig.getGroupByColumn(), true)) {
			closeDetailDrawer();
		}
		activateLayoutRenderer(normalized);
		// Ensure tabPanel switches into multi-record view when custom layout selected
		if (!tabPanel.isGridView()) {
			tabPanel.switchRowPresentation();
		}
	}

	public IViewLayoutRenderer ensureActiveRenderer() {
		if (activeRenderer != null)
			return activeRenderer;
		IViewLayoutRendererFactory factory = ViewLayoutRendererRegistry.getFactory(activeLayout, dataSource);
		if (factory == null)
			return null;
		ViewRendererContext ctx = new ViewRendererContext(
				dataSource,
				tabPanel,
				gridView,
				this::openDetailDrawer,
				this::openFilterForColumn,
				() -> floatingActionBar.updateSelectionCount(dataSource.getSelectedRecordIds().length),
				recordId -> {
					tabPanel.getGridTab().dataRefreshAll(false);
					if (detailDrawer.isOpen())
						detailDrawer.updateTitle(tabPanel.getGridTab());
				});
		activeRenderer = factory.createRenderer(ctx);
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
			ViewRendererContext ctx = new ViewRendererContext(
					dataSource,
					tabPanel,
					gridView,
					this::openDetailDrawer,
					this::openFilterForColumn,
					() -> floatingActionBar.updateSelectionCount(dataSource.getSelectedRecordIds().length),
					recordId -> {
						tabPanel.getGridTab().dataRefreshAll(false);
						if (detailDrawer.isOpen())
							detailDrawer.updateTitle(tabPanel.getGridTab());
					});
			activeRenderer = factory.createRenderer(ctx);
			rendererHost.getChildren().clear();
			rendererHost.appendChild(activeRenderer.getComponent());
		}
		activeRenderer.activate(currentConfig);
		syncSavedViewBar();
		syncStatusBarInfoVisibility();
	}

	public void refreshActiveRenderer() {
		if (activeRenderer != null && tabPanel.isGridView()) {
			activeRenderer.refresh(currentConfig);
		}
	}

	public void notifySelectionChanged() {
		int count = dataSource.getSelectedRecordIds().length;
		floatingActionBar.updateSelectionCount(count);
		if (activeRenderer != null) {
			activeRenderer.onSelectionChanged();
		}
	}

	public void openDetailDrawer(int recordId) {
		dataSource.navigateToRecord(recordId);
		detailDrawer.openWithLiveForm(liveForm, originalFormParent, tabPanel.getGridTab());
		tabPanel.setDrawerEastVisible(true);
		tabPanel.dynamicDisplay(0);
		syncStatusBarInfoVisibility();
	}

	public void closeDetailDrawer() {
		if (detailDrawer.isOpen()) {
			detailDrawer.restoreLiveForm();
			tabPanel.setDrawerEastVisible(false);
			if (tabPanel.isGridView()) {
				liveForm.setVisible(false);
			}
		}
		syncStatusBarInfoVisibility();
	}

	public void openFullFormFromDrawer() {
		detailDrawer.restoreLiveForm();
		tabPanel.setDrawerEastVisible(false);
		if (tabPanel.isGridView()) {
			tabPanel.switchRowPresentation();
		}
		syncStatusBarInfoVisibility();
	}

	private void handleDrawerSave() {
		if (windowPanel != null) {
			windowPanel.onSave();
			if (activeRenderer != null) {
				activeRenderer.onRecordUpdated(tabPanel.getGridTab().getRecord_ID());
			}
			detailDrawer.updateTitle(tabPanel.getGridTab());
		}
	}

	private void executeCompiledQuery() {
		MQuery query = SavedViewQueryCompiler.compileToMQuery(
				Env.getCtx(),
				dataSource.getTableName(),
				activeFilterTree,
				null,
				dataSource.getFields(),
				dataSource.getVisibleChildTabs());
		dataSource.applyQuery(query, false);
		refreshActiveRenderer();
	}

	private void saveView(String name, ShareScope scope, boolean isDefault, boolean saveAsNew) {
		MUserQuery target = (!saveAsNew && activeView != null && activeView.userCanEdit())
				? activeView
				: new MUserQuery(Env.getCtx(), 0, null);

		target.setName(name);
		target.setAD_Tab_ID(dataSource.getTabId());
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
		target.setViewLayout(activeLayout);
		target.setSavedViewConfig(currentConfig);
		target.setCode(SavedViewQueryCompiler.toLegacyCode(activeFilterTree));
		target.setIsDefault(isDefault);

		if (target.save()) {
			// Clear previous user default if setting new default
			if (isDefault && scope == ShareScope.PRIVATE) {
				MUserQuery prev = target.getDefaultQueryForUserAndTab();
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
			if (confirmed) {
				if (activeView.delete(true)) {
					this.activeView = null;
					this.dirty = false;
					reloadSavedViews();
					selectSavedView(null);
				}
			}
		});
	}

	private void openCustomizeColumns() {
		if (windowPanel == null)
			return;
		if (gridView != null && (!gridView.isInit() || gridView.getListbox().getColumns() == null)) {
			gridView.init(tabPanel.getGridTab());
		}
		CustomizeGridViewDialog.onCustomize(tabPanel, saved -> {
			if (Boolean.TRUE.equals(saved)) {
				tabPanel.showGridView();
			}
		});
	}

	private void markDirty() {
		this.dirty = true;
		syncSavedViewBar();
	}

	private void updateStateAfterFilterChange() {
		boolean noFiltersOrGrouping = activeFilterTree.isEmpty()
				&& Util.isEmpty(currentConfig.getGroupByColumn(), true)
				&& SavedViewConfig.LAYOUT_TABLE.equalsIgnoreCase(activeLayout);
		if (noFiltersOrGrouping) {
			if (activeView != null) {
				// All filters/grouping removed — revert to All records while keeping the drawer open
				this.activeView = null;
				this.drawerPinnedOpen = true;
			}
			this.dirty = false;
			syncSavedViewBar();
		} else {
			markDirty();
		}
	}
}
