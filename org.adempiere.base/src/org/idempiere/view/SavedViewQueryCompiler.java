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
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Pattern;

import org.compiere.model.GridField;
import org.compiere.model.MColumn;
import org.compiere.model.MQuery;
import org.compiere.model.MTab;
import org.compiere.model.MTable;
import org.compiere.model.MUserQuery;
import org.compiere.util.DisplayType;
import org.compiere.util.Msg;
import org.compiere.util.Util;
import org.idempiere.db.util.SQLFragment;
import org.idempiere.view.FilterGroup.MatchMode;

/**
 * Compiles and converts between:
 * <ul>
 *   <li>Legacy {@code AD_UserQuery.Code} ({@code <^>}, {@code <~>}, {@code <#>}, {@code @SQL=})</li>
 *   <li>Structured {@link FilterGroup} / {@link FilterPredicate} AST</li>
 *   <li>Parameterized {@link MQuery} / {@link SQLFragment} (PostgreSQL &amp; Oracle safe)</li>
 * </ul>
 */
public class SavedViewQueryCompiler {

	public static final String FIELD_SEPARATOR = "<^>";
	public static final String SEGMENT_SEPARATOR = "<~>";
	public static final String HISTORY_SEPARATOR = "<#>";

	private static final int INDEX_COLUMNNAME = 0;
	private static final int INDEX_OPERATOR = 1;
	private static final int INDEX_VALUE = 2;
	private static final int INDEX_VALUE2 = 3;
	private static final int INDEX_ANDOR = 4;
	private static final int INDEX_LEFTBRACKET = 5;
	private static final int INDEX_RIGHTBRACKET = 6;
	private static final int INDEX_TABLE = 7;

	private static final int ORACLE_IN_CHUNK_SIZE = 999;
	private static final Pattern CSV_INT_IDS_PATTERN = Pattern.compile("^\\s*\\d+(\\s*,\\s*\\d+)+\\s*$");
	private static final Pattern SINGLE_INT_ID_PATTERN = Pattern.compile("^\\s*\\d+\\s*$");

	private SavedViewQueryCompiler() {
	}

	/**
	 * Resolve effective {@link FilterGroup} for an {@link MUserQuery}.
	 * Prefers structured {@code ViewConfig.filterTree}; falls back to parsing legacy {@code Code}.
	 *
	 * @param userQuery saved view record
	 * @param hiddenTabUUs set of child tab UUIDs hidden from current window (IDEMPIERE-6796)
	 * @return {@link FilterGroup} (never null)
	 */
	public static FilterGroup parseUserQuery(MUserQuery userQuery, Set<String> hiddenTabUUs) {
		if (userQuery == null)
			return new FilterGroup(MatchMode.ALL);
		SavedViewConfig config = userQuery.getSavedViewConfig();
		if (config.getFilterTree() != null && !config.getFilterTree().isEmpty()) {
			validateNoHiddenTabs(config.getFilterTree(), hiddenTabUUs);
			return config.getFilterTree().copy();
		}
		return parseLegacyCode(userQuery.getCode(), hiddenTabUUs);
	}

	/**
	 * Verify no predicate references a hidden child tab UUID.
	 * @param group filter tree
	 * @param hiddenTabUUs hidden tab UUID set
	 */
	public static void validateNoHiddenTabs(FilterGroup group, Set<String> hiddenTabUUs) {
		if (group == null || hiddenTabUUs == null || hiddenTabUUs.isEmpty())
			return;
		for (FilterPredicate p : group.getPredicates()) {
			if (!Util.isEmpty(p.getTabUU(), true) && hiddenTabUUs.contains(p.getTabUU())) {
				throw new IllegalArgumentException("Filter references hidden tab: " + p.getTabUU());
			}
		}
		for (FilterGroup child : group.getGroups()) {
			validateNoHiddenTabs(child, hiddenTabUUs);
		}
	}

