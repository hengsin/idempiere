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

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.logging.Level;

import org.adempiere.webui.component.WListbox;
import org.adempiere.webui.editor.WEditor;
import org.adempiere.webui.editor.WYesNoEditor;
import org.adempiere.webui.event.ValueChangeEvent;
import org.adempiere.webui.info.IWhereClauseEditor;
import org.adempiere.webui.info.InfoWindow;
import org.adempiere.webui.info.InfoWindow.BaseSqlParts;
import org.compiere.minigrid.ColumnInfo;
import org.compiere.model.AccessSqlParser.TableInfo;
import org.compiere.model.GridField;
import org.compiere.model.InfoColumnVO;
import org.compiere.model.MInfoWindow;
import org.compiere.model.MQuery;
import org.compiere.model.MTab;
import org.compiere.model.MTable;
import org.compiere.model.MUserQuery;
import org.compiere.util.CLogger;
import org.compiere.util.DisplayType;
import org.compiere.util.Env;
import org.compiere.util.Util;
import org.idempiere.db.util.SQLFragment;
import org.idempiere.view.SavedViewConfig;
import org.idempiere.view.SavedViewConfig.ColumnConfig;
import org.idempiere.view.SavedViewConfig.ParameterValue;
import org.idempiere.view.SavedViewDataService;
import org.idempiere.view.SavedViewDataService.GroupRowData;
import org.idempiere.view.SavedViewDataService.TableGroupSummary;
import org.zkoss.zul.Checkbox;
import org.zkoss.zul.Listhead;
import org.zkoss.zul.Listheader;
import org.zkoss.zul.Paging;

/**
 * {@link IViewDataSource} adapter backed by an {@link InfoWindow} ({@code AD_InfoWindow}).
 * Bridges multi-table Info Window SQL ({@code SelectClause}, {@code FromClause}, {@code OtherClause}),
 * {@code parameterGrid} editors, {@code WListbox} columns, selection state, and {@code AD_InfoRelated}
 * subcontent with the Unified Saved Views framework.
 */
public class InfoWindowViewDataSource implements IViewDataSource {

	private static final CLogger log = CLogger.getCLogger(InfoWindowViewDataSource.class);

	private final InfoWindow infoWindow;
	private final List<Runnable> selectionListeners = new ArrayList<>();
	private MQuery activeQuery;
	private String sortColumn;
	private boolean sortAscending = true;

	public InfoWindowViewDataSource(InfoWindow infoWindow) {
		this.infoWindow = infoWindow;
	}

	public InfoWindow getInfoWindow() {
		return infoWindow;
	}

	@Override
	public int getWindowNo() {
		return infoWindow.getWindowNo();
	}

	@Override
	public int getTabId() {
		return 0;
	}

	@Override
	public int getInfoWindowId() {
		MInfoWindow model = infoWindow.getInfoWindowModel();
		return model != null ? model.getAD_InfoWindow_ID() : 0;
	}

	@Override
	public int getTableId() {
		MInfoWindow model = infoWindow.getInfoWindowModel();
		return model != null ? model.getAD_Table_ID() : 0;
	}

	@Override
	public String getTableName() {
		return infoWindow.getInfoTableName();
	}

	/**
	 * Main table alias from {@code FromClause}, or table name if unaliased.
	 * @return table alias or name
	 */
	public String getMainTableAlias() {
		TableInfo[] tis = infoWindow.getInfoTableInfos();
		if (tis != null && tis.length > 0) {
			if (!Util.isEmpty(tis[0].getSynonym(), true))
				return tis[0].getSynonym().trim();
			if (!Util.isEmpty(tis[0].getTableName(), true))
				return tis[0].getTableName().trim();
		}
		return getTableName();
	}

	@Override
	public String getKeyColumnName() {
		String key = infoWindow.getInfoKeyColumnName();
		if (Util.isEmpty(key, true))
			return getTableName() + "_ID";
		return key;
	}

	@Override
	public String getTabName() {
		MInfoWindow model = infoWindow.getInfoWindowModel();
		return model != null ? model.get_Translation("Name") : getTableName();
	}

