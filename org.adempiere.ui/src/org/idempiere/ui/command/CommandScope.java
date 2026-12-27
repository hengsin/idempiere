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

/**
 * Scope filter for Unified Command Palette queries (via clickable pills or prefixes).
 */
public enum CommandScope {
	/** Search across all enabled providers. */
	ALL(""),
	/** Contextual window actions, related items, and processes ({@code >}). */
	ACTIONS(">"),
	/** Menu navigation, processes, forms, info windows, and saved queries. */
	MENUS(""),
	/** Record search via AD_SearchDefinition and transaction codes ({@code /}). */
	RECORDS("/"),
	/** Explicit Tier 2 AI escalation ({@code ?}). */
	AI("?");

	private final String prefix;

	CommandScope(String prefix) {
		this.prefix = prefix;
	}

	/**
	 * @return keyboard prefix for this scope, or empty string if none
	 */
	public String getPrefix() {
		return prefix;
	}
}
