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
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;

import org.adempiere.util.ServerContext;
import org.adempiere.webui.adwindow.ADWindow;
import org.adempiere.webui.adwindow.ADWindowContent;
import org.adempiere.webui.apps.DesktopRunnable;
import org.adempiere.webui.component.Label;
import org.adempiere.webui.component.ToolBarButton;
import org.adempiere.webui.desktop.FavouriteController;
import org.adempiere.webui.panel.AbstractMenuPanel;
import org.adempiere.webui.session.SessionManager;
import org.adempiere.webui.theme.ThemeManager;
import org.adempiere.webui.util.Icon;
import org.adempiere.webui.util.ServerPushTemplate;
import org.adempiere.webui.util.TreeUtils;
import org.adempiere.webui.util.ZKUpdateUtil;
import org.compiere.Adempiere;
import org.compiere.model.GridTab;
import org.compiere.model.GridWindow;
import org.compiere.model.MMenu;
import org.compiere.model.MTreeNode;
import org.compiere.util.CLogger;
import org.compiere.util.Env;
import org.compiere.util.Util;
import org.idempiere.ui.command.CatalogEntry;
import org.idempiere.ui.command.CommandAction;
import org.idempiere.ui.command.CommandCategory;
import org.idempiere.ui.command.CommandContext;
import org.idempiere.ui.command.CommandFuzzyMatcher;
import org.idempiere.ui.command.CommandItem;
import org.idempiere.ui.command.CommandItem.HighlightRange;
import org.idempiere.ui.command.CommandRegistry;
import org.idempiere.ui.command.CommandScope;
import org.idempiere.ui.command.IAICommandProvider;
import org.idempiere.ui.command.ICommandProvider;
import org.zkoss.zhtml.Style;
import org.zkoss.zk.ui.Component;
import org.zkoss.zk.ui.Desktop;
import org.zkoss.zk.ui.Executions;
import org.zkoss.zk.ui.Page;
import org.zkoss.zk.ui.event.Event;
import org.zkoss.zk.ui.event.EventListener;
import org.zkoss.zk.ui.event.Events;
import org.zkoss.zk.ui.event.InputEvent;
import org.zkoss.zk.ui.util.Clients;
import org.zkoss.zul.Button;
import org.zkoss.zul.DefaultTreeNode;
import org.zkoss.zul.Div;
import org.zkoss.zul.Html;
import org.zkoss.zul.Image;
import org.zkoss.zul.Span;
import org.zkoss.zul.Textbox;
import org.zkoss.zul.Tree;
import org.zkoss.zul.Treechildren;
import org.zkoss.zul.Treeitem;

/**
 * Centered Unified Command Palette dialog ({@code Ctrl/Cmd + K} and {@code Alt + G}).
 * Implements a two-tier pipeline: instant deterministic Tier 1 providers followed by
 * debounced async record providers and optional Tier 2 {@link IAICommandProvider} resolvers.
 */
public class CommandPaletteDialog extends Div implements EventListener<Event> {

	private static final long serialVersionUID = 7419283746501928374L;
	private static final CLogger log = CLogger.getCLogger(CommandPaletteDialog.class);

	private static final long ASYNC_TIER1_DEBOUNCE_MS = 200L;
	private static final long ASYNC_AI_DEBOUNCE_MS = 350L;
	private static final int AI_AUTO_FALLBACK_SCORE_THRESHOLD = CommandFuzzyMatcher.SCORE_SUBSTRING;
	private static final int CONTEXTUAL_ZERO_QUERY_LIMIT = 10;
	private static final int RELATED_ZERO_QUERY_LIMIT = 8;
	private static final String EXPAND_ID_PREFIX = "cmd:expand:";

	private static final String Z_ICON_STAR = "z-icon-star";
	private static final String Z_ICON_STAR_O = "z-icon-star-o";

	private final Tree menuTree;
	private final AtomicLong searchGeneration = new AtomicLong(0);

	private Div card;
	private Textbox inputBox;
	private Span spinner;
	private ToolBarButton clearBtn;
	private Div scopeBar;
	private final Map<CommandScope, Button> scopeButtons = new EnumMap<>(CommandScope.class);
	private Div resultsBody;
	private Label liveRegion;
	private Label footerHint;

	private boolean open;
	private boolean hasAIProviders;
	private CommandScope selectedScope = CommandScope.ALL;
	private CommandScope effectiveScope = CommandScope.ALL;
	private String lastRawInput = "";
	private CommandContext lastContext;

	private final List<CommandItem> syncItems = new ArrayList<>();
	private final List<CommandItem> asyncTier1Items = new ArrayList<>();
	private final List<CommandItem> aiItems = new ArrayList<>();
	private final List<CommandItem> renderedItems = new ArrayList<>();
	private final List<Div> renderedRows = new ArrayList<>();
	private final Set<CommandCategory> expandedCategories = EnumSet.noneOf(CommandCategory.class);
	private final Map<CommandCategory, String> firstHiddenIds = new EnumMap<>(CommandCategory.class);
	private int activeIndex = -1;

	private volatile ScheduledFuture<?> pendingTier1Future;
	private volatile ScheduledFuture<?> pendingAIFuture;
	private int activeAsyncCount;

	/**
	 * @param menuTree session's AD_Menu tree from {@code MenuTreePanel}
	 */
	public CommandPaletteDialog(Tree menuTree) {
		this.menuTree = menuTree;
		setSclass("command-palette-backdrop");
		buildUI();
	}