	/**
	 * Parse legacy {@code AD_UserQuery.Code} into a {@link FilterGroup}.
	 * Handles {@code @SQL=} clauses, {@code <^>}/{@code <~>} segments, and {@code <#>} history markers.
	 *
	 * @param code legacy query code
	 * @param hiddenTabUUs hidden child tab UUIDs to reject
	 * @return parsed {@link FilterGroup}
	 */
	public static FilterGroup parseLegacyCode(String code, Set<String> hiddenTabUUs) {
		FilterGroup root = new FilterGroup(MatchMode.ALL);
		if (Util.isEmpty(code, true))
			return root;

		if (code.startsWith(MColumn.VIRTUAL_UI_COLUMN_PREFIX)) {
			int eqIdx = code.indexOf('=');
			String sql = eqIdx >= 0 ? code.substring(eqIdx + 1).trim() : code.trim();
			if (!Util.isEmpty(sql, true)) {
				root.addPredicate(FilterPredicate.rawSql(sql));
			}
			return root;
		}

		String[] segments = code.split(Pattern.quote(SEGMENT_SEPARATOR));
		List<FilterPredicate> flat = new ArrayList<>();
		List<String> connectors = new ArrayList<>();
		String historyPreset = null;
		boolean hasOrOrBrackets = false;

		for (String segment : segments) {
			if (Util.isEmpty(segment, true))
				continue;
			if (segment.startsWith(HISTORY_SEPARATOR)) {
				String h = segment.substring(HISTORY_SEPARATOR.length()).trim();
				if (!Util.isEmpty(h, true) && !FilterPredicate.HISTORY_ALL.equalsIgnoreCase(h))
					historyPreset = h;
				continue;
			}
			String[] parts = segment.split(Pattern.quote(FIELD_SEPARATOR), -1);
			if (parts.length <= INDEX_COLUMNNAME)
				continue;
			String col = parts[INDEX_COLUMNNAME].trim();
			if (Util.isEmpty(col, true))
				continue;
			String op = parts.length > INDEX_OPERATOR ? parts[INDEX_OPERATOR] : FilterPredicate.OP_EQUAL;
			String val1 = parts.length > INDEX_VALUE ? parts[INDEX_VALUE] : "";
			String val2 = parts.length > INDEX_VALUE2 ? parts[INDEX_VALUE2] : "";
			String andOr = parts.length > INDEX_ANDOR ? parts[INDEX_ANDOR].trim().toUpperCase() : "AND";
			String lBracket = parts.length > INDEX_LEFTBRACKET ? parts[INDEX_LEFTBRACKET].trim() : "";
			String rBracket = parts.length > INDEX_RIGHTBRACKET ? parts[INDEX_RIGHTBRACKET].trim() : "";
			String tabUU = parts.length > INDEX_TABLE ? parts[INDEX_TABLE].trim() : "";

			if (!Util.isEmpty(tabUU, true) && hiddenTabUUs != null && hiddenTabUUs.contains(tabUU)) {
				throw new IllegalArgumentException("Filter references hidden tab: " + tabUU);
			}
			if ("OR".equals(andOr) || !lBracket.isEmpty() || !rBracket.isEmpty())
				hasOrOrBrackets = true;

			FilterPredicate p = new FilterPredicate();
			p.setColumnName(col);
			p.setOperator(FilterPredicate.normalizeOperator(op));
			if (!Util.isEmpty(val1, true))
				p.setValue(val1);
			if (!Util.isEmpty(val2, true))
				p.setValueTo(val2);
			if (!Util.isEmpty(tabUU, true))
				p.setTabUU(tabUU);
			flat.add(p);
			connectors.add(andOr);
		}

		if (flat.isEmpty() && historyPreset == null)
			return root;

		if (!hasOrOrBrackets) {
			for (FilterPredicate p : flat) {
				root.addPredicate(p);
			}
		} else {
			// Group consecutive AND clauses inside an outer ANY (OR) group for clean visual fidelity
			boolean anyOr = connectors.stream().skip(1).anyMatch("OR"::equals);
			if (anyOr) {
				FilterGroup orGroup = new FilterGroup(MatchMode.ANY);
				FilterGroup currentAnd = null;
				for (int i = 0; i < flat.size(); i++) {
					FilterPredicate p = flat.get(i);
					p.setAdvancedOnly(true);
					String conn = i == 0 ? "OR" : connectors.get(i);
					if ("OR".equals(conn)) {
						currentAnd = new FilterGroup(MatchMode.ALL);
						currentAnd.addPredicate(p);
						orGroup.addGroup(currentAnd);
					} else {
						if (currentAnd == null) {
							currentAnd = new FilterGroup(MatchMode.ALL);
							orGroup.addGroup(currentAnd);
						}
						currentAnd.addPredicate(p);
					}
				}
				// Flatten single-predicate child groups
				List<FilterGroup> normalized = new ArrayList<>();
				for (FilterGroup g : orGroup.getGroups()) {
					if (g.getPredicates().size() == 1 && g.getGroups().isEmpty()) {
						orGroup.addPredicate(g.getPredicates().get(0));
					} else {
						normalized.add(g);
					}
				}
				orGroup.setGroups(normalized);
				root.addGroup(orGroup);
			} else {
				for (FilterPredicate p : flat) {
					p.setAdvancedOnly(true);
					root.addPredicate(p);
				}
			}
		}

		if (historyPreset != null) {
			root.addPredicate(FilterPredicate.history(historyPreset));
		}
		return root;
	}