	@Override
	public GridField[] getFields() {
		InfoColumnVO[] cols = infoWindow.getInfoColumnVOs();
		List<GridField> gfs = infoWindow.getInfoGridFields();
		if (cols == null || gfs == null)
			return new GridField[0];
		Properties ctx = infoWindow.getInfoContext();
		List<GridField> result = new ArrayList<>();
		Set<String> seenCols = new HashSet<>();
		int n = Math.min(cols.length, gfs.size());
		for (int i = 0; i < n; i++) {
			InfoColumnVO ic = cols[i];
			GridField gf = gfs.get(i);
			if (ic == null || gf == null || Util.isEmpty(gf.getColumnName(), true))
				continue;
			if (!ic.isDisplayed(ctx, getWindowNo()))
				continue;
			// Exclude virtual context-only parameters (SelectClause = '0' or 'NULL')
			if (!isFilterableSelectClause(ic.getSelectClause()))
				continue;
			if (seenCols.add(gf.getColumnName().toUpperCase())) {
				result.add(gf);
			}
		}
		return result.toArray(new GridField[0]);
	}

	@Override
	public GridField getField(String columnName) {
		if (Util.isEmpty(columnName, true))
			return null;
		for (GridField gf : getFields()) {
			if (columnName.equalsIgnoreCase(gf.getColumnName()))
				return gf;
		}
		return null;
	}

	/**
	 * Return groupable InfoWindow columns (both displayed columns and lookup/date/list/yesno
	 * query-criteria columns such as {@code C_BPartner_ID} or {@code M_Product_Category_ID}),
	 * excluding virtual {@code SelectClause='0'/'NULL'} expressions and deduplicated by column name and header.
	 */
	@Override
	public GridField[] getGroupableFields() {
		InfoColumnVO[] cols = infoWindow.getInfoColumnVOs();
		List<GridField> gfs = infoWindow.getInfoGridFields();
		if (cols == null || gfs == null)
			return new GridField[0];
		Properties ctx = infoWindow.getInfoContext();
		List<GridField> result = new ArrayList<>();
		Set<String> seenCols = new HashSet<>();
		Set<String> seenHeaders = new HashSet<>();
		int n = Math.min(cols.length, gfs.size());

		// Pass 1: displayed columns first
		for (int i = 0; i < n; i++) {
			InfoColumnVO ic = cols[i];
			GridField gf = gfs.get(i);
			if (ic == null || gf == null || ic.isKey() || Util.isEmpty(gf.getColumnName(), true))
				continue;
			if (!ic.isDisplayed(ctx, getWindowNo()) || !isGroupableDisplayType(gf.getDisplayType()))
				continue;
			if (!isGroupableSelectClause(ic.getSelectClause()))
				continue;
			String colKey = gf.getColumnName().toUpperCase();
			String hdrKey = !Util.isEmpty(gf.getHeader(), true) ? gf.getHeader().trim().toUpperCase() : colKey;
			if (seenCols.add(colKey) && seenHeaders.add(hdrKey)) {
				result.add(gf);
			}
		}

		// Pass 2: query-criteria columns (e.g. Product Category, Vendor, Price List Version when IsDisplayed='N')
		for (int i = 0; i < n; i++) {
			InfoColumnVO ic = cols[i];
			GridField gf = gfs.get(i);
			if (ic == null || gf == null || ic.isKey() || Util.isEmpty(gf.getColumnName(), true))
				continue;
			if (!ic.isQueryCriteria() || !isGroupableDisplayType(gf.getDisplayType()))
				continue;
			if (!isGroupableSelectClause(ic.getSelectClause()))
				continue;
			String colKey = gf.getColumnName().toUpperCase();
			String hdrKey = !Util.isEmpty(gf.getHeader(), true) ? gf.getHeader().trim().toUpperCase() : colKey;
			if (seenCols.add(colKey) && seenHeaders.add(hdrKey)) {
				result.add(gf);
			}
		}
		return result.toArray(new GridField[0]);
	}