	private void buildUI() {
		addEventListener(Events.ON_CLICK, e -> {
			if (e.getTarget() == this) {
				closePalette();
			}
		});

		card = new Div();
		card.setSclass("command-palette-dialog");
		card.setClientAttribute("role", "dialog");
		card.setClientAttribute("aria-modal", "true");
		card.setClientAttribute("aria-label", CommandPaletteMessages.get("CommandPalettePlaceholder", "Search or run a command..."));
		card.addEventListener(Events.ON_CLICK, Event::stopPropagation);
		appendChild(card);

		// Input header
		Div inputRow = new Div();
		inputRow.setSclass("command-palette-input-row");
		Span searchIcon = new Span();
		searchIcon.setSclass(Icon.getIconSclass(Icon.SEARCH) + " command-palette-search-icon");
		searchIcon.setClientAttribute("aria-hidden", "true");
		inputRow.appendChild(searchIcon);

		inputBox = new Textbox();
		inputBox.setSclass("command-palette-input");
		ZKUpdateUtil.setHflex(inputBox, "1");
		inputBox.setPlaceholder(CommandPaletteMessages.get("CommandPalettePlaceholder", "Search or run a command..."));
		inputBox.setClientAttribute("role", "combobox");
		inputBox.setClientAttribute("aria-autocomplete", "list");
		inputBox.setClientAttribute("aria-expanded", "true");
		inputBox.setClientAttribute("aria-label", CommandPaletteMessages.get("CommandPalettePlaceholder", "Search or run a command..."));
		inputBox.addEventListener(Events.ON_CHANGING, this);
		inputBox.addEventListener(Events.ON_CANCEL, e -> closePalette());
		// Intercept navigation/action keys client-side with evt.stop() so they never bubble to global Keylistener
		inputBox.setWidgetOverride("doKeyDown_",
				"function(evt){"
				+ "var c=evt.keyCode;"
				+ "if(c==38||c==40||c==13||c==9||c==27){"
				+ "evt.stop();"
				+ "if(evt.domEvent&&evt.domEvent.stopImmediatePropagation){evt.domEvent.stopImmediatePropagation();}"
				+ "if(c==9){zAu.send(new zk.Event(this,'onTabKey',{shiftKey:!!evt.shiftKey},{toServer:true}));}"
				+ "else if(c==27){zAu.send(new zk.Event(this,'onCancel',{},{toServer:true}));}"
				+ "else{zAu.send(new zk.Event(this,'onPaletteKey',{keyCode:c,shiftKey:!!evt.shiftKey},{toServer:true}));}"
				+ "return;}"
				+ "this.$doKeyDown_(evt);}");
		inputBox.addEventListener("onPaletteKey", this);
		inputBox.addEventListener("onTabKey", this);
		inputRow.appendChild(inputBox);

		spinner = new Span();
		spinner.setSclass("z-icon-spinner z-icon-spin command-palette-spinner");
		spinner.setVisible(false);
		spinner.setClientAttribute("aria-hidden", "true");
		inputRow.appendChild(spinner);

		clearBtn = new ToolBarButton();
		clearBtn.setIconSclass(Icon.getIconSclass(Icon.REMOVE));
		clearBtn.setSclass("command-palette-clear-btn");
		clearBtn.setTooltiptext(CommandPaletteMessages.get("Clear", "Clear"));
		clearBtn.setVisible(false);
		clearBtn.addEventListener(Events.ON_CLICK, e -> {
			inputBox.setValue("");
			clearBtn.setVisible(false);
			selectedScope = CommandScope.ACTIONS;
			updateScopePillStyles();
			runQuery("");
			inputBox.focus();
		});
		inputRow.appendChild(clearBtn);
		card.appendChild(inputRow);

		// Scope pill bar (AI pill rendered dynamically only when IAICommandProvider exists)
		scopeBar = new Div();
		scopeBar.setSclass("command-palette-scope-bar");
		scopeBar.setClientAttribute("role", "tablist");
		card.appendChild(scopeBar);

		// Results list
		resultsBody = new Div();
		resultsBody.setSclass("command-palette-results");
		resultsBody.setClientAttribute("role", "listbox");
		card.appendChild(resultsBody);
		inputBox.setClientAttribute("aria-controls", resultsBody.getUuid());

		// Footer
		Div footer = new Div();
		footer.setSclass("command-palette-footer");
		footerHint = new Label();
		footerHint.setSclass("command-palette-footer-hints");
		footer.appendChild(footerHint);

		liveRegion = new Label();
		liveRegion.setSclass("command-palette-sr-only");
		liveRegion.setClientAttribute("aria-live", "polite");
		liveRegion.setClientAttribute("aria-atomic", "true");
		footer.appendChild(liveRegion);
		card.appendChild(footer);
	}

	private void rebuildScopePills() {
		scopeBar.getChildren().clear();
		scopeButtons.clear();
		scopeBar.setVisible(hasAIProviders);
		if (hasAIProviders) {
			addScopePill(CommandScope.ACTIONS, CommandPaletteMessages.get("Actions", "Actions"));
			addScopePill(CommandScope.AI, CommandPaletteMessages.get("CommandPaletteAskAI", "Ask AI") + " ?");
			updateScopePillStyles();
		}
		String hints = "↑↓ Navigate · ↵ Run · ⇧↵ New"
				+ (hasAIProviders ? " · ? AI" : "")
				+ " · Esc Close";
		footerHint.setValue(hints);
	}

	private void addScopePill(CommandScope scope, String label) {
		Button btn = new Button(label);
		btn.setSclass("command-palette-scope-pill");
		btn.setClientAttribute("role", "tab");
		btn.addEventListener(Events.ON_CLICK, e -> {
			selectedScope = scope;
			String val = inputBox.getValue() != null ? inputBox.getValue() : "";
			// Strip conflicting leading prefix when switching pills manually
			if (val.startsWith(">") || val.startsWith("?")) {
				val = val.substring(1).trim();
				inputBox.setValue(val);
			}
			updateScopePillStyles();
			runQuery(val);
			inputBox.focus();
		});
		scopeButtons.put(scope, btn);
		scopeBar.appendChild(btn);
	}

