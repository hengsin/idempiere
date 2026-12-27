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

import java.util.Objects;

/**
 * Structured, metadata-validated filter predicate for {@link CommandAction.OpenWindowWithFilter}.
 * Never carries raw SQL.
 *
 * @param columnName target AD_Column ColumnName
 * @param operator   comparison operator
 * @param value      primary value (ignored for IS_NULL / IS_NOT_NULL)
 * @param valueTo    upper bound value (used only for BETWEEN)
 */
public record FilterPredicate(String columnName, Operator operator, Object value, Object valueTo) {

	/**
	 * Supported safe comparison operators.
	 */
	public enum Operator {
		EQUALS,
		NOT_EQUALS,
		GREATER_THAN,
		GREATER_OR_EQUAL,
		LESS_THAN,
		LESS_OR_EQUAL,
		CONTAINS,
		STARTS_WITH,
		IS_NULL,
		IS_NOT_NULL,
		BETWEEN,
		IN
	}

	public FilterPredicate {
		Objects.requireNonNull(columnName, "columnName must not be null");
		Objects.requireNonNull(operator, "operator must not be null");
	}

	public FilterPredicate(String columnName, Operator operator, Object value) {
		this(columnName, operator, value, null);
	}
}
