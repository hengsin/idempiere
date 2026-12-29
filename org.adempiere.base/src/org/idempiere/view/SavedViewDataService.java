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
package org.idempiere.view;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.logging.Level;

import org.adempiere.exceptions.DBException;
import org.compiere.model.GridField;
import org.compiere.model.MQuery;
import org.compiere.model.MRole;
import org.compiere.util.CLogger;
import org.compiere.util.DB;
import org.compiere.util.DisplayType;
import org.compiere.util.Util;
import org.idempiere.db.util.SQLFragment;

/**
 * Server-side query service for Unified Saved Views.
 * Supports Grouped Table accordions across PostgreSQL and Oracle.
 */
public class SavedViewDataService {

	private static final CLogger log = CLogger.getCLogger(SavedViewDataService.class);

	public static final int DEFAULT_PAGE_SIZE = 20;

	/**
	 * Summary row for a server-side grouped accordion header in Table view.
	 */
	public record TableGroupSummary(Object groupValue, String displayLabel, int recordCount,
			Map<String, BigDecimal> sums) {
	}

	/**
	 * Single record row inside an expanded grouped table section.
	 */
	public record GroupRowData(int recordId, Map<String, Object> values) {
	}

	private SavedViewDataService() {
	}

	/**
	 * Load server-side grouped accordion headers with {@code COUNT(*)} and {@code SUM(...)}
	 * across the entire filtered dataset (respecting {@link MRole#addAccessSQL}).
	 */
	public static List<TableGroupSummary> loadTableGroups(Properties ctx, String tableName,
			GridField groupField, List<GridField> sumFields, MQuery activeQuery, SQLFragment extendedFilter) {
		if (groupField == null || Util.isEmpty(tableName, true))
			return Collections.emptyList();

		String groupExpr = getGroupSqlExpr(tableName, groupField);
		StringBuilder select = new StringBuilder("SELECT ")
				.append(groupExpr).append(" AS grp_val, COUNT(*) AS grp_cnt");

		List<String> validSumCols = new ArrayList<>();
		if (sumFields != null) {
			for (GridField sf : sumFields) {
				if (sf != null && DisplayType.isNumeric(sf.getDisplayType()) && !sf.isEncrypted()) {
					select.append(", COALESCE(SUM(").append(getColumnSqlExpr(tableName, sf)).append("), 0) AS sum_")
							.append(validSumCols.size());
					validSumCols.add(sf.getColumnName());
				}
			}
		}

		List<Object> params = new ArrayList<>();
		String whereSql = buildCombinedWhere(tableName, activeQuery, extendedFilter, params);
		select.append(" FROM ").append(tableName);
		if (!Util.isEmpty(whereSql, true))
			select.append(" WHERE ").append(whereSql);

		String sql = MRole.getDefault(ctx, false).addAccessSQL(select.toString(), tableName,
				MRole.SQL_FULLYQUALIFIED, MRole.SQL_RO)
				+ " GROUP BY " + groupExpr + " ORDER BY " + groupExpr;

		List<TableGroupSummary> results = new ArrayList<>();
		PreparedStatement pstmt = null;
		ResultSet rs = null;
		try {
			pstmt = DB.prepareStatement(sql, null);
			DB.setParameters(pstmt, params);
			rs = pstmt.executeQuery();
			while (rs.next()) {
				Object val = rs.getObject(1);
				int cnt = rs.getInt(2);
				Map<String, BigDecimal> sums = new LinkedHashMap<>();
				for (int i = 0; i < validSumCols.size(); i++) {
					BigDecimal sum = rs.getBigDecimal(3 + i);
					sums.put(validSumCols.get(i), sum != null ? sum : BigDecimal.ZERO);
				}
				String label;
				if ((groupField.getDisplayType() == DisplayType.Date || groupField.getDisplayType() == DisplayType.DateTime)
						&& val instanceof Timestamp ts) {
					label = DisplayType.getDateFormat(DisplayType.Date).format(ts);
				} else {
					label = resolveDisplayLabel(ctx, groupField, val);
				}
				results.add(new TableGroupSummary(val, label, cnt, sums));
			}
		} catch (SQLException e) {
			throw new DBException(e, sql);
		} finally {
			DB.close(rs, pstmt);
		}
		return results;
	}

