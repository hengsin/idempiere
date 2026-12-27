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
package org.idempiere.ui.zk.command;

import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import org.adempiere.webui.util.Icon;
import org.compiere.model.MMenu;
import org.compiere.model.MPreference;
import org.compiere.model.MRecentItem;
import org.compiere.model.MRole;
import org.compiere.model.MTable;
import org.compiere.model.MWindow;
import org.compiere.model.Query;
import org.compiere.model.SystemIDs;
import org.compiere.util.Util;
import org.idempiere.ui.command.CommandAction;
import org.idempiere.ui.command.CommandCategory;
import org.idempiere.ui.command.CommandContext;
import org.idempiere.ui.command.CommandFuzzyMatcher;
import org.idempiere.ui.command.CommandFuzzyMatcher.MatchResult;
import org.idempiere.ui.command.CommandItem;
import org.idempiere.ui.command.CommandScope;
import org.idempiere.ui.command.ICommandProvider;

/**
 * Tier 1 provider surfacing recently accessed records ({@link MRecentItem})
 * and recently accessed menu items (from user preferences).
 */
public class RecentItemsCommandProvider implements ICommandProvider {

	private static final int MAX_ZERO_QUERY_RECORDS = 6;
	private static final int MAX_ZERO_QUERY_MENUS = 5;

	@Override
	public String getId() {
		return "org.idempiere.ui.zk.command.recent";
	}

	@Override
	public int getPriority() {
		return 20;
	}

	@Override
	public boolean supportsScope(CommandScope scope) {
		return scope == CommandScope.ALL || scope == CommandScope.ACTIONS
				|| scope == CommandScope.RECORDS || scope == CommandScope.MENUS;
	}

	@Override
	public List<CommandItem> search(CommandContext context) {
		Properties ctx = context.getCtx();
		MRole role = MRole.getDefault(ctx, false);
		if (role == null) {
			return List.of();
		}
		String query = context.getQuery();
		boolean zeroQuery = Util.isEmpty(query, true);
		CommandScope scope = context.getScope();
		int activeWindowId = context.getActiveWindowId();
		List<CommandItem> results = new ArrayList<>();

		// 1. Recent Records (MRecentItem) — scoped to active window when one is open, otherwise global
		if (scope == CommandScope.ALL || scope == CommandScope.ACTIONS || scope == CommandScope.RECORDS) {
			List<MRecentItem> recentItems = MRecentItem.getFromUser(ctx, context.getUserId());
			int count = 0;
			for (MRecentItem ri : recentItems) {
				if (ri == null || ri.getAD_Window_ID() <= 0 || ri.getAD_Table_ID() <= 0) {
					continue;
				}
				if (activeWindowId > 0 && ri.getAD_Window_ID() != activeWindowId) {
					continue;
				}
				if (role.getWindowAccess(ri.getAD_Window_ID()) == null) {
					continue;
				}
				String label = ri.getLabel();
				if (Util.isEmpty(label, true)) {
					continue;
				}
				MTable table = MTable.get(ctx, ri.getAD_Table_ID());
				if (table == null) {
					continue;
				}
				MWindow win = MWindow.get(ctx, ri.getAD_Window_ID());
				String winName = win != null ? win.get_Translation(MWindow.COLUMNNAME_Name) : table.getTableName();
				CommandAction action = new CommandAction.OpenWindowRecord(
						ri.getAD_Window_ID(), table.getTableName(), ri.getRecord_ID(), ri.getRecord_UU());

				if (zeroQuery) {
					if (count++ >= MAX_ZERO_QUERY_RECORDS) {
						break;
					}
					results.add(CommandItem.builder("rec:ri:" + ri.getAD_RecentItem_ID(), label, CommandCategory.RECENT, action)
							.badge(winName)
							.iconSclass("z-icon-history")
							.score(100 - count)
							.build());
				} else {
					String q = query.startsWith("/") ? query.substring(1).trim() : query;
					if (q.isEmpty()) {
						continue;
					}
					MatchResult mr = CommandFuzzyMatcher.match(q, label, winName);
					if (mr.isMatch()) {
						results.add(CommandItem.builder("rec:ri:" + ri.getAD_RecentItem_ID(), label, CommandCategory.RECENT, action)
								.badge(winName)
								.iconSclass("z-icon-history")
								.highlightRanges(mr.highlights())
								.score(mr.score() + 20)
								.build());
					}
				}
			}
		}

		// 2. Recent Menus (global zero-query only when no window is active)
		if (activeWindowId <= 0 && zeroQuery
				&& (scope == CommandScope.ALL || scope == CommandScope.ACTIONS || scope == CommandScope.MENUS)) {
			List<Integer> recentMenuIds = loadRecentMenuIds(ctx, context.getRoleId(), context.getUserId());
			int count = 0;
			for (int menuId : recentMenuIds) {
				if (count >= MAX_ZERO_QUERY_MENUS) {
					break;
				}
				MMenu menu = MMenu.get(menuId);
				if (menu == null || !menu.isActive() || !isMenuAccessible(role, menu)) {
					continue;
				}
				String label = menu.get_Translation(MMenu.COLUMNNAME_Name);
				if (Util.isEmpty(label, true)) {
					continue;
				}
				count++;
				boolean isActionInfo = MMenu.ACTION_Info.equals(menu.getAction())
						&& RelatedWindowItemsCommandProvider.hasInfoProcesses(menu.getAD_InfoWindow_ID());
				results.add(CommandItem.builder("rec:menu:" + menuId, label, CommandCategory.RECENT,
								new CommandAction.OpenMenu(menuId))
						.subtitle(menu.get_Translation(MMenu.COLUMNNAME_Description))
						.badge(isActionInfo ? "Process" : menuBadge(menu.getAction()))
						.iconSclass(isActionInfo ? Icon.getIconSclass(Icon.PROCESS) : menuIcon(menu.getAction()))
						.score(50 - count)
						.build());
			}
		}

		return results;
	}