	@Override
	public GridField getGroupField(String columnName) {
		if (Util.isEmpty(columnName, true))
			return null;
		for (GridField gf : getGroupableFields()) {
			if (columnName.equalsIgnoreCase(gf.getColumnName()))
				return gf;
		}
		return getField(columnName);
	}

	private static boolean isGroupableDisplayType(int dt) {
		return dt == DisplayType.List || dt == DisplayType.YesNo || DisplayType.isID(dt)
				|| DisplayType.isLookup(dt) || dt == DisplayType.Date || dt == DisplayType.DateTime;
	}

	private static boolean isFilterableSelectClause(String selectClause) {
		String expr = stripSelectAlias(selectClause);
		if (Util.isEmpty(expr, true))
			return false;
		return !"0".equals(expr) && !"NULL".equalsIgnoreCase(expr);
	}

	private boolean isGroupableSelectClause(String selectClause) {
		if (!isFilterableSelectClause(selectClause))
			return false;
		String expr = parseSelectExpr(stripSelectAlias(selectClause));
		if (Util.isEmpty(expr, true))
			return false;
		String upper = expr.toUpperCase();
		// Avoid correlated subqueries in GROUP BY (fails on Oracle ORA-22818 and is slow on Postgres)
		return !upper.contains("SELECT ");
	}

	private String parseSelectExpr(String expr) {
		if (Util.isEmpty(expr, true))
			return "";
		if (expr.indexOf('@') < 0)
			return expr;
		String parsed = Env.parseContext(infoWindow.getInfoContext(), getWindowNo(), expr, true, false);
		if (Util.isEmpty(parsed, true) || parsed.indexOf('@') >= 0)
			return "";
		return parsed.trim();
	}

	/**
	 * Return only InfoWindow columns configured as query criteria ({@code AD_InfoColumn.IsQueryCriteria='Y'})
	 * with a filterable SQL expression (excluding virtual {@code SelectClause='0'/'NULL'} parameters and
	 * {@link IWhereClauseEditor} controls), respecting {@code DisplayLogic} and deduplicated by column name and label.
	 */
	@Override
	public GridField[] getFilterFields() {
		List<WEditor> eds = infoWindow.getParameterEditors();
		if (eds == null || eds.isEmpty())
			return new GridField[0];
		List<GridField> result = new ArrayList<>();
		Set<String> seenCols = new HashSet<>();
		Set<String> seenHeaders = new HashSet<>();
		for (WEditor editor : eds) {
			if (editor == null || !editor.isVisible() || editor instanceof IWhereClauseEditor)
				continue;
			GridField gf = editor.getGridField();
			if (gf == null || Util.isEmpty(gf.getColumnName(), true))
				continue;
			InfoColumnVO ic = infoWindow.findInfoColumnForParameter(gf);
			if (ic == null || !ic.isQueryCriteria())
				continue;
			if (!isFilterableSelectClause(ic.getSelectClause()))
				continue;
			String colKey = gf.getColumnName().toUpperCase();
			String hdrKey = !Util.isEmpty(gf.getHeader(), true) ? gf.getHeader().trim().toUpperCase() : colKey;
			if (seenCols.add(colKey) && seenHeaders.add(hdrKey)) {
				result.add(gf);
			}
		}
		return result.toArray(new GridField[0]);
	}

	@Override
	public GridField getFilterField(String columnName) {
		if (Util.isEmpty(columnName, true))
			return null;
		for (GridField gf : getFilterFields()) {
			if (columnName.equalsIgnoreCase(gf.getColumnName()))
				return gf;
		}
		return getField(columnName);
	}

