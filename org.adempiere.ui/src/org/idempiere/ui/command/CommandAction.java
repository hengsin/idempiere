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

import java.util.List;
import java.util.Map;

/**
 * Typed executable actions returned by {@link ICommandProvider} and {@link IAICommandProvider}.
 * Designed to avoid raw SQL and silent write mutations.
 */
public sealed interface CommandAction permits
		CommandAction.OpenMenu,
		CommandAction.NewWindowRecord,
		CommandAction.OpenWindowFind,
		CommandAction.OpenWindowSavedQuery,
		CommandAction.OpenWindowRecord,
		CommandAction.OpenWindowWithFilter,
		CommandAction.OpenInfoWindow,
		CommandAction.OpenForm,
		CommandAction.OpenChart,
		CommandAction.LaunchProcess,
		CommandAction.LaunchWorkflowWithDefaults,
		CommandAction.ContextualToolbarAction,
		CommandAction.ContextualProcessAction,
		CommandAction.ContextualDocAction,
		CommandAction.DocumentNoSearch,
		CommandAction.ApplyScopePrefix,
		CommandAction.InlineAnswer,
		CommandAction.AssistantHandoff,
		CommandAction.CustomAction {

	/** Open an AD_Menu entry. */
	record OpenMenu(int menuId) implements CommandAction { }

	/** Open an AD_Window directly in new-record mode. */
	record NewWindowRecord(int menuId, int windowId) implements CommandAction { }

	/**
	 * Open an AD_Window in Find mode (when {@code searchText} is blank) or filtered across
	 * its non-encrypted text selection/identifier columns (when {@code searchText} is non-blank).
	 */
	record OpenWindowFind(int menuId, int windowId, String searchText) implements CommandAction { }

	/** Open an AD_Window and apply a saved AD_UserQuery. */
	record OpenWindowSavedQuery(int menuId, int windowId, int tabId, int userQueryId) implements CommandAction { }

	/** Zoom directly to a single record in an AD_Window. */
	record OpenWindowRecord(int windowId, String tableName, int recordId, String recordUU) implements CommandAction { }

	/** Open an AD_Window with metadata-validated structured filter predicates. */
	record OpenWindowWithFilter(int windowId, String tableName, List<FilterPredicate> predicates, String filterSummary) implements CommandAction {
		public OpenWindowWithFilter {
			predicates = predicates == null ? List.of() : List.copyOf(predicates);
		}
	}

	/** Open an AD_InfoWindow. */
	record OpenInfoWindow(int infoWindowId) implements CommandAction { }

	/** Open an AD_Form. */
	record OpenForm(int formId) implements CommandAction { }

	/** Open a live preview of an AD_Chart. */
	record OpenChart(int chartId, String title) implements CommandAction { }

	/** Open a process/report dialog, optionally pre-filling default parameter values. */
	record LaunchProcess(int processId, boolean soTrx, Map<String, Object> defaultParameters) implements CommandAction {
		public LaunchProcess {
			defaultParameters = defaultParameters == null ? Map.of() : Map.copyOf(defaultParameters);
		}
	}

	/** Launch a workflow or pre-filled window for explicit user review (never silently commits). */
	record LaunchWorkflowWithDefaults(int workflowId, int windowId, Map<String, Object> defaultFieldValues) implements CommandAction {
		public LaunchWorkflowWithDefaults {
			defaultFieldValues = defaultFieldValues == null ? Map.of() : Map.copyOf(defaultFieldValues);
		}
	}

	/** Invoke an enabled toolbar action on the active AD_Window. */
	record ContextualToolbarAction(int windowNo, String buttonName) implements CommandAction { }

	/** Invoke an enabled toolbar process button on the active tab. */
	record ContextualProcessAction(int windowNo, int tabId, int processId, String columnName) implements CommandAction { }

	/** Open WDocActionPanel pre-selected to the requested document action for explicit confirmation. */
	record ContextualDocAction(int windowNo, int tabId, String docActionCode, String docActionLabel) implements CommandAction { }

	/** Run legacy DocumentNo lookup across configured MSearchDefinition entries. */
	record DocumentNoSearch(String documentNo) implements CommandAction { }

	/** Replace the command palette input with a scope prefix (e.g. {@code /bp }). */
	record ApplyScopePrefix(String prefixText) implements CommandAction { }

	/** Render a compact read-only answer card inside the palette with an optional zoom follow-up action. */
	record InlineAnswer(String title, String bodyText, CommandAction zoomAction) implements CommandAction { }

	/** Hand off a multi-step or ambiguous prompt to an AI Assistant panel via {@link IAIAssistantHandoffHandler}. */
	record AssistantHandoff(String prompt, Map<String, Object> contextData) implements CommandAction {
		public AssistantHandoff {
			contextData = contextData == null ? Map.of() : Map.copyOf(contextData);
		}
	}

	/** Escape hatch for in-process UI providers. */
	record CustomAction(Runnable runnable) implements CommandAction { }
}
