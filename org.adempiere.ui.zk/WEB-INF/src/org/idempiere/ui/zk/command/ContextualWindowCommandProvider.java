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

import org.adempiere.webui.adwindow.ADTabpanel;
import org.adempiere.webui.adwindow.ADWindow;
import org.adempiere.webui.adwindow.ADWindowContent;
import org.adempiere.webui.adwindow.ADWindowToolbar;
import org.adempiere.webui.adwindow.IADTabpanel;
import org.adempiere.webui.adwindow.ToolbarProcessButton;
import org.adempiere.webui.component.ToolBarButton;
import org.adempiere.webui.editor.IProcessButton;
import org.adempiere.webui.editor.WButtonEditor;
import org.adempiere.webui.panel.WDocActionPanel;
import org.adempiere.webui.util.Icon;
import org.compiere.model.GridTab;
import org.compiere.model.MUserQuery;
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
import org.zkoss.zul.Listitem;

/**
 * Tier 1 provider surfacing enabled toolbar actions, tab toolbar process buttons,
 * and valid Document Actions for the currently active AD_Window.
 */
public class ContextualWindowCommandProvider implements ICommandProvider {

	private static final int ZERO_QUERY_LIMIT = 8;

	private record ToolbarActionSpec(String buttonName, String msgKey, String iconName, String shortcut, int basePriority) { }

	private static final List<ToolbarActionSpec> TOOLBAR_SPECS = List.of(
			new ToolbarActionSpec("New", "New", Icon.NEW, "Alt+N", 90),
			new ToolbarActionSpec("Save", "Save", Icon.SAVE, "Alt+S", 88),
			new ToolbarActionSpec("Print", "Print", "print", "Alt+P", 85),
			new ToolbarActionSpec("ZoomAcross", "ZoomAcross", Icon.ZOOM, null, 82),
			new ToolbarActionSpec("Attachment", "Attachment", Icon.ATTACHMENT, null, 80),
			new ToolbarActionSpec("Find", "Find", Icon.FIND, "Alt+F", 78),
			new ToolbarActionSpec("Report", "Report", Icon.REPORT, null, 76),
			new ToolbarActionSpec("Copy", "Copy", "copy", "Alt+C", 74),
			new ToolbarActionSpec("Refresh", "Refresh", Icon.REFRESH, "Alt+E", 72),
			new ToolbarActionSpec("Toggle", "Multi", Icon.MULTI, "Alt+T", 70),
			new ToolbarActionSpec("Chat", "Chat", Icon.COMMENT, null, 68),
			new ToolbarActionSpec("Requests", "Requests", Icon.TASK, null, 66),
			new ToolbarActionSpec("Export", "Export", Icon.EXPORT, null, 64),
			new ToolbarActionSpec("Delete", "Delete", Icon.DELETE, "Alt+D", 60)
	);

	@Override
	public String getId() {
		return "org.idempiere.ui.zk.command.contextual";
	}

	@Override
	public int getPriority() {
		return 10;
	}

	@Override
	public boolean supportsScope(CommandScope scope) {
		return scope == CommandScope.ALL || scope == CommandScope.ACTIONS;
	}