	/**
	 * Return all InfoWindow {@link GridField}s (parameter editors first, regardless of current
	 * visibility, followed by all info columns) for reliable SQL compilation and type metadata lookup.
	 * @return merged field array
	 */
	public GridField[] getAllFields() {
		List<GridField> result = new ArrayList<>();
		Set<String> seenCols = new HashSet<>();
		List<WEditor> eds = infoWindow.getParameterEditors();
		if (eds != null) {
			for (WEditor editor : eds) {
				if (editor == null || editor instanceof IWhereClauseEditor)
					continue;
				GridField gf = editor.getGridField();
				if (gf != null && !Util.isEmpty(gf.getColumnName(), true)
						&& seenCols.add(gf.getColumnName().toUpperCase())) {
					result.add(gf);
				}
			}
		}
		List<GridField> gfs = infoWindow.getInfoGridFields();
		if (gfs != null) {
			for (GridField gf : gfs) {
				if (gf != null && !Util.isEmpty(gf.getColumnName(), true)
						&& seenCols.add(gf.getColumnName().toUpperCase())) {
					result.add(gf);
				}
			}
		}
		return result.toArray(new GridField[0]);
	}

	/**
	 * Build a map of {@code ColumnName -> SQL expression} from {@code InfoColumnVO.getSelectClause()}
	 * (stripped of any trailing {@code AS alias} and with {@code @Context@} variables resolved).
	 * Prefers query-criteria columns when duplicate names exist.
	 * @return map of column name to SQL expression
	 */
	public Map<String, String> getColumnSqlMap() {
		Map<String, String> map = new HashMap<>();
		InfoColumnVO[] cols = infoWindow.getInfoColumnVOs();
		if (cols == null)
			return map;
		for (InfoColumnVO ic : cols) {
			if (ic == null || !ic.isQueryCriteria() || Util.isEmpty(ic.getColumnName(), true))
				continue;
			if (!isFilterableSelectClause(ic.getSelectClause()))
				continue;
			String expr = parseSelectExpr(stripSelectAlias(ic.getSelectClause()));
			if (!Util.isEmpty(expr, true)) {
				map.putIfAbsent(ic.getColumnName(), expr);
			}
		}
		for (InfoColumnVO ic : cols) {
			if (ic == null || Util.isEmpty(ic.getColumnName(), true))
				continue;
			if (!isFilterableSelectClause(ic.getSelectClause()))
				continue;
			String expr = parseSelectExpr(stripSelectAlias(ic.getSelectClause()));
			if (!Util.isEmpty(expr, true)) {
				map.putIfAbsent(ic.getColumnName(), expr);
			}
		}
		return map;
	}

	/**
	 * Strip trailing {@code AS alias} from an {@code AD_InfoColumn.SelectClause}.
	 * @param selectClause raw select clause
	 * @return bare SQL expression
	 */
	public static String stripSelectAlias(String selectClause) {
		if (Util.isEmpty(selectClause, true))
			return "";
		String s = selectClause.trim();
		int asIndex = s.toUpperCase().lastIndexOf(" AS ");
		if (asIndex > 0) {
			String after = s.substring(asIndex + 4).trim();
			// Only strip if the token after AS is a simple identifier (not inside parentheses)
			if (after.matches("[A-Za-z0-9_\"$]+")) {
				return s.substring(0, asIndex).trim();
			}
		}
		return s;
	}

	@Override
	public List<MTab> getVisibleChildTabs() {
		return Collections.emptyList();
	}

	@Override
	public Set<String> getHiddenChildTabUUs() {
		return Collections.emptySet();
	}

	@Override
	public boolean isHighVolume() {
		return false;
	}

	@Override
	public boolean isReadOnly() {
		return true;
	}

	@Override
	public boolean isAllowCreateNew() {
		return false;
	}

	@Override
	public boolean isAllowDelete() {
		return false;
	}

	@Override
	public boolean supportsHistoryFilter() {
		if (getTableId() <= 0)
			return false;
		MTable table = MTable.get(Env.getCtx(), getTableId());
		return table != null && table.getColumn("Updated") != null;
	}

	@Override
	public boolean supportsRowSelection() {
		return infoWindow.isInfoMultipleSelection();
	}

	@Override
	public boolean supportsRowOpenAction() {
		return infoWindow.isInfoHasZoom();
	}

