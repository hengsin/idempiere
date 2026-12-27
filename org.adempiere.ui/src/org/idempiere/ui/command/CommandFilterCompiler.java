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
 **********************************************************************/
package org.idempiere.ui.command;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;

import org.compiere.model.MColumn;
import org.compiere.model.MQuery;
import org.compiere.model.MRole;
import org.compiere.model.MTab;
import org.compiere.model.MTable;
import org.compiere.model.MWindow;
import org.compiere.util.DisplayType;
import org.compiere.util.Util;
import org.idempiere.db.util.SQLFragment;

/**
 * Security-validated compiler turning structured {@link CommandAction.OpenWindowWithFilter}
 * and quick-text find requests into parameterized {@link MQuery} instances.
 * Works identically on PostgreSQL and Oracle and never string-concatenates user values.
 */
public final class CommandFilterCompiler {

	private static final List<String> FALLBACK_TEXT_COLUMNS = List.of(
			"DocumentNo", "Value", "Name", "Description", "POReference");

	private CommandFilterCompiler() {
	}

	/**
	 * Compile a structured {@link CommandAction.OpenWindowWithFilter} into a parameterized {@link MQuery}.
	 *
	 * @param ctx    context
	 * @param action filter action
	 * @return safe {@link MQuery}
	 * @throws SecurityException        if the caller's role lacks window access or a column is restricted
	 * @throws IllegalArgumentException if the table or column metadata is invalid
	 */
	public static MQuery compile(Properties ctx, CommandAction.OpenWindowWithFilter action) {
		if (action == null) {
			throw new IllegalArgumentException("action must not be null");
		}
		MRole role = MRole.getDefault(ctx, false);
		if (role == null || role.getWindowAccess(action.windowId()) == null) {
			throw new SecurityException("Role does not have access to AD_Window_ID=" + action.windowId());
		}

		MTable table = resolvePrimaryTable(ctx, action.windowId(), action.tableName());
		if (table == null) {
			throw new IllegalArgumentException("Cannot resolve table for AD_Window_ID=" + action.windowId());
		}

		MQuery query = new MQuery(table.getTableName());
		String tablePrefix = table.getTableName() + ".";

		for (FilterPredicate predicate : action.predicates()) {
			MColumn column = validateColumn(table, predicate.columnName());
			String qualifiedCol = tablePrefix + column.getColumnName();
			addPredicateRestriction(query, qualifiedCol, predicate);
		}
		return query;
	}

	/**
	 * Compile a safe parameterized OR-joined text search across a window's primary tab
	 * selection/identifier text columns.
	 *
	 * @param ctx        context
	 * @param windowId   target AD_Window_ID
	 * @param searchText text entered by the user
	 * @return parameterized {@link MQuery} or null if no searchable text columns exist
	 */
	public static MQuery compileQuickTextFind(Properties ctx, int windowId, String searchText) {
		if (Util.isEmpty(searchText, true)) {
			return null;
		}
		MRole role = MRole.getDefault(ctx, false);
		if (role == null || role.getWindowAccess(windowId) == null) {
			return null;
		}
		MTab primaryTab = findPrimaryTab(ctx, windowId);
		if (primaryTab == null) {
			return null;
		}
		MTable table = MTable.get(ctx, primaryTab.getAD_Table_ID());
		if (table == null) {
			return null;
		}

		List<String> columns = findQuickTextColumns(table);
		if (columns.isEmpty()) {
			return null;
		}

		String likeValue = "%" + searchText.trim().toUpperCase(Locale.ROOT) + "%";
		StringBuilder sql = new StringBuilder("(");
		List<Object> params = new ArrayList<>(columns.size());
		for (int i = 0; i < columns.size(); i++) {
			if (i > 0) {
				sql.append(" OR ");
			}
			sql.append("UPPER(").append(table.getTableName()).append('.').append(columns.get(i)).append(") LIKE ?");
			params.add(likeValue);
		}
		sql.append(')');

		MQuery query = new MQuery(table.getTableName());
		query.addRestriction(new SQLFragment(sql.toString(), params));
		return query;
	}

	/**
	 * Find the primary (root level, lowest SeqNo) active tab for an AD_Window.
	 */
	public static MTab findPrimaryTab(Properties ctx, int windowId) {
		if (windowId <= 0) {
			return null;
		}
		MWindow window = MWindow.get(ctx, windowId);
		if (window == null) {
			return null;
		}
		MTab best = null;
		for (MTab tab : window.getTabs(false, null)) {
			if (!tab.isActive()) {
				continue;
			}
			if (tab.getTabLevel() == 0) {
				if (best == null || tab.getSeqNo() < best.getSeqNo()) {
					best = tab;
				}
			}
		}
		if (best == null) {
			for (MTab tab : window.getTabs(false, null)) {
				if (tab.isActive()) {
					best = tab;
					break;
				}
			}
		}
		return best;
	}