	/**
	 * Load a bounded page of record IDs belonging to a specific Table group header.
	 */
	public static List<Integer> loadGroupRecordIds(Properties ctx, String tableName, String keyColumnName,
			GridField groupField, Object groupValue, MQuery activeQuery, SQLFragment extendedFilter,
			String sortColumn, boolean sortAscending, int offset, int limit) {
		List<Object> params = new ArrayList<>();
		String whereSql = buildCombinedWhere(tableName, activeQuery, extendedFilter, params);
		String groupExpr = getGroupSqlExpr(tableName, groupField);
		String groupCond = groupValue == null ? groupExpr + " IS NULL" : groupExpr + " = ?";
		if (groupValue != null)
			params.add(normalizeBindValue(groupValue, groupField.getDisplayType()));

		String fullWhere = Util.isEmpty(whereSql, true) ? groupCond : "(" + whereSql + ") AND " + groupCond;
		String orderBy = buildOrderBy(tableName, keyColumnName, sortColumn, sortAscending);
		String baseSql = "SELECT " + tableName + "." + keyColumnName + " FROM " + tableName
				+ " WHERE " + fullWhere;
		String securedSql = MRole.getDefault(ctx, false).addAccessSQL(baseSql, tableName,
				MRole.SQL_FULLYQUALIFIED, MRole.SQL_RO) + " ORDER BY " + orderBy;
		int pageStart = Math.max(1, offset + 1);
		int pageEnd = offset + (limit > 0 ? limit : DEFAULT_PAGE_SIZE);
		String pagedSql = DB.getDatabase().addPagingSQL(securedSql, pageStart, pageEnd);

		List<Integer> ids = new ArrayList<>();
		PreparedStatement pstmt = null;
		ResultSet rs = null;
		try {
			pstmt = DB.prepareStatement(pagedSql, null);
			DB.setParameters(pstmt, params);
			rs = pstmt.executeQuery();
			while (rs.next()) {
				ids.add(rs.getInt(1));
			}
		} catch (SQLException e) {
			throw new DBException(e, pagedSql);
		} finally {
			DB.close(rs, pstmt);
		}
		return ids;
	}