	@Override
	public void setStandardTableVisible(boolean visible) {
		WListbox contentPanel = infoWindow.getInfoContentPanel();
		if (contentPanel != null)
			contentPanel.setVisible(visible);
		Paging paging = infoWindow.getInfoPaging();
		if (paging != null) {
			if (!visible)
				paging.setVisible(false);
			else
				paging.setVisible(infoWindow.getInfoRowCount() > 0 && paging.getPageCount() > 1);
		}
	}

	@Override
	public void refreshStandardTable() {
		infoWindow.applySavedViewQuery();
	}

	@Override
	public void onGroupedRowSelected(int recordId) {
		infoWindow.updateSubcontentByRecordId(recordId);
	}

	@Override
	public MQuery getActiveQuery() {
		return activeQuery;
	}

	@Override
	public SQLFragment getExtendedFilter() {
		return infoWindow.getSavedViewFilter();
	}

	@Override
	public void applyQuery(MQuery query, boolean triggerAfterFind) {
		this.activeQuery = query;
		SQLFragment filter = (query != null && query.isActive()) ? query.getSQLFilter(true) : null;
		infoWindow.setSavedViewFilter(filter);
		infoWindow.applySavedViewQuery();
	}

	public void applySqlFilter(SQLFragment filter) {
		this.activeQuery = null;
		infoWindow.setSavedViewFilter(filter);
		infoWindow.applySavedViewQuery();
	}

	@Override
	public int getRowCount() {
		return Math.max(0, infoWindow.getInfoRowCount());
	}

	@Override
	public int getCurrentRecordId() {
		int[] sel = getSelectedRecordIds();
		return sel.length > 0 ? sel[0] : 0;
	}

	@Override
	public void navigateToRecord(int recordId) {
		infoWindow.updateSubcontentByRecordId(recordId);
	}

	@Override
	public int[] getSelectedRecordIds() {
		return infoWindow.getSelectedRecordIdsForView();
	}

	@Override
	public void setRecordSelected(int recordId, boolean selected) {
		infoWindow.setRecordSelectedForView(recordId, selected);
		notifySelectionChanged();
	}

	@Override
	public void clearSelection() {
		infoWindow.clearSelectionForView();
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
		if (!Util.isEmpty(columnName, true)) {
			infoWindow.applySortByColumnName(columnName, ascending);
		}
	}

	@Override
	public MUserQuery[] loadSavedViews() {
		return MUserQuery.getForInfoWindow(Env.getCtx(), getInfoWindowId());
	}