	/**
	 * Collect active, non-encrypted, non-secure, non-virtual text columns marked as
	 * selection or identifier columns (falling back to standard text columns).
	 */
	public static List<String> findQuickTextColumns(MTable table) {
		Set<String> cols = new LinkedHashSet<>();
		for (MColumn col : table.getColumns(false)) {
			if (!col.isActive() || col.isVirtualColumn() || col.isEncrypted() || col.isSecure()) {
				continue;
			}
			if (!DisplayType.isText(col.getAD_Reference_ID())) {
				continue;
			}
			if (col.isSelectionColumn() || col.isIdentifier()) {
				cols.add(col.getColumnName());
			}
		}
		if (cols.isEmpty()) {
			for (String candidate : FALLBACK_TEXT_COLUMNS) {
				MColumn col = table.getColumn(candidate);
				if (col != null && col.isActive() && !col.isVirtualColumn()
						&& !col.isEncrypted() && !col.isSecure()
						&& DisplayType.isText(col.getAD_Reference_ID())) {
					cols.add(col.getColumnName());
				}
			}
		}
		return new ArrayList<>(cols);
	}

	private static MTable resolvePrimaryTable(Properties ctx, int windowId, String requestedTableName) {
		if (!Util.isEmpty(requestedTableName, true)) {
			MTable table = MTable.get(ctx, requestedTableName.trim());
			if (table == null) {
				throw new IllegalArgumentException("Unknown table: " + requestedTableName);
			}
			return table;
		}
		MTab tab = findPrimaryTab(ctx, windowId);
		return tab != null ? MTable.get(ctx, tab.getAD_Table_ID()) : null;
	}

	private static MColumn validateColumn(MTable table, String columnName) {
		if (Util.isEmpty(columnName, true) || !columnName.matches("[A-Za-z_][A-Za-z0-9_]*")) {
			throw new IllegalArgumentException("Invalid column name: " + columnName);
		}
		MColumn column = table.getColumn(columnName);
		if (column == null || !column.isActive()) {
			throw new IllegalArgumentException("Unknown or inactive column " + columnName + " on " + table.getTableName());
		}
		if (column.isVirtualColumn()) {
			throw new IllegalArgumentException("Virtual column filtering is not allowed: " + columnName);
		}
		if (column.isEncrypted() || column.isSecure()) {
			throw new SecurityException("Encrypted or secure column filtering is not allowed: " + columnName);
		}
		return column;
	}

	private static void addPredicateRestriction(MQuery query, String qualifiedCol, FilterPredicate p) {
		Object value = p.value();
		switch (p.operator()) {
		case EQUALS:
			if (value == null) {
				query.addRestriction(new SQLFragment(qualifiedCol + " IS NULL", List.of()));
			} else {
				query.addRestriction(new SQLFragment(qualifiedCol + "=?", List.of(value)));
			}
			break;
		case NOT_EQUALS:
			if (value == null) {
				query.addRestriction(new SQLFragment(qualifiedCol + " IS NOT NULL", List.of()));
			} else {
				query.addRestriction(new SQLFragment(qualifiedCol + "<>?", List.of(value)));
			}
			break;
		case GREATER_THAN:
			requireNonNullValue(p);
			query.addRestriction(new SQLFragment(qualifiedCol + ">?", List.of(value)));
			break;
		case GREATER_OR_EQUAL:
			requireNonNullValue(p);
			query.addRestriction(new SQLFragment(qualifiedCol + ">=?", List.of(value)));
			break;
		case LESS_THAN:
			requireNonNullValue(p);
			query.addRestriction(new SQLFragment(qualifiedCol + "<?", List.of(value)));
			break;
		case LESS_OR_EQUAL:
			requireNonNullValue(p);
			query.addRestriction(new SQLFragment(qualifiedCol + "<=?", List.of(value)));
			break;
		case CONTAINS:
			requireNonNullValue(p);
			query.addRestriction(new SQLFragment(
					"UPPER(" + qualifiedCol + ") LIKE ?",
					List.of("%" + value.toString().toUpperCase(Locale.ROOT) + "%")));
			break;
		case STARTS_WITH:
			requireNonNullValue(p);
			query.addRestriction(new SQLFragment(
					"UPPER(" + qualifiedCol + ") LIKE ?",
					List.of(value.toString().toUpperCase(Locale.ROOT) + "%")));
			break;
		case IS_NULL:
			query.addRestriction(new SQLFragment(qualifiedCol + " IS NULL", List.of()));
			break;
		case IS_NOT_NULL:
			query.addRestriction(new SQLFragment(qualifiedCol + " IS NOT NULL", List.of()));
			break;
		case BETWEEN:
			requireNonNullValue(p);
			if (p.valueTo() == null) {
				throw new IllegalArgumentException("BETWEEN operator requires valueTo for " + p.columnName());
			}
			query.addRestriction(new SQLFragment(qualifiedCol + " BETWEEN ? AND ?", List.of(value, p.valueTo())));
			break;
		case IN:
			if (!(value instanceof Collection<?> col) || col.isEmpty()) {
				throw new IllegalArgumentException("IN operator requires a non-empty collection for " + p.columnName());
			}
			StringBuilder placeholders = new StringBuilder();
			List<Object> params = new ArrayList<>(col.size());
			int idx = 0;
			for (Object elem : col) {
				if (idx++ > 0) {
					placeholders.append(',');
				}
				placeholders.append('?');
				params.add(elem);
			}
			query.addRestriction(new SQLFragment(qualifiedCol + " IN (" + placeholders + ")", params));
			break;
		}
	}

	private static void requireNonNullValue(FilterPredicate p) {
		if (p.value() == null) {
			throw new IllegalArgumentException("Operator " + p.operator() + " requires a non-null value for " + p.columnName());
		}
	}
}