	private void updateScopePillStyles() {
		CommandScope active = effectiveScope != null ? effectiveScope : selectedScope;
		for (Map.Entry<CommandScope, Button> entry : scopeButtons.entrySet()) {
			Button btn = entry.getValue();
			boolean isActive = entry.getKey() == active;
			if (isActive) {
				btn.setSclass("command-palette-scope-pill active");
				btn.setClientAttribute("aria-selected", "true");
			} else {
				btn.setSclass("command-palette-scope-pill");
				btn.setClientAttribute("aria-selected", "false");
			}
		}
	}

	/**
	 * Open the Command Palette dialog on the given page, saving the currently focused DOM element.
	 */
	public void openPalette(Page page) {
		if (page == null) {
			return;
		}
		// Remember previous active DOM element so closePalette() restores focus for keyboard/a11y users
		Clients.evalJavaScript("window.__idempiereCmdPrevFocus=document.activeElement;");

		hasAIProviders = CommandRegistry.hasAIProviders();
		rebuildScopePills();
		selectedScope = CommandScope.ACTIONS;
		effectiveScope = CommandScope.ACTIONS;
		expandedCategories.clear();

		if (getPage() != page) {
			setPage(page);
		}
		open = true;
		setVisible(true);
		inputBox.setValue("");
		clearBtn.setVisible(false);
		inputBox.setClientAttribute("aria-controls", resultsBody.getUuid());
		runQuery("");
		inputBox.focus();
	}

	/**
	 * @return true if the palette is currently open
	 */
	public boolean isOpen() {
		return open && getPage() != null && isVisible();
	}

	/**
	 * Close the Command Palette dialog, cancel in-flight tasks, and restore previous focus.
	 */
	public void closePalette() {
		open = false;
		cancelPendingTasks();
		setVisible(false);
		Clients.evalJavaScript(
				"(function(){var p=window.__idempiereCmdPrevFocus;window.__idempiereCmdPrevFocus=null;"
				+ "if(p&&typeof p.focus==='function'&&document.contains(p)){try{p.focus();}catch(e){}}})();");
	}

	private void cancelPendingTasks() {
		searchGeneration.incrementAndGet();
		ScheduledFuture<?> t1 = pendingTier1Future;
		if (t1 != null) {
			t1.cancel(false);
			pendingTier1Future = null;
		}
		ScheduledFuture<?> ai = pendingAIFuture;
		if (ai != null) {
			ai.cancel(false);
			pendingAIFuture = null;
		}
		activeAsyncCount = 0;
		spinner.setVisible(false);
	}

	@Override
	public void onEvent(Event event) throws Exception {
		if (Events.ON_CHANGING.equals(event.getName())) {
			String value = event instanceof InputEvent ie ? ie.getValue() : inputBox.getValue();
			if (value == null) {
				value = "";
			}
			clearBtn.setVisible(!value.isEmpty());
			runQuery(value);
		} else if ("onPaletteKey".equals(event.getName())) {
			if (event.getData() instanceof Map<?, ?> data) {
				Object codeObj = data.get("keyCode");
				int keyCode = codeObj instanceof Number n ? n.intValue() : 0;
				boolean shiftKey = Boolean.TRUE.equals(data.get("shiftKey"));
				if (keyCode == 40) { // ArrowDown
					moveSelection(1);
				} else if (keyCode == 38) { // ArrowUp
					moveSelection(-1);
				} else if (keyCode == 13) { // Enter
					executeSelected(shiftKey);
				}
			}
		} else if ("onTabKey".equals(event.getName())) {
			handleTabKey(event);
		}
	}

	private void handleTabKey(Event event) {
		String val = inputBox.getValue() != null ? inputBox.getValue().trim() : "";
		if (hasAIProviders && !val.isEmpty() && effectiveScope != CommandScope.AI) {
			triggerAIExplicit(val);
			return;
		}
		boolean reverse = false;
		if (event.getData() instanceof Map<?, ?> map && Boolean.TRUE.equals(map.get("shiftKey"))) {
			reverse = true;
		}
		List<CommandScope> order = new ArrayList<>(scopeButtons.keySet());
		if (order.isEmpty()) {
			return;
		}
		int idx = order.indexOf(selectedScope);
		int next = reverse ? (idx - 1 + order.size()) % order.size() : (idx + 1) % order.size();
		selectedScope = order.get(next);
		updateScopePillStyles();
		runQuery(val);
	}

