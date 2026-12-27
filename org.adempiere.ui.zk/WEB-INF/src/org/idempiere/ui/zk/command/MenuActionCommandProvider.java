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
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;

import org.adempiere.webui.panel.AbstractMenuPanel;
import org.adempiere.webui.util.Icon;
import org.adempiere.webui.util.TreeUtils;
import org.compiere.model.MMenu;
import org.compiere.model.MRole;
import org.compiere.model.MTab;
import org.compiere.model.MToolBarButtonRestrict;
import org.compiere.model.MTreeNode;
import org.compiere.model.MUserQuery;
import org.compiere.util.Util;
import org.idempiere.ui.command.CommandAction;
import org.idempiere.ui.command.CommandCategory;
import org.idempiere.ui.command.CommandContext;
import org.idempiere.ui.command.CommandFilterCompiler;
import org.idempiere.ui.command.CommandFuzzyMatcher;
import org.idempiere.ui.command.CommandFuzzyMatcher.FindSplitResult;
import org.idempiere.ui.command.CommandFuzzyMatcher.MatchResult;
import org.idempiere.ui.command.CommandFuzzyMatcher.ParsedVerbQuery;
import org.idempiere.ui.command.CommandFuzzyMatcher.VerbType;
import org.idempiere.ui.command.CommandItem;
import org.idempiere.ui.command.CommandScope;
import org.idempiere.ui.command.ICommandProvider;
import org.zkoss.zk.ui.Component;
import org.zkoss.zul.DefaultTreeNode;
import org.zkoss.zul.Tree;
import org.zkoss.zul.Treechildren;
import org.zkoss.zul.Treeitem;

/**
 * Tier 1 provider indexing accessible {@code AD_Menu} entries with:
 * <ul>
 *   <li>Fuzzy multi-token matching &amp; recency boost</li>
 *   <li>Creation verb shortcuts ({@code "new <window>"}, {@code "create <window>"})</li>
 *   <li>Find verb shortcuts ({@code "find <window>"} opening {@code FindWindow} + saved {@code AD_UserQuery} views,
 *       and {@code "find <window> <term>"} opening the window filtered across text selection/identifier columns)</li>
 *   <li>Inline {@code + New} / {@code Shift+Enter} and {@code ★ Favourite} affordances</li>
 * </ul>
 */
public class MenuActionCommandProvider implements ICommandProvider {

	private static final int MAX_RESULTS = 25;
	private static final int MAX_SAVED_QUERIES_PER_WINDOW = 5;

	private record MenuEntry(int menuId, String label, String description, String type,
			int windowId, boolean canCreateNew, String iconSclass) { }

	@Override
	public String getId() {
		return "org.idempiere.ui.zk.command.menu";
	}

	@Override
	public int getPriority() {
		return 30;
	}

	@Override
	public boolean supportsScope(CommandScope scope) {
		return scope == CommandScope.ALL || scope == CommandScope.MENUS || scope == CommandScope.ACTIONS;
	}

	@Override
	public List<CommandItem> search(CommandContext context) {
		Tree menuTree = context.getAttribute(CommandPaletteMessages.ATTR_MENU_TREE);
		if (menuTree == null) {
			return List.of();
		}
		Properties ctx = context.getCtx();
		String query = context.getQuery();
		if (Util.isEmpty(query, true)) {
			// Zero-query state shows Recent menus via RecentItemsCommandProvider
			if (context.getScope() != CommandScope.MENUS) {
				return List.of();
			}
		}

		List<MenuEntry> entries = collectMenuEntries(ctx, menuTree);
		Set<Integer> recentMenuIds = new HashSet<>(RecentItemsCommandProvider.loadRecentMenuIds(
				ctx, context.getRoleId(), context.getUserId()));

		ParsedVerbQuery parsed = CommandFuzzyMatcher.parseVerbQuery(query, ctx);
		List<CommandItem> results = new ArrayList<>();

		if (parsed.verbType() == VerbType.CREATE) {
			buildCreateVerbResults(ctx, entries, recentMenuIds, parsed.remainder(), results);
		} else if (parsed.verbType() == VerbType.FIND) {
			buildFindVerbResults(ctx, entries, recentMenuIds, parsed.remainder(), results);
		} else {
			buildStandardResults(ctx, entries, recentMenuIds, query, context.getScope(), results);
		}

		results.sort((a, b) -> Integer.compare(b.getScore(), a.getScore()));
		if (results.size() > MAX_RESULTS) {
			return results.subList(0, MAX_RESULTS);
		}
		return results;
	}