	public static List<Integer> loadRecentMenuIds(Properties ctx, int roleId, int userId) {
		List<Integer> ids = new ArrayList<>();
		String attribute = roleId + "|RecentMenuItems";
		MPreference preference = new Query(ctx, MPreference.Table_Name,
				"PreferenceFor=? AND Attribute=? AND AD_Org_ID=? AND AD_User_ID=? AND AD_Window_ID=?", null)
				.setClient_ID()
				.setParameters("W", attribute, 0, userId, SystemIDs.WINDOW_MENU)
				.first();
		if (preference != null && !Util.isEmpty(preference.getValue(), true)) {
			for (String raw : preference.getValue().split("[,]")) {
				try {
					ids.add(Integer.parseInt(raw.trim()));
				} catch (NumberFormatException ignored) {
				}
			}
		}
		return ids;
	}

	private boolean isMenuAccessible(MRole role, MMenu menu) {
		String action = menu.getAction();
		if (MMenu.ACTION_Window.equals(action)) {
			return role.getWindowAccess(menu.getAD_Window_ID()) != null;
		} else if (MMenu.ACTION_Process.equals(action) || MMenu.ACTION_Report.equals(action)) {
			Boolean a = role.getProcessAccess(menu.getAD_Process_ID());
			return a != null && a;
		} else if (MMenu.ACTION_Form.equals(action)) {
			Boolean a = role.getFormAccess(menu.getAD_Form_ID());
			return a != null && a;
		} else if (MMenu.ACTION_Info.equals(action)) {
			Boolean a = role.getInfoAccess(menu.getAD_InfoWindow_ID());
			return a != null && a;
		} else if (MMenu.ACTION_WorkFlow.equals(action)) {
			Boolean a = role.getWorkflowAccess(menu.getAD_Workflow_ID());
			return a != null && a;
		}
		return true;
	}

	private String menuIcon(String action) {
		if (MMenu.ACTION_Report.equals(action)) return Icon.getIconSclass(Icon.REPORT);
		if (MMenu.ACTION_Process.equals(action)) return Icon.getIconSclass(Icon.PROCESS);
		if (MMenu.ACTION_Form.equals(action)) return Icon.getIconSclass(Icon.FORM);
		if (MMenu.ACTION_Info.equals(action)) return Icon.getIconSclass(Icon.INFO);
		if (MMenu.ACTION_WorkFlow.equals(action)) return Icon.getIconSclass(Icon.WORKFLOW);
		return Icon.getIconSclass(Icon.WINDOW);
	}

	private String menuBadge(String action) {
		if (MMenu.ACTION_Report.equals(action)) return "Report";
		if (MMenu.ACTION_Process.equals(action)) return "Process";
		if (MMenu.ACTION_Form.equals(action)) return "Form";
		if (MMenu.ACTION_Info.equals(action)) return "Info";
		if (MMenu.ACTION_WorkFlow.equals(action)) return "Workflow";
		return "Window";
	}
}