	@Override
	public List<CommandItem> search(CommandContext context) {
		ADWindow adWindow = context.getAttribute(CommandPaletteMessages.ATTR_ACTIVE_AD_WINDOW);
		if (adWindow == null || adWindow.getADWindowContent() == null) {
			return List.of();
		}
		ADWindowContent content = adWindow.getADWindowContent();
		ADWindowToolbar toolbar = content.getToolbar();
		IADTabpanel tabpanel = content.getActiveTabpanel();
		GridTab gridTab = content.getActiveGridTab();
		String query = context.getQuery();
		boolean zeroQuery = Util.isEmpty(query, true);
		String recordSuffix = !Util.isEmpty(context.getActiveRecordSummary(), true)
				? context.getActiveWindowName() + " " + context.getActiveRecordSummary()
				: context.getActiveWindowName();

		List<CommandItem> candidates = new ArrayList<>();

		// 1. Valid Document Actions (open WDocActionPanel pre-selected for explicit confirmation)
		if (gridTab != null && gridTab.getRecord_ID() > 0 && gridTab.getValue("DocStatus") != null) {
			IProcessButton docActionBtn = content.findDocActionButton();
			if (isDocActionEnabled(docActionBtn)) {
				try {
					WDocActionPanel actionPanel = new WDocActionPanel(gridTab, true);
					List<Listitem> actions = actionPanel.getDocActionItems();
					for (Listitem li : actions) {
						String code = li.getValue() != null ? li.getValue().toString() : null;
						String actionLabel = li.getLabel();
						if (Util.isEmpty(code, true) || Util.isEmpty(actionLabel, true)) {
							continue;
						}
						String title = actionLabel + (!Util.isEmpty(recordSuffix, true) ? " — " + recordSuffix : "");
						addIfMatches(candidates, query, zeroQuery,
								"ctx:docaction:" + code,
								title,
								CommandPaletteMessages.get(context.getCtx(), "DocAction", "Document Action"),
								CommandPaletteMessages.get(context.getCtx(), "DocAction", "DocAction"),
								Icon.getIconSclass(Icon.PROCESS),
								null,
								new CommandAction.ContextualDocAction(context.getActiveWindowNo(),
										gridTab.getAD_Tab_ID(), code, actionLabel),
								95);
					}
				} catch (Exception ignored) {
					// Ignore if doc status changed or workflow locked; toolbar actions still remain available
				}
			}
		}

		// 2. Enabled standard toolbar actions
		if (toolbar != null) {
			for (ToolbarActionSpec spec : TOOLBAR_SPECS) {
				ToolBarButton btn = toolbar.getButton(spec.buttonName());
				if (btn == null || !btn.isVisible() || btn.isDisabled()) {
					continue;
				}
				String label = Msg.getMsg(context.getCtx(), spec.msgKey());
				if (Util.isEmpty(label, true) || spec.msgKey().equals(label)) {
					label = spec.buttonName();
				}
				label = Util.cleanAmp(label);
				addIfMatches(candidates, query, zeroQuery,
						"ctx:toolbar:" + spec.buttonName(),
						label,
						context.getActiveWindowName(),
						null,
						Icon.getIconSclass(spec.iconName()),
						spec.shortcut(),
						new CommandAction.ContextualToolbarAction(context.getActiveWindowNo(), spec.buttonName()),
						spec.basePriority());
			}
		}

		// 3. Enabled tab toolbar process buttons
		if (tabpanel instanceof ADTabpanel adTabpanel && gridTab != null) {
			for (ToolbarProcessButton tpb : adTabpanel.getToolbarProcessButtons()) {
				if (tpb.getButton() == null || !tpb.getButton().isVisible() || tpb.getButton().isDisabled()) {
					continue;
				}
				String label = tpb.getButton().getLabel();
				if (Util.isEmpty(label, true)) {
					continue;
				}
				addIfMatches(candidates, query, zeroQuery,
						"ctx:proc:" + tpb.getProcess_ID(),
						label,
						tpb.getButton().getTooltiptext(),
						CommandPaletteMessages.get(context.getCtx(), "Process", "Process"),
						Icon.getIconSclass(Icon.PROCESS),
						null,
						new CommandAction.ContextualProcessAction(context.getActiveWindowNo(),
								gridTab.getAD_Tab_ID(), tpb.getProcess_ID(), tpb.getColumnName()),
						84);
			}
		}

		// 4. Saved user queries (AD_UserQuery) for the active tab — applied in place without opening a new tab
		if (gridTab != null && gridTab.getAD_Tab_ID() > 0) {
			MUserQuery[] userQueries = MUserQuery.get(context.getCtx(), gridTab.getAD_Tab_ID());
			if (userQueries != null) {
				final int windowNo = context.getActiveWindowNo();
				for (MUserQuery uq : userQueries) {
					if (uq == null || !uq.isActive() || Util.isEmpty(uq.getName(), true)) {
						continue;
					}
					final int userQueryId = uq.getAD_UserQuery_ID();
					addIfMatches(candidates, query, zeroQuery,
							"ctx:uq:" + userQueryId,
							uq.getName(),
							!Util.isEmpty(uq.getDescription(), true) ? uq.getDescription() : context.getActiveWindowName(),
							CommandPaletteMessages.get(context.getCtx(), "SavedView", "Saved View"),
							"z-icon-filter",
							null,
							new CommandAction.CustomAction(() -> {
								ADWindow w = ADWindow.get(windowNo);
								if (w != null && w.getADWindowContent() != null) {
									w.getADWindowContent().applyUserQuery(userQueryId);
								}
							}),
							79);
				}
			}
		}

		candidates.sort((a, b) -> Integer.compare(b.getScore(), a.getScore()));
		if (zeroQuery && (context.getScope() == CommandScope.ALL || context.getScope() == CommandScope.ACTIONS)
				&& candidates.size() > ZERO_QUERY_LIMIT) {
			return candidates.subList(0, ZERO_QUERY_LIMIT);
		}
		return candidates;
	}

	private boolean isDocActionEnabled(IProcessButton docActionBtn) {
		if (docActionBtn == null) {
			return false;
		}
		if (docActionBtn instanceof WButtonEditor be) {
			return be.getComponent() != null && be.getComponent().isVisible() && !be.getComponent().isDisabled();
		}
		if (docActionBtn instanceof ToolbarProcessButton tpb) {
			return tpb.getButton() != null && tpb.getButton().isVisible() && !tpb.getButton().isDisabled();
		}
		return true;
	}

	private void addIfMatches(List<CommandItem> out, String query, boolean zeroQuery,
			String id, String title, String subtitle, String badge, String iconSclass,
			String shortcut, CommandAction action, int basePriority) {
		if (zeroQuery) {
			out.add(CommandItem.builder(id, title, CommandCategory.CONTEXTUAL, action)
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
			out.add(CommandItem.builder(id, title, CommandCategory.CONTEXTUAL, action)
					.subtitle(subtitle)
					.badge(badge)
					.iconSclass(iconSclass)
					.shortcutHint(shortcut)
					.highlightRanges(mr.highlights())
					.score(mr.score() + basePriority)
					.build());
		}
	}
}