	private void buildCreateVerbResults(Properties ctx, List<MenuEntry> entries, Set<Integer> recentMenuIds,
			String remainder, List<CommandItem> results) {
		String newPrefix = CommandPaletteMessages.get(ctx, "New", "New");
		for (MenuEntry entry : entries) {
			if (!"window".equals(entry.type()) || !entry.canCreateNew()) {
				continue;
			}
			int recencyBoost = recentMenuIds.contains(entry.menuId()) ? 35 : 0;
			if (Util.isEmpty(remainder, true)) {
				results.add(CommandItem.builder("menu:new:" + entry.menuId(),
								newPrefix + " " + entry.label(),
								CommandCategory.NAVIGATION,
								new CommandAction.NewWindowRecord(entry.menuId(), entry.windowId()))
						.subtitle(entry.description())
						.badge(newPrefix)
						.iconSclass(Icon.getIconSclass(Icon.NEW))
						.score(500 + recencyBoost)
						.build());
			} else {
				MatchResult mr = CommandFuzzyMatcher.match(remainder, entry.label(), entry.description());
				if (mr.isMatch()) {
					results.add(CommandItem.builder("menu:new:" + entry.menuId(),
									newPrefix + " " + entry.label(),
									CommandCategory.NAVIGATION,
									new CommandAction.NewWindowRecord(entry.menuId(), entry.windowId()))
							.subtitle(entry.description())
							.badge(newPrefix)
							.iconSclass(Icon.getIconSclass(Icon.NEW))
							.score(mr.score() + 120 + recencyBoost)
							.build());
				}
			}
		}
	}