	@Override
	public MUserQuery getDefaultSavedView() {
		return MUserQuery.getDefaultQueryForInfoWindow(Env.getCtx(), getInfoWindowId());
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

	@Override
	public List<TableGroupSummary> loadTableGroups(GridField groupField, List<GridField> sumFields) {
		if (groupField == null)
			return Collections.emptyList();
		BaseSqlParts parts = infoWindow.getBaseSqlPartsForView();
		if (parts == null || Util.isEmpty(parts.fromClause(), true))
			return Collections.emptyList();

		Map<String, String> colSqlMap = getColumnSqlMap();
		String groupSql = colSqlMap.get(groupField.getColumnName());
		if (Util.isEmpty(groupSql, true))
			return Collections.emptyList();

		return SavedViewDataService.loadTableGroupsFromSql(
				Env.getCtx(),
				parts.fromClause(),
				parts.whereClause(),
				parts.params(),
				getTableName(),
				parts.otherClause(),
				parts.distinct(),
				parts.keySqlExpr(),
				groupField,
				groupSql,
				sumFields,
				colSqlMap);
	}

	@Override
	public List<GroupRowData> loadGroupRows(GridField groupField, Object groupValue,
			List<GridField> displayFields, String sortCol, boolean sortAsc, int offset, int limit) {
		if (groupField == null)
			return Collections.emptyList();
		BaseSqlParts parts = infoWindow.getBaseSqlPartsForView();
		if (parts == null || Util.isEmpty(parts.fromClause(), true))
			return Collections.emptyList();

		Map<String, String> colSqlMap = getColumnSqlMap();
		String groupSql = colSqlMap.get(groupField.getColumnName());
		if (Util.isEmpty(groupSql, true))
			return Collections.emptyList();

		String sortExpr = !Util.isEmpty(sortCol, true) ? colSqlMap.get(sortCol) : null;
		return SavedViewDataService.loadGroupRowsFromSql(
				Env.getCtx(),
				parts.fromClause(),
				parts.whereClause(),
				parts.params(),
				getTableName(),
				parts.otherClause(),
				parts.distinct(),
				parts.keySqlExpr(),
				groupField,
				groupSql,
				groupValue,
				displayFields,
				colSqlMap,
				sortExpr,
				sortAsc,
				offset,
				limit);
	}

	// ---- InfoWindow parameterGrid state capture & restore ----

	/**
	 * Capture current non-empty values from {@code InfoWindow}'s {@code parameterGrid} editors.
	 * Disambiguates duplicate parameter column names (e.g. {@code GrandTotal >=} and {@code GrandTotal <=},
	 * or {@code DateOrdered >=} and {@code DateOrdered <=}) using {@code ColumnName#QueryOperator}.
	 * @return map of parameter key to {@link ParameterValue}
	 */
	public Map<String, ParameterValue> captureParameterValues() {
		Map<String, ParameterValue> map = new LinkedHashMap<>();
		List<WEditor> eds = infoWindow.getParameterEditors();
		List<WEditor> eds2 = infoWindow.getParameterEditors2();
		if (eds == null)
			return map;
		Set<String> duplicateCols = findDuplicateParameterColumnNames(eds);
		Set<String> usedKeys = new HashSet<>();
		for (int i = 0; i < eds.size(); i++) {
			WEditor e1 = eds.get(i);
			if (e1 == null || Util.isEmpty(e1.getColumnName(), true))
				continue;
			String paramKey = buildParameterKey(e1, i, duplicateCols, usedKeys);
			WEditor e2 = (eds2 != null && i < eds2.size()) ? eds2.get(i) : null;
			Object v1 = serializeEditorValue(e1.getValue());
			Object v2 = e2 != null ? serializeEditorValue(e2.getValue()) : null;
			ParameterValue pv = new ParameterValue(v1, v2);
			if (!pv.isEmpty()) {
				map.put(paramKey, pv);
			}
		}
		return map;
	}

	/**
	 * Capture the current {@code checkAND} toggle value, or null if not present.
	 * @return Boolean or null
	 */
	public Boolean captureMatchAllCriteria() {
		Checkbox chk = infoWindow.getCheckANDCheckbox();
		return chk != null ? Boolean.valueOf(chk.isChecked()) : null;
	}

	/**
	 * Apply saved parameter values (and optional {@code checkAND} state) into {@code InfoWindow}'s
	 * {@code parameterGrid} editors without triggering intermediate queries.
	 * @param parameterValues saved parameter map (null/empty resets to defaults)
	 * @param matchAllCriteria saved AND/OR flag (null leaves default)
	 */
	public void applyParameterValues(Map<String, ParameterValue> parameterValues, Boolean matchAllCriteria) {
		infoWindow.setSuppressQueryAfterChange(true);
		try {
			infoWindow.resetParametersOnly();
			Checkbox chk = infoWindow.getCheckANDCheckbox();
			if (chk != null) {
				chk.setChecked(matchAllCriteria == null || Boolean.TRUE.equals(matchAllCriteria));
			}
			if (parameterValues != null && !parameterValues.isEmpty()) {
				List<WEditor> eds = infoWindow.getParameterEditors();
				List<WEditor> eds2 = infoWindow.getParameterEditors2();
				if (eds != null) {
					Set<String> duplicateCols = findDuplicateParameterColumnNames(eds);
					Set<String> usedKeys = new HashSet<>();
					Set<String> consumedLegacyCols = new HashSet<>();
					for (int i = 0; i < eds.size(); i++) {
						WEditor e1 = eds.get(i);
						if (e1 == null || Util.isEmpty(e1.getColumnName(), true))
							continue;
						String colName = e1.getColumnName();
						String colUpper = colName.toUpperCase();
						String paramKey = buildParameterKey(e1, i, duplicateCols, usedKeys);
						ParameterValue pv = findParameterValue(parameterValues, paramKey);
						// Backward compatibility for legacy views that saved a bare duplicate column name:
						// apply only once to the first matching editor when no qualified key exists.
						if (pv == null && duplicateCols.contains(colUpper)
								&& !hasQualifiedParameterKey(parameterValues, colUpper)
								&& consumedLegacyCols.add(colUpper)) {
							pv = findParameterValue(parameterValues, colName);
						}
						if (pv == null)
							continue;
						applyEditorValue(e1, pv.getValue());
						WEditor e2 = (eds2 != null && i < eds2.size()) ? eds2.get(i) : null;
						if (e2 != null && pv.getValueTo() != null) {
							applyEditorValue(e2, pv.getValueTo());
						}
					}
				}
			}
		} finally {
			infoWindow.setSuppressQueryAfterChange(false);
		}
	}

	private Set<String> findDuplicateParameterColumnNames(List<WEditor> eds) {
		Set<String> seen = new HashSet<>();
		Set<String> dups = new HashSet<>();
		for (WEditor ed : eds) {
			if (ed == null || Util.isEmpty(ed.getColumnName(), true))
				continue;
			String upper = ed.getColumnName().toUpperCase();
			if (!seen.add(upper))
				dups.add(upper);
		}
		return dups;
	}

	private String buildParameterKey(WEditor editor, int index, Set<String> duplicateCols, Set<String> usedKeys) {
		String colName = editor.getColumnName();
		String colUpper = colName.toUpperCase();
		if (duplicateCols.contains(colUpper)) {
			InfoColumnVO ic = editor.getGridField() != null
					? infoWindow.findInfoColumnForParameter(editor.getGridField()) : null;
			if (ic != null && !Util.isEmpty(ic.getQueryOperator(), true)) {
				String opKey = colName + "#" + ic.getQueryOperator().trim();
				if (usedKeys.add(opKey.toUpperCase()))
					return opKey;
			}
			String idKey = colName + "#" + (ic != null && ic.getAD_InfoColumn_ID() > 0 ? ic.getAD_InfoColumn_ID() : index);
			usedKeys.add(idKey.toUpperCase());
			return idKey;
		}
		usedKeys.add(colUpper);
		return colName;
	}

	private boolean hasQualifiedParameterKey(Map<String, ParameterValue> map, String colUpper) {
		String prefix = colUpper + "#";
		for (String k : map.keySet()) {
			if (k != null && k.toUpperCase().startsWith(prefix))
				return true;
		}
		return false;
	}

	private ParameterValue findParameterValue(Map<String, ParameterValue> map, String key) {
		ParameterValue direct = map.get(key);
		if (direct != null)
			return direct;
		for (Map.Entry<String, ParameterValue> e : map.entrySet()) {
			if (key.equalsIgnoreCase(e.getKey()))
				return e.getValue();
		}
		return null;
	}

	private Object serializeEditorValue(Object val) {
		if (val == null)
			return null;
		if (val instanceof Timestamp ts)
			return ts.toString();
		if (val instanceof BigDecimal bd)
			return bd.toPlainString();
		return val;
	}

	private void applyEditorValue(WEditor editor, Object rawVal) {
		Object oldVal = editor.getValue();
		Object coerced = coerceForEditor(editor, rawVal);
		editor.setValue(coerced);
		if (editor.getGridField() != null) {
			editor.getGridField().setValue(coerced, true);
		}
		ValueChangeEvent evt = new ValueChangeEvent(editor, editor.getColumnName(), oldVal, coerced);
		infoWindow.valueChange(evt);
	}

	private Object coerceForEditor(WEditor editor, Object rawVal) {
		if (rawVal == null)
			return null;
		if (rawVal instanceof String s && s.isEmpty())
			return null;
		int dt = editor.getGridField() != null ? editor.getGridField().getDisplayType() : DisplayType.String;
		try {
			if (editor instanceof WYesNoEditor || DisplayType.YesNo == dt) {
				if (rawVal instanceof Boolean b)
					return b;
				String s = String.valueOf(rawVal).trim();
				return "Y".equalsIgnoreCase(s) || "true".equalsIgnoreCase(s);
			}
			if (DisplayType.isID(dt) || DisplayType.Integer == dt) {
				if (rawVal instanceof Integer i)
					return i;
				if (rawVal instanceof Number n)
					return Integer.valueOf(n.intValue());
				return Integer.valueOf(new BigDecimal(String.valueOf(rawVal).trim()).intValue());
			}
			if (DisplayType.isNumeric(dt)) {
				if (rawVal instanceof BigDecimal bd)
					return bd;
				if (rawVal instanceof Number n)
					return new BigDecimal(n.toString());
				return new BigDecimal(String.valueOf(rawVal).trim());
			}
			if (DisplayType.isDate(dt)) {
				if (rawVal instanceof Timestamp ts)
					return ts;
				String s = String.valueOf(rawVal).trim();
				try {
					return Timestamp.valueOf(s);
				} catch (IllegalArgumentException ignored) {
					if (s.length() == 10)
						return Timestamp.valueOf(LocalDate.parse(s).atStartOfDay());
					return Timestamp.valueOf(LocalDateTime.parse(s));
				}
			}
		} catch (Exception e) {
			log.log(Level.FINE, "Could not coerce saved parameter " + editor.getColumnName() + "=" + rawVal, e);
		}
		return String.valueOf(rawVal);
	}

	// ---- InfoWindow WListbox column visibility capture & apply ----

	/**
	 * Capture current column visibility from {@code WListbox} headers.
	 * @return list of {@link ColumnConfig}
	 */
	public List<ColumnConfig> captureColumnConfigs() {
		List<ColumnConfig> configs = new ArrayList<>();
		WListbox listbox = infoWindow.getInfoContentPanel();
		ColumnInfo[] layoutCols = infoWindow.getInfoLayoutColumns();
		if (listbox == null || listbox.getListhead() == null || layoutCols == null)
			return configs;
		Listhead head = listbox.getListhead();
		List<Listheader> headers = head.getChildren();
		int n = Math.min(headers.size(), layoutCols.length);
		for (int i = 1; i < n; i++) {
			ColumnInfo ci = layoutCols[i];
			Listheader lh = headers.get(i);
			if (ci == null || Util.isEmpty(ci.getColumnName(), true))
				continue;
			configs.add(new ColumnConfig(0, ci.getColumnName(), lh.isVisible(), lh.getWidth()));
		}
		return configs;
	}

	/**
	 * Apply saved column visibility overrides onto {@code WListbox} headers.
	 * Passing null or empty restores all columns to visible.
	 * @param configs column configs from {@link SavedViewConfig#getColumns()}
	 */
	public void applyColumnConfigs(List<ColumnConfig> configs) {
		WListbox listbox = infoWindow.getInfoContentPanel();
		ColumnInfo[] layoutCols = infoWindow.getInfoLayoutColumns();
		if (listbox == null || listbox.getListhead() == null || layoutCols == null)
			return;
		Map<String, ColumnConfig> byName = new HashMap<>();
		if (configs != null) {
			for (ColumnConfig cc : configs) {
				if (cc != null && !Util.isEmpty(cc.getColumnName(), true))
					byName.put(cc.getColumnName().toUpperCase(), cc);
			}
		}
		List<Listheader> headers = listbox.getListhead().getChildren();
		int n = Math.min(headers.size(), layoutCols.length);
		for (int i = 1; i < n; i++) {
			ColumnInfo ci = layoutCols[i];
			Listheader lh = headers.get(i);
			if (ci == null || Util.isEmpty(ci.getColumnName(), true))
				continue;
			if (byName.isEmpty()) {
				lh.setVisible(true);
			} else {
				ColumnConfig cc = byName.get(ci.getColumnName().toUpperCase());
				if (cc != null) {
					lh.setVisible(cc.isVisible());
				}
			}
		}
	}
}
