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

import org.adempiere.util.Callback;
import org.adempiere.webui.LayoutUtils;
import org.adempiere.webui.apps.GlobalSearch;
import org.adempiere.webui.component.Messagebox;
import org.adempiere.webui.session.SessionManager;
import org.adempiere.webui.util.FeedbackManager;
import org.adempiere.webui.util.Icon;
import org.adempiere.webui.window.AboutWindow;
import org.adempiere.webui.window.Dialog;
import org.adempiere.webui.window.WPreference;
import org.compiere.model.MRole;
import org.compiere.model.MUser;
import org.compiere.util.Env;
import org.compiere.util.Msg;
import org.compiere.util.Util;
import org.idempiere.ui.command.CommandAction;
import org.idempiere.ui.command.CommandCategory;
import org.idempiere.ui.command.CommandContext;
import org.idempiere.ui.command.CommandFuzzyMatcher;
import org.idempiere.ui.command.CommandFuzzyMatcher.MatchResult;
import org.idempiere.ui.command.CommandItem;
import org.idempiere.ui.command.CommandScope;
import org.idempiere.ui.command.ICommandProvider;
import org.zkoss.zk.ui.Component;
import org.zkoss.zk.ui.Executions;
import org.zkoss.zk.ui.Page;
import org.zkoss.zul.Popup;

/**
 * Tier 1 provider surfacing global session and desktop actions
 * (Change Role, Preference, Role Info, Menu, Global Search, About, Feedback, Logout).
 * Especially useful when the Command Palette is opened from the Home tab.
 */
public class GlobalActionsCommandProvider implements ICommandProvider {

	private static final int ZERO_QUERY_LIMIT_HOME = 8;
	private static final int ZERO_QUERY_LIMIT_WINDOW = 4;

	@Override
	public String getId() {
		return "org.idempiere.ui.zk.command.global";
	}

	@Override
	public int getPriority() {
		return 25;
	}

	@Override
	public boolean supportsScope(CommandScope scope) {
		return scope == CommandScope.ALL || scope == CommandScope.ACTIONS;
	}

	@Override
	public List<CommandItem> search(CommandContext context) {
		Properties ctx = context.getCtx();
		String query = context.getQuery();
		boolean zeroQuery = Util.isEmpty(query, true);
		List<CommandItem> candidates = new ArrayList<>();

		addIfMatches(candidates, query, zeroQuery,
				"global:changerole",
				getMsg(ctx, "changeRole", "Change Role"),
				"Switch client, role, organization, or warehouse",
				"Session",
				"z-icon-users",
				null,
				new CommandAction.CustomAction(this::runChangeRole),
				95);

		addIfMatches(candidates, query, zeroQuery,
				"global:preference",
				getMsg(ctx, "Preference", "Preference"),
				"User preferences and display settings",
				"Settings",
				Icon.getIconSclass(Icon.PREFERENCE),
				null,
				new CommandAction.CustomAction(this::runPreference),
				92);

		addIfMatches(candidates, query, zeroQuery,
				"global:logout",
				getMsg(ctx, "Logout", "Log Out"),
				"End the current session",
				"Session",
				"z-icon-sign-out",
				null,
				new CommandAction.CustomAction(this::runLogout),
				90);

		addIfMatches(candidates, query, zeroQuery,
				"global:roleinfo",
				getMsg(ctx, "RoleInfo", "Role Info"),
				"Show current role details and access info",
				"Info",
				Icon.getIconSclass(Icon.INFO),
				null,
				new CommandAction.CustomAction(this::runRoleInfo),
				84);

		addIfMatches(candidates, query, zeroQuery,
				"global:menu",
				getMsg(ctx, "Menu", "Menu"),
				"Open application menu tree",
				null,
				Icon.getIconSclass(Icon.SITEMAP),
				"Alt+M",
				new CommandAction.CustomAction(this::runOpenMenu),
				82);

		addIfMatches(candidates, query, zeroQuery,
				"global:search",
				getMsg(ctx, "search", "Global Search"),
				"Focus header menu & record search box",
				null,
				Icon.getIconSclass(Icon.SEARCH),
				"Alt+G",
				new CommandAction.CustomAction(this::runFocusGlobalSearch),
				80);

		addIfMatches(candidates, query, zeroQuery,
				"global:about",
				getMsg(ctx, "About", "About"),
				"Version and system information",
				null,
				Icon.getIconSclass(Icon.HELP),
				null,
				new CommandAction.CustomAction(this::runAbout),
				76);

		addIfMatches(candidates, query, zeroQuery,
				"global:feedback:request",
				getMsg(ctx, "RequestNew", "New Support Request"),
				getMsg(ctx, "Feedback", "Feedback"),
				"Feedback",
				Icon.getIconSclass(Icon.COMMENT),
				null,
				new CommandAction.CustomAction(FeedbackManager::createNewRequest),
				72);

		addIfMatches(candidates, query, zeroQuery,
				"global:feedback:email",
				getMsg(ctx, "EMailSupport", "EMail Support"),
				getMsg(ctx, "Feedback", "Feedback"),
				"Feedback",
				Icon.getIconSclass(Icon.ENVELOPE),
				null,
				new CommandAction.CustomAction(() -> FeedbackManager.emailSupport(false)),
				70);

		candidates.sort((a, b) -> Integer.compare(b.getScore(), a.getScore()));
		if (zeroQuery) {
			int limit = context.getActiveWindowId() > 0 ? ZERO_QUERY_LIMIT_WINDOW : ZERO_QUERY_LIMIT_HOME;
			if (candidates.size() > limit) {
				return candidates.subList(0, limit);
			}
		}
		return candidates;
	}

