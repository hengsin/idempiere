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

import java.util.List;
import java.util.Set;

import org.compiere.model.GridField;
import org.compiere.model.MQuery;
import org.compiere.model.MTab;
import org.compiere.model.MUserQuery;
import org.idempiere.db.util.SQLFragment;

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
}
