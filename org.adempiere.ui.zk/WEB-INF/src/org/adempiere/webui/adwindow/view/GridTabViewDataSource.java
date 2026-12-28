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

import org.adempiere.webui.adwindow.ADTabpanel;
import org.adempiere.webui.adwindow.AbstractADWindowContent;
import org.compiere.model.GridField;
import org.compiere.model.GridTab;
import org.compiere.model.GridWindow;
import org.compiere.model.MQuery;
import org.compiere.model.MTab;
import org.compiere.model.MUserQuery;
import org.compiere.util.Env;
import org.compiere.util.Util;
import org.idempiere.db.util.SQLFragment;

/**
 * {@link IViewDataSource} backed by an {@link ADTabpanel} / {@link GridTab}.
 */
public class GridTabViewDataSource implements IViewDataSource {

	private final ADTabpanel tabPanel;
	private final GridTab gridTab;
	private final AbstractADWindowContent windowPanel;
	private final List<Runnable> selectionListeners = new ArrayList<>();
	private String sortColumn;
	private boolean sortAscending = true;
	private List<MTab> visibleChildTabs;
	private Set<String> hiddenChildTabUUs;

	public GridTabViewDataSource(ADTabpanel tabPanel, GridTab gridTab, AbstractADWindowContent windowPanel) {
		this.tabPanel = tabPanel;
		this.gridTab = gridTab;
		this.windowPanel = windowPanel;
	}

	@Override
	public int getWindowNo() {
		return gridTab.getWindowNo();
	}

	@Override
	public int getTabId() {
		return gridTab.getAD_Tab_ID();
	}

	@Override
	public int getInfoWindowId() {
		return 0;
	}

	@Override
	public int getTableId() {
		return gridTab.getAD_Table_ID();
	}

	@Override
	public String getTableName() {
		return gridTab.getTableName();
	}

	@Override
	public String getKeyColumnName() {
		String key = gridTab.getKeyColumnName();
		if (Util.isEmpty(key, true))
			return gridTab.getTableName() + "_ID";
		return key;
	}

	@Override
	public String getTabName() {
		return gridTab.getName();
	}

	@Override
	public GridField[] getFields() {
		return gridTab.getFields();
	}

	@Override
	public GridField getField(String columnName) {
		if (Util.isEmpty(columnName, true))
			return null;
		return gridTab.getField(columnName);
	}

	@Override
	public List<MTab> getVisibleChildTabs() {
		if (visibleChildTabs == null)
			initChildTabs();
		return visibleChildTabs;
	}

	@Override
	public Set<String> getHiddenChildTabUUs() {
		if (hiddenChildTabUUs == null)
			initChildTabs();
		return hiddenChildTabUUs;
	}

	private void initChildTabs() {
		visibleChildTabs = new ArrayList<>();
		hiddenChildTabUUs = new HashSet<>();
		if (gridTab.getGridWindow() == null)
			return;
		GridWindow gw = gridTab.getGridWindow();
		Set<Integer> visibleIds = new HashSet<>();
		for (int i = 0; i < gw.getTabCount(); i++) {
			GridTab t = gw.getTab(i);
			if (t.getTabLevel() > gridTab.getTabLevel()) {
				visibleIds.add(t.getAD_Tab_ID());
				visibleChildTabs.add(MTab.get(t.getAD_Tab_ID()));
			}
		}
		// Check MTab records of window to track hidden child tabs (IDEMPIERE-6796)
		List<MTab> allTabs = new org.compiere.model.Query(Env.getCtx(), MTab.Table_Name,
				"AD_Window_ID=? AND IsActive='Y' AND TabLevel>?", null)
				.setParameters(gw.getAD_Window_ID(), gridTab.getTabLevel())
				.list();
		for (MTab mt : allTabs) {
			if (!visibleIds.contains(mt.getAD_Tab_ID()) && !Util.isEmpty(mt.getAD_Tab_UU(), true)) {
				hiddenChildTabUUs.add(mt.getAD_Tab_UU());
			}
		}
	}

	@Override
	public boolean isHighVolume() {
		return gridTab.isHighVolume();
	}

	@Override
	public boolean isReadOnly() {
		return gridTab.isReadOnly();
	}

	@Override
	public boolean isAllowCreateNew() {
		return gridTab.isInsertRecord() && !gridTab.isReadOnly();
	}