	private void runQuery(String rawInput) {
		cancelPendingTasks();
		lastRawInput = rawInput != null ? rawInput : "";

		CommandScope scope = selectedScope;
		String cleanQuery = lastRawInput.trim();
		if (lastRawInput.startsWith(">")) {
			scope = CommandScope.ACTIONS;
			cleanQuery = lastRawInput.substring(1).trim();
		} else if (hasAIProviders && lastRawInput.startsWith("?")) {
			scope = CommandScope.AI;
			cleanQuery = lastRawInput.substring(1).trim();
		}
		effectiveScope = scope;
		updateScopePillStyles();

		final long gen = searchGeneration.get();
		final CommandContext context = buildContext(lastRawInput, cleanQuery, scope, gen);
		lastContext = context;

		syncItems.clear();
		asyncTier1Items.clear();
		aiItems.clear();

		List<ICommandProvider> allProviders = CommandRegistry.getProviders();
		List<ICommandProvider> asyncProviders = new ArrayList<>();

		// Tier 1 Sync (instant < 50ms)
		for (ICommandProvider provider : allProviders) {
			if (!provider.supportsScope(scope)) {
				continue;
			}
			if (provider.isAsync()) {
				asyncProviders.add(provider);
				continue;
			}
			try {
				List<CommandItem> items = provider.search(context);
				if (items != null && !items.isEmpty()) {
					syncItems.addAll(items);
				}
			} catch (Exception e) {
				log.log(Level.WARNING, "Command provider failed: " + provider.getId(), e);
			}
		}

		renderMergedResults();

		// Tier 1 Async (debounced record search)
		boolean shouldRunAsyncTier1 = !asyncProviders.isEmpty() && scope != CommandScope.AI && (
				scope == CommandScope.RECORDS
				|| cleanQuery.length() >= 2
				|| CommandFuzzyMatcher.parseVerbQuery(cleanQuery, context.getCtx()).verbType() == CommandFuzzyMatcher.VerbType.FIND);

		if (shouldRunAsyncTier1) {
			long delay = (scope == CommandScope.RECORDS && (cleanQuery.equals("/") || !cleanQuery.contains(" ")))
					? 30L
					: ASYNC_TIER1_DEBOUNCE_MS;
			scheduleAsyncTier1(asyncProviders, context, gen, delay);
		}

		// Tier 2 AI (hidden if no provider registered)
		if (hasAIProviders && !cleanQuery.isEmpty()) {
			if (scope == CommandScope.AI) {
				String aiQuery = cleanQuery.startsWith("?") ? cleanQuery.substring(1).trim() : cleanQuery;
				if (!aiQuery.isEmpty()) {
					CommandContext aiCtx = buildContext(lastRawInput, aiQuery, CommandScope.AI, gen);
					scheduleAsyncAI(aiCtx, gen, 150L);
				}
			} else if (scope == CommandScope.ACTIONS && isMultiWordQuery(cleanQuery) && topTier1Score() < AI_AUTO_FALLBACK_SCORE_THRESHOLD) {
				CommandContext aiCtx = buildContext(lastRawInput, cleanQuery, CommandScope.AI, gen);
				scheduleAsyncAI(aiCtx, gen, ASYNC_AI_DEBOUNCE_MS);
			}
		}
	}

	private void triggerAIExplicit(String query) {
		String aiQuery = query.startsWith("?") ? query.substring(1).trim() : query;
		if (aiQuery.isEmpty()) {
			return;
		}
		long gen = searchGeneration.get();
		CommandContext aiCtx = buildContext(query, aiQuery, CommandScope.AI, gen);
		scheduleAsyncAI(aiCtx, gen, 0L);
	}

	private void scheduleAsyncTier1(List<ICommandProvider> providers, CommandContext baseCtx, long gen, long delayMs) {
		final Desktop desktop = getDesktop();
		if (desktop == null) {
			return;
		}
		final Properties ctxSnapshot = snapshotCtx(Env.getCtx());
		activeAsyncCount++;
		spinner.setVisible(true);

		pendingTier1Future = Adempiere.getThreadPoolExecutor().schedule(new DesktopRunnable(() -> {
			if (gen != searchGeneration.get() || !open) {
				return;
			}
			List<CommandItem> collected = new ArrayList<>();
			ServerContext.setCurrentInstance(ctxSnapshot);
			try {
				CommandContext bgCtx = cloneContextWithCtx(baseCtx, ctxSnapshot, gen);
				for (ICommandProvider provider : providers) {
					if (bgCtx.isCancelled()) {
						return;
					}
					try {
						List<CommandItem> res = provider.search(bgCtx);
						if (res != null && !res.isEmpty()) {
							collected.addAll(res);
						}
					} catch (Exception e) {
						log.log(Level.WARNING, "Async command provider failed: " + provider.getId(), e);
					}
				}
			} finally {
				ServerContext.dispose();
			}

			if (gen != searchGeneration.get() || !open) {
				return;
			}
			ServerPushTemplate push = new ServerPushTemplate(desktop);
			push.executeAsync(() -> {
				if (gen != searchGeneration.get() || !open) {
					return;
				}
				activeAsyncCount = Math.max(0, activeAsyncCount - 1);
				spinner.setVisible(activeAsyncCount > 0);
				asyncTier1Items.clear();
				asyncTier1Items.addAll(collected);
				renderMergedResults();
			});
		}, desktop), delayMs, TimeUnit.MILLISECONDS);
	}

	private void scheduleAsyncAI(CommandContext baseCtx, long gen, long delayMs) {
		final Desktop desktop = getDesktop();
		if (desktop == null) {
			return;
		}
		final Properties ctxSnapshot = snapshotCtx(Env.getCtx());
		activeAsyncCount++;
		spinner.setVisible(true);

		pendingAIFuture = Adempiere.getThreadPoolExecutor().schedule(new DesktopRunnable(() -> {
			if (gen != searchGeneration.get() || !open) {
				return;
			}
			List<CommandItem> collected = new ArrayList<>();
			ServerContext.setCurrentInstance(ctxSnapshot);
			try {
				CommandContext bgCtx = cloneContextWithCtx(baseCtx, ctxSnapshot, gen);
				for (IAICommandProvider provider : CommandRegistry.getAIProviders()) {
					if (bgCtx.isCancelled()) {
						return;
					}
					if (!provider.isAvailable(bgCtx)) {
						continue;
					}
					try {
						List<CommandItem> res = provider.resolve(bgCtx);
						if (res != null && !res.isEmpty()) {
							collected.addAll(res);
						}
					} catch (Exception e) {
						log.log(Level.WARNING, "AI command provider failed: " + provider.getId(), e);
					}
				}
			} finally {
				ServerContext.dispose();
			}

			if (gen != searchGeneration.get() || !open) {
				return;
			}
			ServerPushTemplate push = new ServerPushTemplate(desktop);
			push.executeAsync(() -> {
				if (gen != searchGeneration.get() || !open) {
					return;
				}
				activeAsyncCount = Math.max(0, activeAsyncCount - 1);
				spinner.setVisible(activeAsyncCount > 0);
				aiItems.clear();
				aiItems.addAll(collected);
				renderMergedResults();
			});
		}, desktop), delayMs, TimeUnit.MILLISECONDS);
	}

