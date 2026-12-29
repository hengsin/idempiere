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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.compiere.model.GridField;
import org.compiere.model.MQuery;
import org.compiere.model.MTab;
import org.compiere.model.MTable;
import org.compiere.model.MUserQuery;
import org.compiere.model.PO;
import org.compiere.util.Env;
import org.idempiere.db.util.SQLFragment;
import org.idempiere.view.SavedViewDataService;
import org.idempiere.view.SavedViewDataService.GroupRowData;
import org.idempiere.view.SavedViewDataService.TableGroupSummary;

/**
 * Adapter decoupling Unified Saved Views UI and layout renderers from {@code GridTab}
 * so {@code InfoWindow} and other surfaces can reuse the same components.
 */
public interface IViewDataSource {

	int getWindowNo();

	int getTabId();

	int getInfoWindowId();

	int getTableId();

	String getTableName();

	String getKeyColumnName();

	String getTabName();

	GridField[] getFields();

	GridField getField(String columnName);

	/**
	 * Fields eligible for filtering in {@link AdvancedQueryBuilderPanel}.
	 * Defaults to {@link #getFields()}; {@code InfoWindow} overrides this to respect
	 * {@code AD_InfoColumn.IsQueryCriteria} and deduplicate columns.
	 */
	default GridField[] getFilterFields() {
		return getFields();
	}

	/**
	 * Look up a filter-eligible {@link GridField} by column name.
	 */
	default GridField getFilterField(String columnName) {
		return getField(columnName);
	}

	/**
	 * Fields eligible for server-side grouping in {@link TableViewRenderer}.
	 * Defaults to {@link #getFields()}; {@code InfoWindow} overrides this to include
	 * lookup/date criteria columns (such as {@code C_BPartner_ID} or {@code M_Product_Category_ID})
	 * and deduplicate columns.
	 */
	default GridField[] getGroupableFields() {
		return getFields();
	}

	/**
	 * Look up a groupable {@link GridField} by column name.
	 */
	default GridField getGroupField(String columnName) {
		return getField(columnName);
	}

	List<MTab> getVisibleChildTabs();

	Set<String> getHiddenChildTabUUs();

	boolean isHighVolume();

	boolean isReadOnly();

	boolean isAllowCreateNew();

	boolean isAllowDelete();

	MQuery getActiveQuery();

	SQLFragment getExtendedFilter();

	void applyQuery(MQuery query, boolean triggerAfterFind);

	int getRowCount();

	int getCurrentRecordId();

	void navigateToRecord(int recordId);

	int[] getSelectedRecordIds();

	void setRecordSelected(int recordId, boolean selected);

	void clearSelection();

	String getSortColumn();

	boolean isSortAscending();

	void applySort(String columnName, boolean ascending);

	MUserQuery[] loadSavedViews();

	MUserQuery getDefaultSavedView();

	void addSelectionChangeListener(Runnable listener);

	void removeSelectionChangeListener(Runnable listener);

	/**
	 * Whether this data source is backed by an {@code AD_InfoWindow}.
	 */
	default boolean isInfoWindow() {
		return getInfoWindowId() > 0;
	}

	/**
	 * Whether the Advanced Query Builder should show the History preset selector.
	 */
	default boolean supportsHistoryFilter() {
		return !isInfoWindow();
	}

	/**
	 * Whether rows support multi-selection checkboxes in grouped/plugin renderers.
	 */
	default boolean supportsRowSelection() {
		return true;
	}

	/**
	 * Whether rows expose an open/zoom action button in grouped/plugin renderers.
	 */
	default boolean supportsRowOpenAction() {
		return true;
	}

	/**
	 * Show or hide the host's native ungrouped table component (used by non-GridView hosts such as {@code InfoWindow}).
	 */
	default void setStandardTableVisible(boolean visible) {
	}

	/**
	 * Refresh the host's native ungrouped table component (used by non-GridView hosts such as {@code InfoWindow}).
	 */
	default void refreshStandardTable() {
	}

	/**
	 * Notify the host that a record row was clicked in a grouped or plugin layout (e.g. to refresh related info tabs).
	 */
	default void onGroupedRowSelected(int recordId) {
	}

	/**
	 * Load server-side grouped accordion headers with {@code COUNT(*)} and {@code SUM(...)}.
	 */
	default List<TableGroupSummary> loadTableGroups(GridField groupField, List<GridField> sumFields) {
		return SavedViewDataService.loadTableGroups(
				Env.getCtx(), getTableName(), groupField, sumFields,
				getActiveQuery(), getExtendedFilter());
	}

	/**
	 * Load a bounded page of grouped rows (record ID + column values) for an expanded group header.
	 */
	default List<GroupRowData> loadGroupRows(GridField groupField, Object groupValue,
			List<GridField> displayFields, String sortColumn, boolean sortAscending, int offset, int limit) {
		List<Integer> ids = SavedViewDataService.loadGroupRecordIds(
				Env.getCtx(), getTableName(), getKeyColumnName(),
				groupField, groupValue, getActiveQuery(), getExtendedFilter(),
				sortColumn, sortAscending, offset, limit);
		List<GroupRowData> rows = new ArrayList<>(ids.size());
		MTable table = MTable.get(Env.getCtx(), getTableName());
		if (table == null)
			return rows;
		for (int recId : ids) {
			PO po = table.getPO(recId, null);
			if (po == null)
				continue;
			Map<String, Object> vals = new LinkedHashMap<>();
			if (displayFields != null) {
				for (GridField df : displayFields) {
					vals.put(df.getColumnName(), po.get_Value(df.getColumnName()));
				}
			}
			rows.add(new GroupRowData(recId, vals));
		}
		return rows;
	}
}
