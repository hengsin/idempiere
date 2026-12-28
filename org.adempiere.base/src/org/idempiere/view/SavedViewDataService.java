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
				Object key = DisplayType.isID(dt) ? parseIntOrRaw(value) : value;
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
		String expr = getColumnSqlExpr(tableName, field);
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
		if (DisplayType.isID(displayType) || displayType == DisplayType.Integer)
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