	@Override
	public boolean isAllowDelete() {
		return !gridTab.isReadOnly();
	}

	@Override
	public MQuery getActiveQuery() {
		return gridTab.getQuery();
	}

	@Override
	public SQLFragment getExtendedFilter() {
		return gridTab.getExtendedFilter();
	}

	@Override
	public void applyQuery(MQuery query, boolean triggerAfterFind) {
		MQuery safeQuery = query != null ? query : new MQuery(gridTab.getTableName());
		gridTab.setQuery(safeQuery);
		tabPanel.query(false, 0, gridTab.getMaxQueryRecords());
		if (windowPanel != null && windowPanel.getToolbar() != null) {
			windowPanel.getToolbar().setPressed("Find", safeQuery.isActive());
		}
		if (triggerAfterFind) {
			tabPanel.onAfterFind();
		}
	}

	@Override
	public int getRowCount() {
		return gridTab.getRowCount();
	}

	@Override
	public int getCurrentRecordId() {
		return gridTab.getRecord_ID();
	}

	@Override
	public void navigateToRecord(int recordId) {
		if (recordId <= 0)
			return;
		int rowCount = gridTab.getRowCount();
		for (int i = 0; i < rowCount; i++) {
			if (gridTab.getKeyID(i) == recordId) {
				gridTab.navigate(i);
				return;
			}
		}
		// Fallback: query directly for that record ID if not in current page/result
		MQuery q = new MQuery(gridTab.getTableName());
		q.addRestriction(getKeyColumnName(), MQuery.EQUAL, recordId);
		gridTab.setQuery(q);
		tabPanel.query(false, 0, 0);
	}

	@Override
	public int[] getSelectedRecordIds() {
		int[] rows = gridTab.getSelection();
		if (rows == null || rows.length == 0)
			return new int[0];
		int[] ids = new int[rows.length];
		int count = 0;
		for (int row : rows) {
			int id = gridTab.getKeyID(row);
			if (id > 0)
				ids[count++] = id;
		}
		if (count == ids.length)
			return ids;
		int[] trimmed = new int[count];
		System.arraycopy(ids, 0, trimmed, 0, count);
		return trimmed;
	}

	@Override
	public void setRecordSelected(int recordId, boolean selected) {
		int rowCount = gridTab.getRowCount();
		for (int i = 0; i < rowCount; i++) {
			if (gridTab.getKeyID(i) == recordId) {
				if (selected)
					gridTab.addToSelection(i);
				else
					gridTab.removeFromSelection(i);
				notifySelectionChanged();
				return;
			}
		}
	}

	@Override
	public void clearSelection() {
		gridTab.clearSelection();
		notifySelectionChanged();
	}

	@Override
	public String getSortColumn() {
		return sortColumn;
	}

	@Override
	public boolean isSortAscending() {
		return sortAscending;
	}

	@Override
	public void applySort(String columnName, boolean ascending) {
		this.sortColumn = columnName;
		this.sortAscending = ascending;
		if (!Util.isEmpty(columnName, true) && gridTab.getTableModel() != null) {
			int idx = gridTab.getTableModel().findColumn(columnName);
			if (idx >= 0) {
				gridTab.getTableModel().sort(idx, ascending);
			}
		}
	}

	@Override
	public MUserQuery[] loadSavedViews() {
		return MUserQuery.get(Env.getCtx(), gridTab.getAD_Tab_ID());
	}

	@Override
	public MUserQuery getDefaultSavedView() {
		return MUserQuery.getDefaultQuery(Env.getCtx(), gridTab.getAD_Tab_ID());
	}

	@Override
	public void addSelectionChangeListener(Runnable listener) {
		if (listener != null && !selectionListeners.contains(listener))
			selectionListeners.add(listener);
	}

	@Override
	public void removeSelectionChangeListener(Runnable listener) {
		selectionListeners.remove(listener);
	}

	public void notifySelectionChanged() {
		for (Runnable r : new ArrayList<>(selectionListeners)) {
			r.run();
		}
	}

	public GridTab getGridTab() {
		return gridTab;
	}

	public ADTabpanel getTabPanel() {
		return tabPanel;
	}

	public AbstractADWindowContent getWindowPanel() {
		return windowPanel;
	}
}