	/**
	 * Load server-side grouped accordion headers from an arbitrary multi-table SQL source
	 * (e.g. {@code AD_InfoWindow} {@code FromClause} + combined {@code WHERE} + optional {@code OtherClause}).
	 * Safe on both PostgreSQL and Oracle.
	 */
	public static List<TableGroupSummary> loadTableGroupsFromSql(Properties ctx, String fromClause,
			String whereClause, List<Object> whereParams, String mainTableName, String otherClause,
			boolean distinct, String keySqlExpr, GridField groupField, String groupColumnSql,
			List<GridField> sumFields, Map<String, String> sumColumnSqlMap) {
		if (groupField == null || Util.isEmpty(fromClause, true) || Util.isEmpty(groupColumnSql, true))
			return Collections.emptyList();

		String groupExpr = wrapDateGroupExpr(groupColumnSql, groupField);
		List<String> validSumCols = new ArrayList<>();
		List<String> validSumExprs = new ArrayList<>();
		if (sumFields != null) {
			for (GridField sf : sumFields) {
				if (sf != null && DisplayType.isNumeric(sf.getDisplayType()) && !sf.isEncrypted()) {
					String expr = sumColumnSqlMap != null ? sumColumnSqlMap.get(sf.getColumnName()) : null;
					if (isSafeAggregateExpr(expr)) {
						validSumCols.add(sf.getColumnName());
						validSumExprs.add(expr);
					}
				}
			}
		}

		String sql;
		boolean wrapSubquery = distinct || !Util.isEmpty(otherClause, true);
		if (wrapSubquery) {
			StringBuilder inner = new StringBuilder(distinct ? "SELECT DISTINCT " : "SELECT ");
			inner.append(keySqlExpr).append(" AS sv_key, ").append(groupExpr).append(" AS sv_grp");
			for (int i = 0; i < validSumExprs.size(); i++) {
				inner.append(", ").append(validSumExprs.get(i)).append(" AS sv_sum_").append(i);
			}
			inner.append(" FROM ").append(fromClause);
			if (!Util.isEmpty(whereClause, true))
				inner.append(" WHERE ").append(whereClause);
			String securedInner = MRole.getDefault(ctx, false).addAccessSQL(inner.toString(), mainTableName,
					MRole.SQL_FULLYQUALIFIED, MRole.SQL_RO);
			if (!Util.isEmpty(otherClause, true))
				securedInner = securedInner + " " + otherClause;

			StringBuilder outer = new StringBuilder("SELECT sv_grp AS grp_val, COUNT(*) AS grp_cnt");
			for (int i = 0; i < validSumCols.size(); i++) {
				outer.append(", COALESCE(SUM(sv_sum_").append(i).append("), 0) AS sum_").append(i);
			}
			outer.append(" FROM (").append(securedInner).append(") sv_sub GROUP BY sv_grp ORDER BY sv_grp");
			sql = outer.toString();
		} else {
			StringBuilder select = new StringBuilder("SELECT ")
					.append(groupExpr).append(" AS grp_val, COUNT(*) AS grp_cnt");
			for (int i = 0; i < validSumExprs.size(); i++) {
				select.append(", COALESCE(SUM(").append(validSumExprs.get(i)).append("), 0) AS sum_").append(i);
			}
			select.append(" FROM ").append(fromClause);
			if (!Util.isEmpty(whereClause, true))
				select.append(" WHERE ").append(whereClause);
			sql = MRole.getDefault(ctx, false).addAccessSQL(select.toString(), mainTableName,
					MRole.SQL_FULLYQUALIFIED, MRole.SQL_RO)
					+ " GROUP BY " + groupExpr + " ORDER BY " + groupExpr;
		}

		List<TableGroupSummary> results = new ArrayList<>();
		PreparedStatement pstmt = null;
		ResultSet rs = null;
		try {
			pstmt = DB.prepareStatement(sql, null);
			if (whereParams != null && !whereParams.isEmpty())
				DB.setParameters(pstmt, whereParams);
			rs = pstmt.executeQuery();
			while (rs.next()) {
				Object val = rs.getObject(1);
				int cnt = rs.getInt(2);
				Map<String, BigDecimal> sums = new LinkedHashMap<>();
				for (int i = 0; i < validSumCols.size(); i++) {
					BigDecimal sum = rs.getBigDecimal(3 + i);
					sums.put(validSumCols.get(i), sum != null ? sum : BigDecimal.ZERO);
				}
				String label;
				if ((groupField.getDisplayType() == DisplayType.Date || groupField.getDisplayType() == DisplayType.DateTime)
						&& val instanceof Timestamp ts) {
					label = DisplayType.getDateFormat(DisplayType.Date).format(ts);
				} else {
					label = resolveDisplayLabel(ctx, groupField, val);
				}
				results.add(new TableGroupSummary(val, label, cnt, sums));
			}
		} catch (SQLException e) {
			throw new DBException(e, sql);
		} finally {
			DB.close(rs, pstmt);
		}
		return results;
	}