	private Properties snapshotCtx(Properties source) {
		Properties copy = new Properties();
		copy.putAll(source);
		return copy;
	}

	private CommandContext cloneContextWithCtx(CommandContext src, Properties ctxCopy, long gen) {
		CommandContext.Builder b = CommandContext.builder(ctxCopy)
				.rawQuery(src.getRawQuery())
				.query(src.getQuery())
				.scope(src.getScope())
				.activeWindow(src.getActiveWindowNo(), src.getActiveWindowId(), src.getActiveWindowName(),
						src.getActiveTabId(), src.getActiveTableId(), src.getActiveRecordId(),
						src.getActiveRecordSummary(), src.getFirstTabTableId(), src.getFirstTabTableName())
				.catalogSupplier(src::getCatalog)
				.cancelled(() -> gen != searchGeneration.get() || !open);
		for (Map.Entry<String, Object> e : src.getAttributes().entrySet()) {
			b.attribute(e.getKey(), e.getValue());
		}
		return b.build();
	}

	private CommandContext buildContext(String rawQuery, String query, CommandScope scope, long gen) {
		int windowNo = -1;
		int windowId = 0;
		String windowName = null;
		int tabId = 0;
		int tableId = 0;
		int recordId = 0;
		String recordSummary = null;
		int firstTabTableId = 0;
		String firstTabTableName = null;
		ADWindow activeAdWindow = null;

		Component activeComp = SessionManager.getAppDesktop() != null
				? SessionManager.getAppDesktop().getActiveWindow()
				: null;
		if (activeComp != null) {
			activeAdWindow = ADWindow.findADWindow(activeComp);
		}
		if (activeAdWindow != null && activeAdWindow.getADWindowContent() != null) {
			ADWindowContent content = activeAdWindow.getADWindowContent();
			windowNo = content.getWindowNo();
			windowId = activeAdWindow.getAD_Window_ID();
			windowName = activeAdWindow.getTitle();
			GridTab activeTab = content.getActiveGridTab();
			if (activeTab != null) {
				tabId = activeTab.getAD_Tab_ID();
				tableId = activeTab.getAD_Table_ID();
				recordId = activeTab.getRecord_ID();
				Object docNo = activeTab.getValue("DocumentNo");
				Object name = activeTab.getValue("Name");
				if (docNo != null) {
					recordSummary = docNo.toString();
				} else if (name != null) {
					recordSummary = name.toString();
				}
			}
			GridWindow gw = content.getGridWindow();
			if (gw != null && gw.getTabCount() > 0) {
				GridTab firstTab = gw.getTab(0);
				if (firstTab != null) {
					firstTabTableId = firstTab.getAD_Table_ID();
					firstTabTableName = firstTab.getTableName();
				}
			}
		}

		return CommandContext.builder(Env.getCtx())
				.rawQuery(rawQuery)
				.query(query)
				.scope(scope)
				.activeWindow(windowNo, windowId, windowName, tabId, tableId, recordId, recordSummary,
						firstTabTableId, firstTabTableName)
				.catalogSupplier(this::buildRoleCatalog)
				.cancelled(() -> gen != searchGeneration.get() || !open)
				.attribute(CommandPaletteMessages.ATTR_MENU_TREE, menuTree)
				.attribute(CommandPaletteMessages.ATTR_ACTIVE_AD_WINDOW, activeAdWindow)
				.build();
	}