	private void buildFindVerbResults(Properties ctx, List<MenuEntry> entries, Set<Integer> recentMenuIds,
			String remainder, List<CommandItem> results) {
		String findPrefix = CommandPaletteMessages.get(ctx, "Find", "Find");
		List<MenuEntry> matchedForSavedQueries = new ArrayList<>();

		for (MenuEntry entry : entries) {
			if (!"window".equals(entry.type()) || entry.windowId() <= 0) {
				continue;
			}
			int recencyBoost = recentMenuIds.contains(entry.menuId()) ? 35 : 0;
			if (Util.isEmpty(remainder, true)) {
				results.add(CommandItem.builder("menu:find:" + entry.menuId(),
								findPrefix + " " + entry.label(),
								CommandCategory.NAVIGATION,
								new CommandAction.OpenWindowFind(entry.menuId(), entry.windowId(), null))
						.subtitle(entry.description())
						.badge(findPrefix)
						.iconSclass(Icon.getIconSclass(Icon.FIND))
						.score(500 + recencyBoost)
						.build());
				continue;
			}

			// First check full remainder against window name ("find sales order")
			MatchResult directMatch = CommandFuzzyMatcher.match(remainder, entry.label(), entry.description());
			if (directMatch.isMatch() && directMatch.score() >= CommandFuzzyMatcher.SCORE_ALL_TOKENS) {
				results.add(CommandItem.builder("menu:find:" + entry.menuId(),
								findPrefix + " " + entry.label(),
								CommandCategory.NAVIGATION,
								new CommandAction.OpenWindowFind(entry.menuId(), entry.windowId(), null))
						.subtitle(entry.description())
						.badge(findPrefix)
						.iconSclass(Icon.getIconSclass(Icon.FIND))
						.score(directMatch.score() + 120 + recencyBoost)
						.build());
				if (matchedForSavedQueries.size() < 2) {
					matchedForSavedQueries.add(entry);
				}
			}

			// Also check split ("find sales order 80000" -> window "sales order", term "80000")
			FindSplitResult split = CommandFuzzyMatcher.matchWindowPrefixWithTrailingTerm(remainder, entry.label());
			if (split != null) {
				String title = findPrefix + " in " + entry.label() + ": " + split.searchTerm();
				results.add(CommandItem.builder("menu:findterm:" + entry.menuId() + ":" + split.searchTerm(),
								title,
								CommandCategory.NAVIGATION,
								new CommandAction.OpenWindowFind(entry.menuId(), entry.windowId(), split.searchTerm()))
						.subtitle(CommandPaletteMessages.get(ctx, "CommandPaletteFilterWindowHint",
								"Open window filtered across text selection & identifier columns"))
						.badge(findPrefix)
						.iconSclass(Icon.getIconSclass(Icon.SEARCH))
						.score(split.matchResult().score() + 160 + recencyBoost)
						.build());
			}
		}

		// Surface accessible saved AD_UserQuery views for top matched window(s)
		for (MenuEntry entry : matchedForSavedQueries) {
			MTab primaryTab = CommandFilterCompiler.findPrimaryTab(ctx, entry.windowId());
			if (primaryTab == null) {
				continue;
			}
			MUserQuery[] queries = MUserQuery.get(ctx, primaryTab.getAD_Tab_ID());
			if (queries == null) {
				continue;
			}
			int added = 0;
			for (MUserQuery uq : queries) {
				if (added >= MAX_SAVED_QUERIES_PER_WINDOW) {
					break;
				}
				if (uq == null || !uq.isActive()) {
					continue;
				}
				added++;
				results.add(CommandItem.builder("menu:uq:" + uq.getAD_UserQuery_ID(),
								entry.label() + " — " + uq.getName(),
								CommandCategory.NAVIGATION,
								new CommandAction.OpenWindowSavedQuery(entry.menuId(), entry.windowId(),
										primaryTab.getAD_Tab_ID(), uq.getAD_UserQuery_ID()))
						.subtitle(uq.getDescription())
						.badge("Saved View")
						.iconSclass("z-icon-filter")
						.score(850 - added)
						.build());
			}
		}
	}

	private void buildStandardResults(Properties ctx, List<MenuEntry> entries, Set<Integer> recentMenuIds,
			String query, CommandScope scope, List<CommandItem> results) {
		boolean zeroQuery = Util.isEmpty(query, true);
		for (MenuEntry entry : entries) {
			if (scope == CommandScope.ACTIONS && "window".equals(entry.type())) {
				// Under ">" Actions scope, skip plain navigation windows (keep processes/reports/forms)
				continue;
			}
			int recencyBoost = recentMenuIds.contains(entry.menuId()) ? 35 : 0;
			MatchResult mr = zeroQuery
					? new MatchResult(1, List.of())
					: CommandFuzzyMatcher.match(query, entry.label(), entry.description());
			if (!mr.isMatch()) {
				continue;
			}
			CommandItem.Builder builder = CommandItem.builder(
							"menu:" + entry.menuId(),
							entry.label(),
							CommandCategory.NAVIGATION,
							new CommandAction.OpenMenu(entry.menuId()))
					.subtitle(entry.description())
					.badge(capitalizeType(entry.type()))
					.iconSclass(entry.iconSclass())
					.highlightRanges(mr.highlights())
					.favorite(entry.menuId(), true)
					.score(mr.score() + recencyBoost);

			if (entry.canCreateNew() && entry.windowId() > 0) {
				builder.secondaryAction(
						new CommandAction.NewWindowRecord(entry.menuId(), entry.windowId()),
						CommandPaletteMessages.get(ctx, "New", "New") + " (Shift+Enter)");
			}
			results.add(builder.build());
		}
	}