	/**
	 * Load a bounded page of grouped rows (record ID + column values) from a multi-table SQL source
	 * (e.g. {@code AD_InfoWindow}) so joined and calculated columns render accurately inside expanded groups.
	 */
	public static List<GroupRowData> loadGroupRowsFromSql(Properties ctx, String fromClause,
			String whereClause, List<Object> whereParams, String mainTableName, String otherClause,
			boolean distinct, String keySqlExpr, GridField groupField, String groupColumnSql,
			Object groupValue, List<GridField> displayFields, Map<String, String> displayColumnSqlMap,
			String sortSqlExpr, boolean sortAscending, int offset, int limit) {
		if (groupField == null || Util.isEmpty(fromClause, true) || Util.isEmpty(groupColumnSql, true))
			return Collections.emptyList();

		String groupExpr = wrapDateGroupExpr(groupColumnSql, groupField);
		List<GridField> validDisplay = new ArrayList<>();
		List<String> validDisplayExprs = new ArrayList<>();
		if (displayFields != null) {
			for (GridField df : displayFields) {
				if (df == null)
					continue;
				String expr = displayColumnSqlMap != null ? displayColumnSqlMap.get(df.getColumnName()) : null;
				if (!Util.isEmpty(expr, true)) {
					validDisplay.add(df);
					validDisplayExprs.add(expr);
				}
			}
		}

		List<Object> params = new ArrayList<>();
		if (whereParams != null && !whereParams.isEmpty())
			params.addAll(whereParams);

		String dir = sortAscending ? " ASC" : " DESC";
		String securedSql;
		boolean wrapSubquery = distinct || !Util.isEmpty(otherClause, true);
		if (wrapSubquery) {
			StringBuilder inner = new StringBuilder(distinct ? "SELECT DISTINCT " : "SELECT ");
			inner.append(keySqlExpr).append(" AS sv_key, ").append(groupExpr).append(" AS sv_grp");
			for (int i = 0; i < validDisplayExprs.size(); i++) {
				inner.append(", ").append(validDisplayExprs.get(i)).append(" AS sv_col_").append(i);
			}
			inner.append(" FROM ").append(fromClause);
			if (!Util.isEmpty(whereClause, true))
				inner.append(" WHERE ").append(whereClause);
			String securedInner = MRole.getDefault(ctx, false).addAccessSQL(inner.toString(), mainTableName,
					MRole.SQL_FULLYQUALIFIED, MRole.SQL_RO);
			if (!Util.isEmpty(otherClause, true))
				securedInner = securedInner + " " + otherClause;

			StringBuilder outer = new StringBuilder("SELECT sv_key");
			for (int i = 0; i < validDisplay.size(); i++) {
				outer.append(", sv_col_").append(i);
			}
			outer.append(" FROM (").append(securedInner).append(") sv_sub WHERE ");
			if (groupValue == null) {
				outer.append("sv_grp IS NULL");
			} else {
				outer.append("sv_grp = ?");
				params.add(normalizeBindValue(groupValue, groupField.getDisplayType()));
			}
			outer.append(" ORDER BY sv_key").append(dir);
			securedSql = outer.toString();
		} else {
			StringBuilder select = new StringBuilder("SELECT ").append(keySqlExpr);
			for (String expr : validDisplayExprs) {
				select.append(", ").append(expr);
			}
			select.append(" FROM ").append(fromClause);
			String groupCond = groupValue == null ? groupExpr + " IS NULL" : groupExpr + " = ?";
			if (groupValue != null)
				params.add(normalizeBindValue(groupValue, groupField.getDisplayType()));
			String fullWhere = Util.isEmpty(whereClause, true) ? groupCond : "(" + whereClause + ") AND " + groupCond;
			select.append(" WHERE ").append(fullWhere);

			String orderBy = !Util.isEmpty(sortSqlExpr, true)
					? sortSqlExpr + dir + ", " + keySqlExpr + dir
					: keySqlExpr + dir;
			securedSql = MRole.getDefault(ctx, false).addAccessSQL(select.toString(), mainTableName,
					MRole.SQL_FULLYQUALIFIED, MRole.SQL_RO) + " ORDER BY " + orderBy;
		}

		int pageStart = Math.max(1, offset + 1);
		int pageEnd = offset + (limit > 0 ? limit : DEFAULT_PAGE_SIZE);
		String pagedSql = DB.getDatabase().addPagingSQL(securedSql, pageStart, pageEnd);

		List<GroupRowData> rows = new ArrayList<>();
		PreparedStatement pstmt = null;
		ResultSet rs = null;
		try {
			pstmt = DB.prepareStatement(pagedSql, null);
			if (!params.isEmpty())
				DB.setParameters(pstmt, params);
			rs = pstmt.executeQuery();
			while (rs.next()) {
				int recId = rs.getInt(1);
				Map<String, Object> vals = new LinkedHashMap<>();
				for (int i = 0; i < validDisplay.size(); i++) {
					vals.put(validDisplay.get(i).getColumnName(), rs.getObject(2 + i));
				}
				rows.add(new GroupRowData(recId, vals));
			}
		} catch (SQLException e) {
			throw new DBException(e, pagedSql);
		} finally {
			DB.close(rs, pstmt);
		}
		return rows;
	}

	/**
	 * Resolve a human-readable display string for a column value (handling List, FK Lookup, Yes/No, Date, Null).
	 */
	public static String resolveDisplayLabel(Properties ctx, GridField field, Object value) {
		if (value == null)
			return "(Empty)";
		if (field == null)
			return String.valueOf(value);
		try {
			int dt = field.getDisplayType();
			if (DisplayType.YesNo == dt) {
				return "Y".equalsIgnoreCase(String.valueOf(value)) ? "Yes" : "No";
			}
			if (field.getLookup() != null) {
				Object key = isIdLikeDisplayType(dt) ? parseIntOrRaw(value) : value;
				String display = field.getLookup().getDisplay(key);
				if (!Util.isEmpty(display, true))
					return display;
			}
			if (DisplayType.isDate(dt) && value instanceof Timestamp ts) {
				return DisplayType.getDateFormat(dt).format(ts);
			}
			if (DisplayType.isNumeric(dt) && value instanceof Number n) {
				return DisplayType.getNumberFormat(dt).format(n);
			}
		} catch (Exception e) {
			log.log(Level.FINE, "Could not resolve display for " + field.getColumnName() + "=" + value, e);
		}
		return String.valueOf(value);
	}