	/**
	 * Convert an incoming {@link MQuery} (e.g. from ZoomAcross or drilldown) into editable {@link FilterPredicate}s.
	 * @param query incoming query
	 * @param fields tab fields for display names
	 * @return parsed {@link FilterGroup}
	 */
	public static FilterGroup parseMQuery(MQuery query, GridField[] fields) {
		FilterGroup root = new FilterGroup(MatchMode.ALL);
		if (query == null || !query.isActive())
			return root;

		Map<String, GridField> fieldMap = indexFields(fields);
		for (int i = 0; i < query.getRestrictionCount(); i++) {
			String col = query.getColumnName(i);
			String op = query.getOperator(i);
			Object code = query.getCode(i);
			Object codeTo = query.getCode_to(i);
			String infoName = query.getInfoName(i);
			String infoDisplay = query.getInfoDisplay(i);
			String infoDisplayTo = query.getInfoDisplay_to(i);

			if (!Util.isEmpty(col, true)) {
				FilterPredicate p = new FilterPredicate();
				p.setColumnName(col);
				p.setOperator(FilterPredicate.normalizeOperator(op));
				p.setValue(code);
				p.setValueTo(codeTo);
				p.setDisplayValue(infoDisplay);
				p.setDisplayValueTo(infoDisplayTo);
				if (!Util.isEmpty(infoName, true)) {
					p.setInfoName(infoName);
				} else if (fieldMap.containsKey(col.toUpperCase())) {
					p.setInfoName(fieldMap.get(col.toUpperCase()).getHeader());
				}
				root.addPredicate(p);
			} else {
				SQLFragment frag = query.getSQLFilter(i, false);
				if (frag != null && !Util.isEmpty(frag.sqlClause(), true)) {
					FilterPredicate p = FilterPredicate.rawSql(frag.sqlClause());
					p.setDisplayValue(frag.sqlClause());
					root.addPredicate(p);
				}
			}
		}
		return root;
	}

	/**
	 * Compile a {@link FilterGroup} and optional quick search text into a parameterized {@link MQuery}.
	 *
	 * @param ctx context
	 * @param tableName main table name
	 * @param filterTree structured filter AST (may be null)
	 * @param quickSearchText free-text quick search string (may be null)
	 * @param fields tab fields for metadata lookup
	 * @param visibleChildTabs visible child tabs for {@code EXISTS} predicates
	 * @return compiled {@link MQuery}
	 */
	public static MQuery compileToMQuery(Properties ctx, String tableName, FilterGroup filterTree,
			String quickSearchText, GridField[] fields, List<MTab> visibleChildTabs) {
		MQuery query = new MQuery(tableName);
		Map<String, GridField> fieldMap = indexFields(fields);
		Map<String, MTab> childTabMap = new HashMap<>();
		if (visibleChildTabs != null) {
			for (MTab tab : visibleChildTabs) {
				if (!Util.isEmpty(tab.getAD_Tab_UU(), true))
					childTabMap.put(tab.getAD_Tab_UU(), tab);
			}
		}

		List<Object> params = new ArrayList<>();
		List<String> clauses = new ArrayList<>();

		if (filterTree != null && !filterTree.isEmpty()) {
			String treeSql = compileGroup(ctx, tableName, filterTree, fieldMap, childTabMap, null, params);
			if (!Util.isEmpty(treeSql, true)) {
				clauses.add(treeSql);
			}
		}

		if (!Util.isEmpty(quickSearchText, true)) {
			String qsSql = compileQuickSearch(tableName, quickSearchText.trim(), fields, params);
			if (!Util.isEmpty(qsSql, true)) {
				clauses.add(qsSql);
			}
		}

		if (!clauses.isEmpty()) {
			String combined = clauses.size() == 1 ? clauses.get(0) : "(" + String.join(") AND (", clauses) + ")";
			query.addRestriction(new SQLFragment(combined, params));
		}
		return query;
	}

	/**
	 * Compile a {@link FilterGroup} into a parameterized {@link SQLFragment} using optional
	 * per-column SQL expression overrides (for multi-table {@code AD_InfoWindow} queries with
	 * table aliases and custom {@code SelectClause} expressions).
	 *
	 * @param ctx context
	 * @param tableName main table name or alias
	 * @param filterTree structured filter AST (may be null)
	 * @param fields fields for metadata lookup
	 * @param columnSqlOverrides optional map of {@code ColumnName -> SQL expression} (case-insensitive keys)
	 * @return compiled {@link SQLFragment} (empty clause if no active predicates)
	 */
	public static SQLFragment compileToSQLFragment(Properties ctx, String tableName, FilterGroup filterTree,
			GridField[] fields, Map<String, String> columnSqlOverrides) {
		if (filterTree == null || filterTree.isEmpty())
			return new SQLFragment("", Collections.emptyList());
		Map<String, GridField> fieldMap = indexFields(fields);
		Map<String, String> upperOverrides = null;
		if (columnSqlOverrides != null && !columnSqlOverrides.isEmpty()) {
			upperOverrides = new HashMap<>();
			for (Map.Entry<String, String> entry : columnSqlOverrides.entrySet()) {
				if (!Util.isEmpty(entry.getKey(), true) && !Util.isEmpty(entry.getValue(), true)) {
					upperOverrides.put(entry.getKey().toUpperCase(), entry.getValue().trim());
				}
			}
		}
		List<Object> params = new ArrayList<>();
		String sql = compileGroup(ctx, tableName, filterTree, fieldMap, Collections.emptyMap(), upperOverrides, params);
		if (Util.isEmpty(sql, true))
			return new SQLFragment("", Collections.emptyList());
		return new SQLFragment(sql, params);
	}