	private List<MenuEntry> collectMenuEntries(Properties ctx, Tree menuTree) {
		List<MenuEntry> entries = new ArrayList<>();
		MRole role = MRole.getDefault(ctx, false);
		if (menuTree.getModel() == null) {
			TreeUtils.traverse(menuTree, treeItem -> {
				if (!treeItem.isVisible() || isFolder(treeItem)) {
					return;
				}
				String val = treeItem.getValue();
				if (Util.isEmpty(val, true)) {
					return;
				}
				try {
					int menuId = Integer.parseInt(val);
					String type = (String) treeItem.getAttribute(AbstractMenuPanel.MENU_TYPE_ATTRIBUTE);
					MenuEntry entry = buildMenuEntry(ctx, role, menuId, type);
					if (entry != null) {
						entries.add(entry);
					}
				} catch (NumberFormatException ignored) {
				}
			});
		} else {
			TreeUtils.traverse(menuTree.getModel(), (DefaultTreeNode<?> treeNode) -> {
				if (treeNode.getData() instanceof MTreeNode mNode && mNode.isLeaf()) {
					String type = resolveType(mNode);
					MenuEntry entry = buildMenuEntry(ctx, role, mNode.getNode_ID(), type);
					if (entry != null) {
						entries.add(entry);
					}
				}
			});
		}
		return entries;
	}

	private MenuEntry buildMenuEntry(Properties ctx, MRole role, int menuId, String type) {
		MMenu menu = MMenu.get(menuId);
		if (menu == null || !menu.isActive()) {
			return null;
		}
		String label = menu.get_Translation(MMenu.COLUMNNAME_Name);
		if (Util.isEmpty(label, true)) {
			return null;
		}
		String desc = menu.get_Translation(MMenu.COLUMNNAME_Description);
		int windowId = menu.getAD_Window_ID();
		boolean canCreateNew = false;
		if (windowId > 0 && "window".equals(type) && role != null) {
			Boolean rw = role.getWindowAccess(windowId);
			canCreateNew = Boolean.TRUE.equals(rw) && !MToolBarButtonRestrict.isNewButtonRestricted(windowId);
		}
		boolean isActionInfo = "info".equals(type)
				&& RelatedWindowItemsCommandProvider.hasInfoProcesses(menu.getAD_InfoWindow_ID());
		String effectiveType = isActionInfo ? "process" : (type != null ? type : "window");
		return new MenuEntry(menuId, label, desc, effectiveType,
				windowId, canCreateNew, iconForType(effectiveType));
	}

	private String resolveType(MTreeNode mNode) {
		if (mNode.isReport()) return "report";
		if (mNode.isProcess()) return "process";
		if (mNode.isForm()) return "form";
		if (mNode.isInfo()) return "info";
		if (mNode.isWorkFlow()) return "workflow";
		return "window";
	}

	private String iconForType(String type) {
		if ("report".equals(type)) return Icon.getIconSclass(Icon.REPORT);
		if ("process".equals(type)) return Icon.getIconSclass(Icon.PROCESS);
		if ("form".equals(type)) return Icon.getIconSclass(Icon.FORM);
		if ("info".equals(type)) return Icon.getIconSclass(Icon.INFO);
		if ("workflow".equals(type)) return Icon.getIconSclass(Icon.WORKFLOW);
		return Icon.getIconSclass(Icon.WINDOW);
	}

	private String capitalizeType(String type) {
		if (Util.isEmpty(type, true)) {
			return "Window";
		}
		return Character.toUpperCase(type.charAt(0)) + type.substring(1);
	}

	private boolean isFolder(Treeitem treeItem) {
		for (Component c : treeItem.getChildren()) {
			if (c instanceof Treechildren tc && !tc.getChildren().isEmpty()) {
				return true;
			}
		}
		return false;
	}
}