	// ---- Internal SQL helpers ----

	private static String buildCombinedWhere(String tableName, MQuery activeQuery, SQLFragment extendedFilter,
			List<Object> params) {
		List<String> parts = new ArrayList<>();
		if (extendedFilter != null && !Util.isEmpty(extendedFilter.sqlClause(), true)) {
			parts.add("(" + extendedFilter.sqlClause() + ")");
			if (extendedFilter.parameters() != null)
				params.addAll(extendedFilter.parameters());
		}
		if (activeQuery != null && activeQuery.isActive()) {
			SQLFragment qFrag = activeQuery.getSQLFilter(true);
			if (qFrag != null && !Util.isEmpty(qFrag.sqlClause(), true)) {
				parts.add("(" + qFrag.sqlClause() + ")");
				if (qFrag.parameters() != null)
					params.addAll(qFrag.parameters());
			}
		}
		return String.join(" AND ", parts);
	}

	private static String getGroupSqlExpr(String tableName, GridField field) {
		return wrapDateGroupExpr(getColumnSqlExpr(tableName, field), field);
	}

	private static String wrapDateGroupExpr(String expr, GridField field) {
		int dt = field.getDisplayType();
		if (dt == DisplayType.Date || dt == DisplayType.DateTime) {
			return DB.isPostgreSQL() ? "DATE_TRUNC('day', " + expr + ")" : "TRUNC(" + expr + ")";
		}
		return expr;
	}

	private static String getColumnSqlExpr(String tableName, GridField field) {
		if (!Util.isEmpty(field.getVO().ColumnSQL, true))
			return "(" + field.getVO().ColumnSQL + ")";
		return tableName + "." + field.getColumnName();
	}

	private static String buildOrderBy(String tableName, String keyColumnName, String sortColumn, boolean sortAscending) {
		String dir = sortAscending ? " ASC" : " DESC";
		if (!Util.isEmpty(sortColumn, true) && sortColumn.matches("[A-Za-z0-9_]+")) {
			return tableName + "." + sortColumn + dir + ", " + tableName + "." + keyColumnName + dir;
		}
		return tableName + "." + keyColumnName + dir;
	}

	private static Object normalizeBindValue(Object value, int displayType) {
		if (value == null)
			return null;
		if (isIdLikeDisplayType(displayType) || displayType == DisplayType.Integer)
			return parseIntOrRaw(value);
		if (DisplayType.isNumeric(displayType) && !(value instanceof BigDecimal)) {
			if (value instanceof Number n)
				return new BigDecimal(n.toString());
			try {
				return new BigDecimal(value.toString().trim());
			} catch (NumberFormatException e) {
				return value;
			}
		}
		return value;
	}

	private static boolean isIdLikeDisplayType(int dt) {
		return DisplayType.isID(dt)
				|| dt == DisplayType.ChosenMultipleSelectionSearch
				|| dt == DisplayType.ChosenMultipleSelectionTable;
	}

	private static boolean isSafeAggregateExpr(String expr) {
		if (Util.isEmpty(expr, true))
			return false;
		String upper = expr.toUpperCase();
		if (upper.contains("@"))
			return false;
		if (upper.contains("SELECT ") || upper.contains("SELECT\t") || upper.contains("SELECT\n"))
			return false;
		if (upper.contains("SUM(") || upper.contains("COUNT(") || upper.contains("AVG(")
				|| upper.contains("MIN(") || upper.contains("MAX("))
			return false;
		return true;
	}

	private static Object parseIntOrRaw(Object val) {
		if (val instanceof Integer i)
			return i;
		if (val instanceof Number n)
			return n.intValue();
		try {
			return Integer.valueOf(val.toString().trim());
		} catch (NumberFormatException e) {
			return val;
		}
	}
}