	/**
	 * Compute dynamic {@code [start, end]} {@link Timestamp} bounds for a relative date preset.
	 * @param preset preset key (e.g. {@link FilterPredicate#PRESET_TODAY})
	 * @param referenceDate anchor date (typically {@link LocalDate#now()})
	 * @return 2-element array {@code [startInclusive, endInclusive]} or null if unknown preset
	 */
	public static Timestamp[] resolveDatePresetBounds(String preset, LocalDate referenceDate) {
		if (Util.isEmpty(preset, true) || referenceDate == null)
			return null;
		LocalDate start;
		LocalDate end;
		switch (preset.trim().toUpperCase()) {
			case FilterPredicate.PRESET_TODAY:
				start = referenceDate;
				end = referenceDate;
				break;
			case FilterPredicate.PRESET_YESTERDAY:
				start = referenceDate.minusDays(1);
				end = start;
				break;
			case FilterPredicate.PRESET_THIS_WEEK:
				start = referenceDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
				end = start.plusDays(6);
				break;
			case FilterPredicate.PRESET_THIS_MONTH:
				start = referenceDate.withDayOfMonth(1);
				end = referenceDate.withDayOfMonth(referenceDate.lengthOfMonth());
				break;
			case FilterPredicate.PRESET_LAST_30_DAYS:
				start = referenceDate.minusDays(29);
				end = referenceDate;
				break;
			case FilterPredicate.PRESET_THIS_YEAR:
				start = referenceDate.withDayOfYear(1);
				end = referenceDate.withDayOfYear(referenceDate.lengthOfYear());
				break;
			default:
				return null;
		}
		return new Timestamp[] {
				Timestamp.valueOf(LocalDateTime.of(start, LocalTime.MIN)),
				Timestamp.valueOf(LocalDateTime.of(end, LocalTime.of(23, 59, 59, 999_000_000)))
		};
	}

	/**
	 * Compute days offset for legacy history presets.
	 * @param preset history preset string
	 * @return days back, or 0 for All
	 */
	public static int resolveHistoryDays(String preset) {
		if (Util.isEmpty(preset, true))
			return 0;
		if (FilterPredicate.HISTORY_DAY.equalsIgnoreCase(preset))
			return 1;
		if (FilterPredicate.HISTORY_WEEK.equalsIgnoreCase(preset))
			return 7;
		if (FilterPredicate.HISTORY_MONTH.equalsIgnoreCase(preset))
			return 31;
		if (FilterPredicate.HISTORY_YEAR.equalsIgnoreCase(preset))
			return 365;
		return 0;
	}

