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
 * Display groups and ordering for Unified Command Palette results.
 */
public enum CommandCategory {
	/** Actions scoped to the currently active window/tab/record. */
	CONTEXTUAL(10, "CommandPaletteContextualActions", "Contextual Actions"),
	/** Items related to the active window via workflow or first tab table metadata. */
	RELATED(15, "CommandPaletteRelated", "Related"),
	/** Recently accessed records and menu items. */
	RECENT(20, "RecentItems", "Recent"),
	/** AD_Menu windows, processes, reports, forms, info windows, workflows, and verbs. */
	NAVIGATION(30, "CommandPaletteNavigation", "Navigation & Processes"),
	/** Records matched through AD_SearchDefinition / ISearchProvider. */
	RECORD(40, "CommandPaletteRecords", "Records"),
	/** Global session and desktop actions (Change Role, Preference, Logout, etc.). */
	GLOBAL(45, "CommandPaletteGlobalActions", "Global Actions"),
	/** Suggestions resolved asynchronously by IAICommandProvider. */
	AI(50, "CommandPaletteAISuggestions", "AI Suggestions");

	private final int order;
	private final String messageKey;
	private final String defaultLabel;

	CommandCategory(int order, String messageKey, String defaultLabel) {
		this.order = order;
		this.messageKey = messageKey;
		this.defaultLabel = defaultLabel;
	}

	/**
	 * @return display sort order (lower appears first)
	 */
	public int getOrder() {
		return order;
	}

	/**
	 * @return AD_Message value used for translating the section header
	 */
	public String getMessageKey() {
		return messageKey;
	}

	/**
	 * @return fallback English label if the AD_Message record is not installed
	 */
	public String getDefaultLabel() {
		return defaultLabel;
	}
}