	private void addIfMatches(List<CommandItem> out, String query, boolean zeroQuery,
			String id, String title, String subtitle, String badge, String iconSclass,
			String shortcut, CommandAction action, int basePriority) {
		if (zeroQuery) {
			out.add(CommandItem.builder(id, title, CommandCategory.GLOBAL, action)
					.subtitle(subtitle)
					.badge(badge)
					.iconSclass(iconSclass)
					.shortcutHint(shortcut)
					.score(basePriority)
					.build());
			return;
		}
		MatchResult mr = CommandFuzzyMatcher.match(query, title, subtitle);
		if (mr.isMatch()) {
			out.add(CommandItem.builder(id, title, CommandCategory.GLOBAL, action)
					.subtitle(subtitle)
					.badge(badge)
					.iconSclass(iconSclass)
					.shortcutHint(shortcut)
					.highlightRanges(mr.highlights())
					.score(mr.score() + basePriority)
					.build());
		}
	}

	private String getMsg(Properties ctx, String key, String fallback) {
		String msg = Msg.getMsg(ctx, key);
		if (Util.isEmpty(msg, true) || key.equals(msg)) {
			return fallback;
		}
		return Util.cleanAmp(msg);
	}

	private void runChangeRole() {
		MUser user = MUser.get(Env.getCtx());
		if (SessionManager.getAppDesktop().isPendingWindow()) {
			Dialog.ask(0, "ProceedWithTask?", new Callback<Boolean>() {
				@Override
				public void onCallback(Boolean result) {
					if (Boolean.TRUE.equals(result)) {
						SessionManager.changeRole(user);
					}
				}
			});
		} else {
			SessionManager.changeRole(user);
		}
	}

	private void runLogout() {
		if (SessionManager.getAppDesktop().isPendingWindow()) {
			Dialog.ask(0, "ProceedWithTask?", new Callback<Boolean>() {
				@Override
				public void onCallback(Boolean result) {
					if (Boolean.TRUE.equals(result)) {
						SessionManager.logoutSession();
					}
				}
			});
		} else {
			SessionManager.logoutSession();
		}
	}

	private void runPreference() {
		Page page = currentPage();
		if (page == null) {
			return;
		}
		WPreference pref = new WPreference();
		pref.setTitle(getMsg(Env.getCtx(), "Preference", "Preference"));
		pref.setPage(page);
		LayoutUtils.openOverlappedWindow(page.getFirstRoot(), pref, "middle_center");
	}

	private void runRoleInfo() {
		Properties ctx = Env.getCtx();
		MRole role = MRole.getDefault(ctx, false);
		if (role != null) {
			Messagebox.showDialog(role.toStringX(ctx), getMsg(ctx, "RoleInfo", "Role Info"),
					Messagebox.OK, Messagebox.INFORMATION);
		}
	}

	private void runAbout() {
		Page page = currentPage();
		if (page == null) {
			return;
		}
		AboutWindow win = new AboutWindow();
		win.setPage(page);
		win.doHighlighted();
	}

	private void runOpenMenu() {
		Component popup = findHeaderFellow("menuTreePopup");
		Component btnMenu = findHeaderFellow("menuButton");
		if (popup instanceof Popup p && btnMenu != null) {
			p.open(btnMenu, "after_start");
			p.setFocus(true);
		}
	}

	private void runFocusGlobalSearch() {
		Component lookup = findHeaderFellow("menuLookup");
		if (lookup instanceof GlobalSearch gs) {
			gs.setFocus(true);
		}
	}

	private Component findHeaderFellow(String id) {
		Page page = currentPage();
		if (page == null) {
			return null;
		}
		for (Component root : page.getRoots()) {
			Component found = root.getFellowIfAny(id, true);
			if (found != null) {
				return found;
			}
		}
		return null;
	}

	private Page currentPage() {
		if (Executions.getCurrent() != null && Executions.getCurrent().getDesktop() != null) {
			return Executions.getCurrent().getDesktop().getFirstPage();
		}
		return null;
	}
}