	/**
	 * Serialize a {@link FilterGroup} back to backward-compatible {@code AD_UserQuery.Code}.
	 * @param filterTree filter tree
	 * @return legacy code string (may be empty if complex or empty)
	 */
	public static String toLegacyCode(FilterGroup filterTree) {
		if (filterTree == null || filterTree.isEmpty())
			return "";

		// Single raw SQL predicate
		if (filterTree.getGroups().isEmpty() && filterTree.getPredicates().size() == 1) {
			FilterPredicate only = filterTree.getPredicates().get(0);
			if (FilterPredicate.OP_RAW_SQL.equals(FilterPredicate.normalizeOperator(only.getOperator()))
					&& only.getValue() != null) {
				return MColumn.VIRTUAL_UI_COLUMN_PREFIX + only.getValue().toString();
			}
		}

		StringBuilder sb = new StringBuilder();
		String historyValue = null;
		String joinOp = filterTree.getMatchMode() == MatchMode.ANY ? "OR" : "AND";
		boolean first = true;
		for (FilterPredicate p : filterTree.getPredicates()) {
			String op = FilterPredicate.normalizeOperator(p.getOperator());
			if (FilterPredicate.OP_HISTORY.equals(op)) {
				historyValue = p.getValue() != null ? p.getValue().toString() : null;
				continue;
			}
			if (FilterPredicate.OP_RAW_SQL.equals(op) || FilterPredicate.OP_DATE_PRESET.equals(op)
					|| p.isMultiValueOperator()) {
				// Stored losslessly in ViewConfig.filterTree
				continue;
			}
			if (sb.length() > 0)
				sb.append(SEGMENT_SEPARATOR);
			sb.append(nullToEmpty(p.getColumnName()))
					.append(FIELD_SEPARATOR).append(op.trim())
					.append(FIELD_SEPARATOR).append(p.getValue() != null ? p.getValue().toString() : "")
					.append(FIELD_SEPARATOR).append(p.getValueTo() != null ? p.getValueTo().toString() : "")
					.append(FIELD_SEPARATOR).append(first ? "" : joinOp)
					.append(FIELD_SEPARATOR).append("")
					.append(FIELD_SEPARATOR).append("")
					.append(FIELD_SEPARATOR).append(nullToEmpty(p.getTabUU()));
			first = false;
		}
		if (!Util.isEmpty(historyValue, true)) {
			if (sb.length() > 0)
				sb.append(SEGMENT_SEPARATOR);
			sb.append(HISTORY_SEPARATOR).append(historyValue);
		}
		return sb.toString();
	}

	/**
	 * Build a short human-readable summary label for a {@link FilterGroup}.
	 * @param ctx context
	 * @param group filter group
	 * @return display label
	 */
	public static String summarizeGroup(Properties ctx, FilterGroup group) {
		if (group == null || group.isEmpty())
			return "";
		int count = group.countPredicates();
		String mode = group.getMatchMode() == MatchMode.ANY ? "OR" : "AND";
		return Msg.getMsg(ctx, "Advanced") + ": " + count + " (" + mode + ")";
	}

	// ---- Internal compilation helpers ----

	private static String compileGroup(Properties ctx, String tableName, FilterGroup group,
			Map<String, GridField> fieldMap, Map<String, MTab> childTabMap,
			Map<String, String> columnSqlOverrides, List<Object> params) {
		List<String> parts = new ArrayList<>();
		for (FilterPredicate p : group.getPredicates()) {
			String sql = compilePredicate(ctx, tableName, p, fieldMap, childTabMap, columnSqlOverrides, params);
			if (!Util.isEmpty(sql, true))
				parts.add(sql);
		}
		for (FilterGroup child : group.getGroups()) {
			String childSql = compileGroup(ctx, tableName, child, fieldMap, childTabMap, columnSqlOverrides, params);
			if (!Util.isEmpty(childSql, true))
				parts.add(childSql);
		}
		if (parts.isEmpty())
			return "";
		if (parts.size() == 1)
			return parts.get(0);
		String connector = group.getMatchMode() == MatchMode.ANY ? " OR " : " AND ";
		return "(" + String.join(connector, parts) + ")";
	}

	private static String compilePredicate(Properties ctx, String tableName, FilterPredicate p,
			Map<String, GridField> fieldMap, Map<String, MTab> childTabMap,
			Map<String, String> columnSqlOverrides, List<Object> params) {
		String op = FilterPredicate.normalizeOperator(p.getOperator());

		if (FilterPredicate.OP_RAW_SQL.equals(op)) {
			String raw = p.getValue() != null ? p.getValue().toString().trim() : "";
			return Util.isEmpty(raw, true) ? "" : "(" + raw + ")";
		}

		if (FilterPredicate.OP_HISTORY.equals(op)) {
			String preset = p.getValue() != null ? p.getValue().toString() : null;
			int days = resolveHistoryDays(preset);
			if (days <= 0)
				return "";
			Timestamp since = Timestamp.valueOf(LocalDateTime.of(LocalDate.now().minusDays(days), LocalTime.MIN));
			params.add(since);
			String updatedExpr = columnSqlOverrides != null ? columnSqlOverrides.get("UPDATED") : null;
			if (Util.isEmpty(updatedExpr, true))
				updatedExpr = qualifyColumn(tableName, "Updated");
			return updatedExpr + " >= ?";
		}

		// Child-tab EXISTS subquery
		if (!Util.isEmpty(p.getTabUU(), true) && childTabMap.containsKey(p.getTabUU())) {
			return compileChildTabPredicate(ctx, tableName, p, childTabMap.get(p.getTabUU()), params);
		}

		String colName = p.getColumnName();
		if (Util.isEmpty(colName, true))
			return "";
		GridField field = fieldMap.get(colName.toUpperCase());
		String colExpr = null;
		if (columnSqlOverrides != null) {
			String override = columnSqlOverrides.get(colName.toUpperCase());
			if (!Util.isEmpty(override, true))
				colExpr = override;
		}
		if (colExpr == null)
			colExpr = resolveColumnExpr(tableName, colName, field);
		int displayType = field != null ? field.getDisplayType() : inferDisplayType(p.getValue());

		return compileColumnCondition(colExpr, op, p, displayType, params);
	}

