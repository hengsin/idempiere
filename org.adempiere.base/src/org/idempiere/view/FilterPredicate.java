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

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Single filter predicate within a {@link FilterGroup}.
 * Used for both inline filter chips and nested rules in the Advanced Query Builder.
 */
public class FilterPredicate implements Serializable {

	private static final long serialVersionUID = 1L;

	// Standard comparison operators
	public static final String OP_EQUAL = "=";
	public static final String OP_NOT_EQUAL = "!=";
	public static final String OP_GREATER = ">";
	public static final String OP_GREATER_EQUAL = ">=";
	public static final String OP_LESS = "<";
	public static final String OP_LESS_EQUAL = "<=";
	public static final String OP_LIKE = " LIKE ";
	public static final String OP_NOT_LIKE = " NOT LIKE ";
	public static final String OP_BETWEEN = "BETWEEN";
	public static final String OP_IN = "IN";
	public static final String OP_NOT_IN = "NOT IN";
	public static final String OP_IS_NULL = "IS NULL";
	public static final String OP_IS_NOT_NULL = "IS NOT NULL";
	public static final String OP_DATE_PRESET = "DATE_PRESET";
	public static final String OP_HISTORY = "HISTORY";
	public static final String OP_RAW_SQL = "RAW_SQL";

	// Relative date presets
	public static final String PRESET_TODAY = "TODAY";
	public static final String PRESET_YESTERDAY = "YESTERDAY";
	public static final String PRESET_THIS_WEEK = "THIS_WEEK";
	public static final String PRESET_THIS_MONTH = "THIS_MONTH";
	public static final String PRESET_LAST_30_DAYS = "LAST_30_DAYS";
	public static final String PRESET_THIS_YEAR = "THIS_YEAR";

	// History presets (matching legacy FindWindow values)
	public static final String HISTORY_ALL = "All";
	public static final String HISTORY_YEAR = "Year";
	public static final String HISTORY_MONTH = "Month";
	public static final String HISTORY_WEEK = "Week";
	public static final String HISTORY_DAY = "Day";

	private String id;
	private String columnName;
	private String tabUU;
	private String operator = OP_EQUAL;
	private Object value;
	private Object valueTo;
	private List<Object> values;
	private String datePreset;
	private String displayValue;
	private String displayValueTo;
	private String infoName;
	private boolean quickSearch;
	private boolean advancedOnly;

	public FilterPredicate() {
		this.id = UUID.randomUUID().toString();
	}

	public FilterPredicate(String columnName, String operator, Object value) {
		this();
		this.columnName = columnName;
		this.operator = operator != null ? operator : OP_EQUAL;
		this.value = value;
	}

	public FilterPredicate(String columnName, String operator, Object value, String displayValue) {
		this(columnName, operator, value);
		this.displayValue = displayValue;
	}

	public static FilterPredicate rawSql(String sqlWhere) {
		FilterPredicate p = new FilterPredicate(null, OP_RAW_SQL, sqlWhere);
		p.setAdvancedOnly(true);
		return p;
	}

	public static FilterPredicate history(String historyPreset) {
		FilterPredicate p = new FilterPredicate("Updated", OP_HISTORY, historyPreset);
		p.setDisplayValue(historyPreset);
		return p;
	}

	public static FilterPredicate datePreset(String columnName, String preset) {
		FilterPredicate p = new FilterPredicate(columnName, OP_DATE_PRESET, preset);
		p.setDatePreset(preset);
		return p;
	}

	public FilterPredicate copy() {
		FilterPredicate copy = new FilterPredicate();
		copy.id = this.id;
		copy.columnName = this.columnName;
		copy.tabUU = this.tabUU;
		copy.operator = this.operator;
		copy.value = this.value;
		copy.valueTo = this.valueTo;
		if (this.values != null) {
			copy.values = new ArrayList<>(this.values);
		}
		copy.datePreset = this.datePreset;
		copy.displayValue = this.displayValue;
		copy.displayValueTo = this.displayValueTo;
		copy.infoName = this.infoName;
		copy.quickSearch = this.quickSearch;
		copy.advancedOnly = this.advancedOnly;
		return copy;
	}

	public String getId() {
		return id;
	}

	public void setId(String id) {
		this.id = id;
	}

	public String getColumnName() {
		return columnName;
	}

	public void setColumnName(String columnName) {
		this.columnName = columnName;
	}

	public String getTabUU() {
		return tabUU;
	}

	public void setTabUU(String tabUU) {
		this.tabUU = tabUU;
	}

	public String getOperator() {
		return operator;
	}

	public void setOperator(String operator) {
		this.operator = operator;
	}

	public Object getValue() {
		return value;
	}

	public void setValue(Object value) {
		this.value = value;
	}

	public Object getValueTo() {
		return valueTo;
	}

	public void setValueTo(Object valueTo) {
		this.valueTo = valueTo;
	}

	public List<Object> getValues() {
		return values;
	}

	public void setValues(List<Object> values) {
		this.values = values;
	}

	public String getDatePreset() {
		return datePreset;
	}

	public void setDatePreset(String datePreset) {
		this.datePreset = datePreset;
	}

	public String getDisplayValue() {
		return displayValue;
	}

	public void setDisplayValue(String displayValue) {
		this.displayValue = displayValue;
	}

	public String getDisplayValueTo() {
		return displayValueTo;
	}

	public void setDisplayValueTo(String displayValueTo) {
		this.displayValueTo = displayValueTo;
	}

	public String getInfoName() {
		return infoName;
	}

	public void setInfoName(String infoName) {
		this.infoName = infoName;
	}

	public boolean isQuickSearch() {
		return quickSearch;
	}

	public void setQuickSearch(boolean quickSearch) {
		this.quickSearch = quickSearch;
	}

	public boolean isAdvancedOnly() {
		return advancedOnly;
	}

	public void setAdvancedOnly(boolean advancedOnly) {
		this.advancedOnly = advancedOnly;
	}

	public boolean isNullaryOperator() {
		String op = normalizeOperator(operator);
		return OP_IS_NULL.equals(op) || OP_IS_NOT_NULL.equals(op);
	}

	public boolean isMultiValueOperator() {
		String op = normalizeOperator(operator);
		return OP_IN.equals(op) || OP_NOT_IN.equals(op);
	}

	public boolean isBetweenOperator() {
		return OP_BETWEEN.equals(normalizeOperator(operator));
	}

	public static String normalizeOperator(String operator) {
		if (operator == null)
			return OP_EQUAL;
		String trimmed = operator.trim().toUpperCase();
		if ("LIKE".equals(trimmed))
			return OP_LIKE;
		if ("NOT LIKE".equals(trimmed))
			return OP_NOT_LIKE;
		if ("<>".equals(trimmed))
			return OP_NOT_EQUAL;
		return trimmed;
	}
}