	/**
	 * Build a role-filtered AD catalog from the session's menu tree for AI grounding.
	 */
	private List<CatalogEntry> buildRoleCatalog() {
		if (menuTree == null) {
			return List.of();
		}
		List<CatalogEntry> entries = new ArrayList<>();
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
					MMenu menu = MMenu.get(menuId);
					if (menu != null) {
						entries.add(toCatalogEntry(menu, (String) treeItem.getAttribute(AbstractMenuPanel.MENU_TYPE_ATTRIBUTE)));
					}
				} catch (NumberFormatException ignored) {
				}
			});
		} else {
			TreeUtils.traverse(menuTree.getModel(), (DefaultTreeNode<?> treeNode) -> {
				if (treeNode.getData() instanceof MTreeNode mNode && mNode.isLeaf()) {
					MMenu menu = MMenu.get(mNode.getNode_ID());
					if (menu != null) {
						entries.add(toCatalogEntry(menu, mNode.getImageIndiactor()));
					}
				}
			});
		}
		return entries;
	}

	private CatalogEntry toCatalogEntry(MMenu menu, String type) {
		int targetId = switch (menu.getAction() != null ? menu.getAction() : "") {
		case MMenu.ACTION_Window -> menu.getAD_Window_ID();
		case MMenu.ACTION_Process, MMenu.ACTION_Report -> menu.getAD_Process_ID();
		case MMenu.ACTION_Form -> menu.getAD_Form_ID();
		case MMenu.ACTION_Info -> menu.getAD_InfoWindow_ID();
		case MMenu.ACTION_WorkFlow -> menu.getAD_Workflow_ID();
		default -> 0;
		};
		return new CatalogEntry(
				type != null ? type : menu.getAction(),
				menu.getAD_Menu_ID(),
				targetId,
				menu.get_Translation(MMenu.COLUMNNAME_Name),
				menu.get_Translation(MMenu.COLUMNNAME_Description),
				menu.getAction());
	}

	private boolean isFolder(Treeitem treeItem) {
		for (Component c : treeItem.getChildren()) {
			if (c instanceof Treechildren tc && !tc.getChildren().isEmpty()) {
				return true;
			}
		}
		return false;
	}

	private int topTier1Score() {
		int best = 0;
		for (CommandItem item : syncItems) {
			if (item.getScore() > best) {
				best = item.getScore();
			}
		}
		for (CommandItem item : asyncTier1Items) {
			if (item.getScore() > best) {
				best = item.getScore();
			}
		}
		return best;
	}

	private boolean isMultiWordQuery(String query) {
		return query != null && query.trim().contains(" ");
	}

	private void renderMergedResults() {
		String previousActiveId = (activeIndex >= 0 && activeIndex < renderedItems.size())
				? renderedItems.get(activeIndex).getId()
				: null;

		resultsBody.getChildren().clear();
		renderedItems.clear();
		renderedRows.clear();
		firstHiddenIds.clear();
		activeIndex = -1;

		Map<CommandCategory, List<CommandItem>> grouped = new EnumMap<>(CommandCategory.class);
		for (CommandCategory cat : CommandCategory.values()) {
			grouped.put(cat, new ArrayList<>());
		}
		for (CommandItem item : syncItems) {
			grouped.get(item.getCategory()).add(item);
		}
		for (CommandItem item : asyncTier1Items) {
			grouped.get(item.getCategory()).add(item);
		}
		for (CommandItem item : aiItems) {
			grouped.get(item.getCategory()).add(item);
		}

		// Sort items within each group by score descending
		for (List<CommandItem> group : grouped.values()) {
			group.sort((a, b) -> Integer.compare(b.getScore(), a.getScore()));
		}

		String activeWindowName = lastContext != null ? lastContext.getActiveWindowName() : null;
		boolean zeroQuery = lastContext != null && Util.isEmpty(lastContext.getQuery(), true);
		int newActiveIndex = -1;

		for (CommandCategory cat : CommandCategory.values()) {
			List<CommandItem> group = grouped.get(cat);
			if (group.isEmpty()) {
				continue;
			}
			String headerLabel = CommandPaletteMessages.get(cat.getMessageKey(), cat.getDefaultLabel());
			if (cat == CommandCategory.RELATED && !Util.isEmpty(activeWindowName, true)) {
				headerLabel = headerLabel + " — " + activeWindowName;
			}

			int zeroLimit = zeroQuery ? zeroQueryLimitForCategory(cat) : 0;
			boolean collapsible = zeroLimit > 0 && group.size() > zeroLimit;
			boolean expanded = !collapsible || expandedCategories.contains(cat);
			List<CommandItem> visibleGroup = expanded ? group : group.subList(0, zeroLimit);

			Div header = new Div();
			header.setSclass("command-palette-group-header");
			header.setClientAttribute("role", "presentation");
			header.appendChild(new Label(headerLabel));
			resultsBody.appendChild(header);

			for (CommandItem item : visibleGroup) {
				int rowIdx = renderedItems.size();
				Div row = createResultRow(item, rowIdx);
				renderedItems.add(item);
				renderedRows.add(row);
				resultsBody.appendChild(row);
				if (previousActiveId != null && previousActiveId.equals(item.getId())) {
					newActiveIndex = rowIdx;
				}
			}

			if (collapsible && !expanded) {
				int hiddenCount = group.size() - zeroLimit;
				firstHiddenIds.put(cat, group.get(zeroLimit).getId());
				String moreLabel = hiddenCount + " " + CommandPaletteMessages.get("More", "more").toLowerCase() + "...";
				CommandItem moreItem = CommandItem.builder(
								EXPAND_ID_PREFIX + cat.name(),
								moreLabel,
								cat,
								new CommandAction.CustomAction(() -> { }))
						.iconSclass("z-icon-ellipsis-h")
						.score(-1)
						.build();
				int rowIdx = renderedItems.size();
				Div moreRow = createResultRow(moreItem, rowIdx);
				moreRow.addSclass("command-palette-more-row");
				renderedItems.add(moreItem);
				renderedRows.add(moreRow);
				resultsBody.appendChild(moreRow);
				if (previousActiveId != null && previousActiveId.equals(moreItem.getId())) {
					newActiveIndex = rowIdx;
				}
			}
		}

		if (renderedItems.isEmpty()) {
			renderEmptyState();
		} else {
			setActiveIndex(newActiveIndex >= 0 ? newActiveIndex : 0, false);
		}

		String status = renderedItems.isEmpty()
				? CommandPaletteMessages.get("CommandPaletteNoResults", "No matching commands or records")
				: renderedItems.size() + " results available" + (activeAsyncCount > 0 ? ", loading more..." : "");
		liveRegion.setValue(status);
	}

	private int zeroQueryLimitForCategory(CommandCategory cat) {
		if (cat == CommandCategory.CONTEXTUAL) {
			return CONTEXTUAL_ZERO_QUERY_LIMIT;
		}
		if (cat == CommandCategory.RELATED) {
			return RELATED_ZERO_QUERY_LIMIT;
		}
		return 0;
	}

	private void renderEmptyState() {
		Div empty = new Div();
		empty.setSclass("command-palette-empty");
		if (activeAsyncCount > 0) {
			empty.appendChild(new Label(CommandPaletteMessages.get("Processing", "Searching...")));
		} else {
			empty.appendChild(new Label(CommandPaletteMessages.get("CommandPaletteNoResults", "No matching commands or records")));
			String q = inputBox.getValue() != null ? inputBox.getValue().trim() : "";
			if (hasAIProviders && !q.isEmpty()) {
				Button askBtn = new Button(CommandPaletteMessages.get("CommandPaletteAskAI", "Ask AI") + ": \"" + q + "\"");
				askBtn.setSclass("command-palette-ask-ai-btn");
				askBtn.setIconSclass("z-icon-magic");
				askBtn.addEventListener(Events.ON_CLICK, e -> triggerAIExplicit(q));
				empty.appendChild(askBtn);
			}
		}
		resultsBody.appendChild(empty);
	}

	private Div createResultRow(CommandItem item, int index) {
		Div row = new Div();
		row.setSclass(item.getAction() instanceof CommandAction.InlineAnswer
				? "command-palette-item command-palette-answer-card"
				: "command-palette-item");
		row.setClientAttribute("role", "option");
		row.setClientAttribute("aria-selected", "false");
		row.addEventListener(Events.ON_CLICK, e -> {
			setActiveIndex(index, false);
			executeItem(item, false);
		});

		Div mainLine = new Div();
		mainLine.setSclass("command-palette-item-main");

		// Icon
		if (!Util.isEmpty(item.getIconSclass(), true)) {
			Span icon = new Span();
			icon.setSclass(item.getIconSclass() + " command-palette-item-icon");
			icon.setClientAttribute("aria-hidden", "true");
			mainLine.appendChild(icon);
		} else if (!Util.isEmpty(item.getImageUrl(), true)) {
			Image img = new Image(item.getImageUrl());
			img.setSclass("command-palette-item-img");
			mainLine.appendChild(img);
		}

		// Text block
		Div textBlock = new Div();
		textBlock.setSclass("command-palette-item-text");
		Div titleLine = buildHighlightedTitle(item.getTitle(), item.getHighlightRanges());
		textBlock.appendChild(titleLine);

		if (!Util.isEmpty(item.getSubtitle(), true)) {
			Label sub = new Label(item.getSubtitle());
			sub.setSclass("command-palette-item-subtitle");
			textBlock.appendChild(sub);
		}
		mainLine.appendChild(textBlock);

		// Meta / inline actions
		Div rightBlock = new Div();
		rightBlock.setSclass("command-palette-item-actions");

		if (!Util.isEmpty(item.getBadge(), true)) {
			Label badge = new Label(item.getBadge());
			badge.setSclass("command-palette-item-badge");
			rightBlock.appendChild(badge);
		}
		if (!Util.isEmpty(item.getShortcutHint(), true)) {
			Span kbd = new Span();
			kbd.setSclass("command-palette-item-kbd");
			kbd.appendChild(new Label(item.getShortcutHint()));
			rightBlock.appendChild(kbd);
		}
		if (item.getSecondaryAction() != null) {
			ToolBarButton newBtn = new ToolBarButton();
			if (ThemeManager.isUseFontIconForImage()) {
				newBtn.setIconSclass(Icon.getIconSclass(Icon.NEW));
			} else {
				newBtn.setImage(ThemeManager.getThemeResource("images/New16.png"));
			}
			newBtn.setSclass("command-palette-inline-btn");
			newBtn.setTooltiptext(!Util.isEmpty(item.getSecondaryActionTooltip(), true)
					? item.getSecondaryActionTooltip()
					: CommandPaletteMessages.get("New", "New") + " (Shift+Enter)");
			newBtn.addEventListener(Events.ON_CLICK, e -> {
				e.stopPropagation();
				executeItem(item, true);
			});
			rightBlock.appendChild(newBtn);
		}
		if (item.isFavoriteSupported() && item.getMenuNodeId() > 0) {
			FavouriteController favController = FavouriteController.getInstance(Executions.getCurrent().getSession());
			boolean isFav = favController.hasNode(item.getMenuNodeId());
			ToolBarButton starBtn = new ToolBarButton();
			starBtn.setIconSclass(isFav ? Z_ICON_STAR : Z_ICON_STAR_O);
			starBtn.setSclass("command-palette-inline-btn command-palette-star-btn");
			starBtn.setTooltiptext(isFav
					? CommandPaletteMessages.get("RemoveFromFavourites", "Remove from Favourites")
					: CommandPaletteMessages.get("AddToFavourites", "Add to Favourites"));
			starBtn.addEventListener(Events.ON_CLICK, e -> {
				e.stopPropagation();
				toggleFavorite(item.getMenuNodeId(), starBtn);
			});
			rightBlock.appendChild(starBtn);
		}
		mainLine.appendChild(rightBlock);
		row.appendChild(mainLine);

		// Optional rich preview (AD_Message / Markdown configured search definition or AI inline answer)
		if (item.getAction() instanceof CommandAction.InlineAnswer answer && !Util.isEmpty(answer.bodyText(), true)) {
			Label body = new Label(answer.bodyText());
			body.setSclass("command-palette-answer-body");
			row.appendChild(body);
		} else if (!Util.isEmpty(item.getRichHtmlContent(), true)) {
			Div preview = new Div();
			preview.setSclass("command-palette-item-preview");
			if (!Util.isEmpty(item.getScopedCss(), true)) {
				Style style = new Style();
				style.setContent("@scope {\n" + item.getScopedCss() + "\n}\n");
				preview.appendChild(style);
			}
			Html html = new Html(item.getRichHtmlContent());
			preview.appendChild(html);
			row.appendChild(preview);
		}

		return row;
	}

	private Div buildHighlightedTitle(String title, List<HighlightRange> ranges) {
		Div line = new Div();
		line.setSclass("command-palette-item-title");
		if (title == null || title.isEmpty()) {
			return line;
		}
		if (ranges == null || ranges.isEmpty()) {
			line.appendChild(new Label(title));
			return line;
		}
		int pos = 0;
		for (HighlightRange r : ranges) {
			int start = Math.max(pos, Math.min(title.length(), r.start()));
			int end = Math.max(start, Math.min(title.length(), r.end()));
			if (start > pos) {
				line.appendChild(new Label(title.substring(pos, start)));
			}
			if (end > start) {
				Label hl = new Label(title.substring(start, end));
				hl.setSclass("highlight");
				line.appendChild(hl);
			}
			pos = end;
		}
		if (pos < title.length()) {
			line.appendChild(new Label(title.substring(pos)));
		}
		return line;
	}

	private void expandCategory(CommandCategory cat) {
		String focusId = firstHiddenIds.get(cat);
		expandedCategories.add(cat);
		renderMergedResults();
		if (focusId != null) {
			for (int i = 0; i < renderedItems.size(); i++) {
				if (focusId.equals(renderedItems.get(i).getId())) {
					setActiveIndex(i, true);
					break;
				}
			}
		}
		inputBox.focus();
	}

	private void toggleFavorite(int menuNodeId, ToolBarButton starBtn) {
		FavouriteController favController = FavouriteController.getInstance(Executions.getCurrent().getSession());
		if (favController.hasNode(menuNodeId)) {
			favController.removeNode(menuNodeId);
			starBtn.setIconSclass(Z_ICON_STAR_O);
			starBtn.setTooltiptext(CommandPaletteMessages.get("AddToFavourites", "Add to Favourites"));
		} else {
			MTreeNode node = findMenuTreeNode(menuNodeId);
			if (node != null) {
				favController.addNode(node);
				starBtn.setIconSclass(Z_ICON_STAR);
				starBtn.setTooltiptext(CommandPaletteMessages.get("RemoveFromFavourites", "Remove from Favourites"));
			}
		}
	}

	private MTreeNode findMenuTreeNode(int nodeId) {
		if (menuTree == null) {
			return null;
		}
		MTreeNode[] found = new MTreeNode[1];
		if (menuTree.getModel() == null) {
			TreeUtils.traverse(menuTree, treeItem -> {
				if (found[0] != null) {
					return;
				}
				Object attr = treeItem.getAttribute("MTreeNode");
				if (attr instanceof MTreeNode mNode && mNode.getNode_ID() == nodeId) {
					found[0] = mNode;
				}
			});
		} else {
			TreeUtils.traverse(menuTree.getModel(), (DefaultTreeNode<?> treeNode) -> {
				if (found[0] != null) {
					return;
				}
				if (treeNode.getData() instanceof MTreeNode mNode && mNode.getNode_ID() == nodeId) {
					found[0] = mNode;
				}
			});
		}
		return found[0];
	}

	private void moveSelection(int delta) {
		if (renderedRows.isEmpty()) {
			return;
		}
		int next;
		if (activeIndex < 0) {
			next = delta > 0 ? 0 : renderedRows.size() - 1;
		} else {
			next = (activeIndex + delta + renderedRows.size()) % renderedRows.size();
		}
		setActiveIndex(next, true);
	}

	private void setActiveIndex(int index, boolean scrollIntoView) {
		if (activeIndex >= 0 && activeIndex < renderedRows.size()) {
			Div prev = renderedRows.get(activeIndex);
			prev.removeSclass("active");
			prev.setClientAttribute("aria-selected", "false");
		}
		activeIndex = index;
		if (activeIndex >= 0 && activeIndex < renderedRows.size()) {
			Div curr = renderedRows.get(activeIndex);
			curr.addSclass("active");
			curr.setClientAttribute("aria-selected", "true");
			inputBox.setClientAttribute("aria-activedescendant", curr.getUuid());
			String scrollJs = "";
			if (scrollIntoView) {
				if (index == 0) {
					scrollJs = "var list=jq('#" + resultsBody.getUuid() + "')[0];if(list){list.scrollTop=0;}";
				} else {
					scrollJs = "var row=jq('#" + curr.getUuid() + "')[0];if(row&&row.scrollIntoView){row.scrollIntoView({block:'nearest'});}";
				}
			}
			Clients.evalJavaScript("(function(){var el=jq('#" + inputBox.getUuid()
					+ "')[0];if(el){el.setAttribute('aria-activedescendant','" + curr.getUuid() + "');}"
					+ scrollJs + "})();");
		} else {
			inputBox.setClientAttribute("aria-activedescendant", null);
		}
	}

	private void executeSelected(boolean secondary) {
		if (activeIndex >= 0 && activeIndex < renderedItems.size()) {
			executeItem(renderedItems.get(activeIndex), secondary);
		}
	}

	private void executeItem(CommandItem item, boolean secondary) {
		if (item.getId() != null && item.getId().startsWith(EXPAND_ID_PREFIX)) {
			expandCategory(item.getCategory());
			return;
		}
		CommandAction action = (secondary && item.getSecondaryAction() != null)
				? item.getSecondaryAction()
				: item.getAction();
		if (action instanceof CommandAction.ApplyScopePrefix prefix) {
			inputBox.setValue(prefix.prefixText());
			clearBtn.setVisible(true);
			runQuery(prefix.prefixText());
			inputBox.focus();
			Clients.evalJavaScript("(function(){var el=jq('#" + inputBox.getUuid()
					+ "')[0];if(el&&el.setSelectionRange){var l=el.value.length;el.setSelectionRange(l,l);}})();");
			return;
		}
		Page page = getPage();
		CommandContext ctx = lastContext;
		closePalette();
		ZkCommandExecutor.execute(action, ctx, page);
	}
}