	private static String compileChildTabPredicate(Properties ctx, String mainTableName, FilterPredicate p,
			MTab childTab, List<Object> params) {
		MTable childTable = MTable.get(ctx, childTab.getAD_Table_ID());
		if (childTable == null)
			return "";
		String childTableName = childTable.getTableName();
		String linkCol = null;
		if (childTab.getAD_Column_ID() > 0) {
			MColumn col = MColumn.get(ctx, childTab.getAD_Column_ID());
			if (col != null)
				linkCol = col.getColumnName();
		}
		if (Util.isEmpty(linkCol, true)) {
			linkCol = mainTableName + "_ID";
		}
		if (childTable.getColumn(linkCol) == null)
			return "";

		String op = FilterPredicate.normalizeOperator(p.getOperator());
		MColumn childCol = childTable.getColumn(p.getColumnName());
		int displayType = childCol != null ? childCol.getAD_Reference_ID() : inferDisplayType(p.getValue());
		String colExpr = childTableName + "." + p.getColumnName();
		if (childCol != null && !Util.isEmpty(childCol.getColumnSQL(), true)) {
			colExpr = "(" + childCol.getColumnSQL() + ")";
		}
		String cond = compileColumnCondition(colExpr, op, p, displayType, params);
		if (Util.isEmpty(cond, true))
			return "";
		return "EXISTS (SELECT 1 FROM " + childTableName + " WHERE "
				+ childTableName + "." + linkCol + " = " + mainTableName + "." + linkCol
				+ " AND " + cond + ")";
	}

	private static String compileColumnCondition(String colExpr, String op, FilterPredicate p,
			int displayType, List<Object> params) {
		if (FilterPredicate.OP_IS_NULL.equals(op))
			return colExpr + " IS NULL";
		if (FilterPredicate.OP_IS_NOT_NULL.equals(op))
			return colExpr + " IS NOT NULL";

		if (FilterPredicate.OP_DATE_PRESET.equals(op)) {
			String preset = !Util.isEmpty(p.getDatePreset(), true) ? p.getDatePreset()
					: (p.getValue() != null ? p.getValue().toString() : null);
			Timestamp[] bounds = resolveDatePresetBounds(preset, LocalDate.now());
			if (bounds == null)
				return "";
			params.add(bounds[0]);
			params.add(bounds[1]);
			return "(" + colExpr + " >= ? AND " + colExpr + " <= ?)";
		}

		if (FilterPredicate.OP_IN.equals(op) || FilterPredicate.OP_NOT_IN.equals(op)) {
			List<Object> rawValues = p.getValues() != null ? p.getValues()
					: (p.getValue() != null ? Collections.singletonList(p.getValue()) : Collections.emptyList());
			return compileInCondition(colExpr, FilterPredicate.OP_NOT_IN.equals(op), rawValues, displayType, params);
		}

		// Handle multi-select lookup editors (ChosenMultipleSelection* / MultiID) returning CSV values
		boolean isMultiSelect = DisplayType.isChosenMultipleSelection(displayType)
				|| DisplayType.isMultiID(displayType)
				|| DisplayType.isEditableChosenMultipleSelection(displayType);
		boolean isIdColumnExpr = colExpr != null && colExpr.trim().toUpperCase().endsWith("_ID");
		boolean isCsvIntForId = !isMultiSelect
				&& p.getValue() instanceof String s && s.indexOf(',') >= 0
				&& (DisplayType.isID(displayType) || displayType == DisplayType.Integer
						|| (isIdColumnExpr && CSV_INT_IDS_PATTERN.matcher(s).matches()));
		if ((isMultiSelect || isCsvIntForId) && p.getValue() != null
				&& (FilterPredicate.OP_EQUAL.equals(op) || FilterPredicate.OP_NOT_EQUAL.equals(op)
						|| FilterPredicate.OP_LIKE.equals(op) || FilterPredicate.OP_NOT_LIKE.equals(op))) {
			String csv = String.valueOf(p.getValue()).trim();
			if (!csv.isEmpty()) {
				boolean negated = FilterPredicate.OP_NOT_EQUAL.equals(op) || FilterPredicate.OP_NOT_LIKE.equals(op);
				String[] tokens = csv.split(",");
				int itemType = (displayType == DisplayType.ChosenMultipleSelectionList)
						? DisplayType.String : DisplayType.Integer;
				List<Object> rawValues = new ArrayList<>(tokens.length);
				for (String tok : tokens) {
					String t = tok.trim();
					if (!t.isEmpty())
						rawValues.add(t);
				}
				if (rawValues.size() == 1) {
					Object single = coerceValue(rawValues.get(0), itemType);
					if (single == null)
						return "";
					params.add(single);
					return colExpr + (negated ? " != ?" : " = ?");
				}
				return compileInCondition(colExpr, negated, rawValues, itemType, params);
			}
		}

		// Coerce numeric string IDs when compiling against an _ID column whose GridField metadata was absent
		if (isIdColumnExpr && !DisplayType.isID(displayType) && displayType != DisplayType.Integer
				&& p.getValue() instanceof String s && SINGLE_INT_ID_PATTERN.matcher(s).matches()) {
			displayType = DisplayType.Integer;
		}

		if (FilterPredicate.OP_BETWEEN.equals(op)) {
			Object v1 = coerceValue(p.getValue(), displayType);
			Object v2 = coerceValue(p.getValueTo(), displayType);
			if (v1 == null && v2 == null)
				return "";
			if (v1 != null && v2 != null) {
				params.add(v1);
				params.add(v2);
				return "(" + colExpr + " >= ? AND " + colExpr + " <= ?)";
			}
			if (v1 != null) {
				params.add(v1);
				return colExpr + " >= ?";
			}
			params.add(v2);
			return colExpr + " <= ?";
		}

		Object val = coerceValue(p.getValue(), displayType);
		if (val == null || (val instanceof String s && s.isEmpty()))
			return "";

		if (FilterPredicate.OP_LIKE.equals(op) || FilterPredicate.OP_NOT_LIKE.equals(op)) {
			String text = val.toString();
			if (!text.contains("%") && !text.contains("_"))
				text = text + "%";
			params.add(text.toUpperCase());
			String likeOp = FilterPredicate.OP_NOT_LIKE.equals(op) ? " NOT LIKE " : " LIKE ";
			return "UPPER(" + colExpr + ")" + likeOp + "?";
		}

		// Standard binary comparisons
		String safeOp;
		switch (op) {
			case FilterPredicate.OP_EQUAL:
			case FilterPredicate.OP_NOT_EQUAL:
			case FilterPredicate.OP_GREATER:
			case FilterPredicate.OP_GREATER_EQUAL:
			case FilterPredicate.OP_LESS:
			case FilterPredicate.OP_LESS_EQUAL:
				safeOp = op;
				break;
			default:
				safeOp = FilterPredicate.OP_EQUAL;
				break;
		}
		if (DisplayType.Date == displayType && val instanceof Timestamp ts && FilterPredicate.OP_EQUAL.equals(safeOp)) {
			LocalDate d = ts.toLocalDateTime().toLocalDate();
			params.add(Timestamp.valueOf(LocalDateTime.of(d, LocalTime.MIN)));
			params.add(Timestamp.valueOf(LocalDateTime.of(d, LocalTime.of(23, 59, 59, 999_000_000))));
			return "(" + colExpr + " >= ? AND " + colExpr + " <= ?)";
		}
		params.add(val);
		return colExpr + " " + safeOp + " ?";
	}

	private static String compileInCondition(String colExpr, boolean negated, List<Object> rawValues,
			int displayType, List<Object> params) {
		List<Object> vals = new ArrayList<>();
		if (rawValues != null) {
			for (Object rv : rawValues) {
				Object coerced = coerceValue(rv, displayType);
				if (coerced != null && !(coerced instanceof String s && s.isEmpty()))
					vals.add(coerced);
			}
		}
		if (vals.isEmpty())
			return "";

		String inOp = negated ? " NOT IN (" : " IN (";
		String joiner = negated ? " AND " : " OR ";
		List<String> chunks = new ArrayList<>();
		for (int i = 0; i < vals.size(); i += ORACLE_IN_CHUNK_SIZE) {
			int end = Math.min(i + ORACLE_IN_CHUNK_SIZE, vals.size());
			StringBuilder sb = new StringBuilder(colExpr).append(inOp);
			for (int j = i; j < end; j++) {
				if (j > i)
					sb.append(",");
				sb.append("?");
				params.add(vals.get(j));
			}
			sb.append(")");
			chunks.add(sb.toString());
		}
		return chunks.size() == 1 ? chunks.get(0) : "(" + String.join(joiner, chunks) + ")";
	}

	private static String compileQuickSearch(String tableName, String searchText, GridField[] fields, List<Object> params) {
		if (fields == null || fields.length == 0 || Util.isEmpty(searchText, true))
			return "";
		String pattern = "%" + searchText.toUpperCase() + "%";
		List<String> orParts = new ArrayList<>();
		Set<String> seen = new HashSet<>();

		for (GridField f : fields) {
			if (f == null || f.isEncrypted() || f.isEncryptedColumn())
				continue;
			if (!f.isSelectionColumn() && !isIdentifier(f))
				continue;
			String col = f.getColumnName();
			if (Util.isEmpty(col, true) || !seen.add(col.toUpperCase()))
				continue;
			int dt = f.getDisplayType();
			String colExpr = resolveColumnExpr(tableName, col, f);
			if (DisplayType.isText(dt)) {
				orParts.add("UPPER(" + colExpr + ") LIKE ?");
				params.add(pattern);
			}
		}

		// Fallback to common text columns if no selection/identifier text columns exist
		if (orParts.isEmpty()) {
			for (GridField f : fields) {
				if (f == null || f.isEncrypted() || f.isEncryptedColumn())
					continue;
				String col = f.getColumnName();
				if (Util.isEmpty(col, true))
					continue;
				if (("DocumentNo".equalsIgnoreCase(col) || "Name".equalsIgnoreCase(col)
						|| "Value".equalsIgnoreCase(col) || "Description".equalsIgnoreCase(col))
						&& seen.add(col.toUpperCase())) {
					orParts.add("UPPER(" + resolveColumnExpr(tableName, col, f) + ") LIKE ?");
					params.add(pattern);
				}
			}
		}

		if (orParts.isEmpty())
			return "";
		return "(" + String.join(" OR ", orParts) + ")";
	}

	/**
	 * Check whether the backing {@link MColumn} for a {@link GridField} is marked as an identifier.
	 */
	public static boolean isIdentifier(GridField field) {
		if (field == null || field.getAD_Column_ID() <= 0)
			return false;
		MColumn col = MColumn.get(field.getVO().ctx, field.getAD_Column_ID());
		return col != null && col.isIdentifier();
	}

	private static String resolveColumnExpr(String tableName, String colName, GridField field) {
		if (field != null && !Util.isEmpty(field.getVO().ColumnSQL, true)) {
			return "(" + field.getVO().ColumnSQL + ")";
		}
		return qualifyColumn(tableName, colName);
	}

	private static String qualifyColumn(String tableName, String colName) {
		if (Util.isEmpty(tableName, true) || colName.contains("."))
			return colName;
		return tableName + "." + colName;
	}

	private static Map<String, GridField> indexFields(GridField[] fields) {
		Map<String, GridField> map = new HashMap<>();
		if (fields != null) {
			for (GridField f : fields) {
				if (f != null && !Util.isEmpty(f.getColumnName(), true))
					map.put(f.getColumnName().toUpperCase(), f);
			}
		}
		return map;
	}

	private static int inferDisplayType(Object val) {
		if (val instanceof Integer)
			return DisplayType.Integer;
		if (val instanceof BigDecimal || val instanceof Double || val instanceof Float)
			return DisplayType.Number;
		if (val instanceof Timestamp)
			return DisplayType.DateTime;
		if (val instanceof Boolean)
			return DisplayType.YesNo;
		return DisplayType.String;
	}

	private static Object coerceValue(Object value, int displayType) {
		if (value == null)
			return null;
		if (value instanceof Boolean b)
			return b ? "Y" : "N";
		if (DisplayType.YesNo == displayType && value instanceof String s) {
			if ("true".equalsIgnoreCase(s))
				return "Y";
			if ("false".equalsIgnoreCase(s))
				return "N";
			return s;
		}
		if (value instanceof String s) {
			String trimmed = s.trim();
			if (trimmed.isEmpty())
				return null;
			if (DisplayType.isID(displayType) || displayType == DisplayType.Integer) {
				try {
					return Integer.valueOf(trimmed);
				} catch (NumberFormatException e) {
					return trimmed;
				}
			}
			if (DisplayType.isNumeric(displayType)) {
				try {
					return new BigDecimal(trimmed);
				} catch (NumberFormatException e) {
					return trimmed;
				}
			}
			if (DisplayType.isDate(displayType)) {
				try {
					return new Timestamp(DisplayType.getTimestampFormat_Default().parse(trimmed).getTime());
				} catch (Exception e) {
					try {
						return Timestamp.valueOf(LocalDateTime.of(LocalDate.parse(trimmed), LocalTime.MIN));
					} catch (Exception ex) {
						return trimmed;
					}
				}
			}
			return trimmed;
		}
		if (value instanceof Double d && (DisplayType.isID(displayType) || displayType == DisplayType.Integer)) {
			// Gson deserializes JSON numbers as Double
			return Integer.valueOf(d.intValue());
		}
		if (value instanceof Double d && DisplayType.isNumeric(displayType)) {
			return BigDecimal.valueOf(d);
		}
		return value;
	}

	private static String nullToEmpty(String s) {
		return s != null ? s : "";
	}
}
