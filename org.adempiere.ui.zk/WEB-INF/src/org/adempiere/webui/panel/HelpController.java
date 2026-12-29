/******************************************************************************
 * Copyright (C) 2013 Elaine Tan                                              *
 * Copyright (C) 2013 Trek Global                                             *
 * This program is free software; you can redistribute it and/or modify it    *
 * under the terms version 2 of the GNU General Public License as published   *
 * by the Free Software Foundation. This program is distributed in the hope   *
 * that it will be useful, but WITHOUT ANY WARRANTY; without even the implied *
 * warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.           *
 * See the GNU General Public License for more details.                       *
 * You should have received a copy of the GNU General Public License along    *
 * with this program; if not, write to the Free Software Foundation, Inc.,    *
 * 59 Temple Place, Suite 330, Boston, MA 02111-1307 USA.                     *
 *****************************************************************************/

package org.adempiere.webui.panel;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.logging.Level;

import org.adempiere.base.Service;
import org.adempiere.webui.adwindow.AbstractADWindowContent;
import org.adempiere.webui.desktop.IDesktop;
import org.adempiere.webui.util.ZKUpdateUtil;
import org.compiere.model.GridField;
import org.compiere.model.GridTab;
import org.compiere.model.X_AD_CtxHelp;
import org.compiere.util.CLogger;
import org.compiere.util.Env;
import org.compiere.util.Msg;
import org.compiere.util.Util;
import org.zkoss.zk.ui.Component;
import org.zkoss.zk.ui.Desktop;
import org.zkoss.zk.ui.event.Events;
import org.zkoss.zul.Div;
import org.zkoss.zul.Tab;
import org.zkoss.zul.Tabbox;
import org.zkoss.zul.Tabpanel;
import org.zkoss.zul.Tabpanels;
import org.zkoss.zul.Tabs;

/**
 * Thin shell controller for the right-hand contextual panel.
 * <p>
 * Discovers all enabled {@link IRightPanelTabProvider} OSGi services (including built-in
 * {@link HelpRightPanelTabProvider} at priority 10 and {@link SummaryRightPanelTabProvider} at priority 20, plus any
 * plugin-contributed or overriding tabs):
 * <ul>
 *   <li>When <b>1</b> tab is active (e.g., classic mode with Summary disabled via
 *       {@link SummaryRightPanelTabProvider#SYSCONFIG_RIGHT_PANEL_SUMMARY}), renders that tab's
 *       content directly with no {@code Tabbox} header strip.</li>
 *   <li>When <b>2+</b> tabs are active, renders a {@code Tabbox} with smart selection driven by
 *       {@link IRightPanelTab#prefersSelection(EntitySummaryContext)}.</li>
 * </ul>
 * @author Elaine
 */
public class HelpController
{
	private static final CLogger log = CLogger.getCLogger(HelpController.class);

	private final Div root;
	private Tabbox tabbox;
	private final Map<String, TabEntry> tabEntries = new LinkedHashMap<>();

	private String currentCtxType = X_AD_CtxHelp.CTXTYPE_Home;
	private int currentCtxRecordId = 0;
	private String userPinnedTabId;
	private String lastPreferredTabId;
	private boolean programmaticSelect;
	private Desktop desktop;

	/**
	 * Default constructor
	 */
	public HelpController()
	{
		root = new Div();
		root.setSclass("right-panel-root");
		root.setClientAttribute("role", "complementary");
		root.setClientAttribute("aria-label", Util.cleanAmp(Msg.getMsg(Env.getCtx(), "QuickInfo")));
		ZKUpdateUtil.setVflex(root, "1");
		ZKUpdateUtil.setHflex(root, "1");
	}

	/**
	 * @return root component of the right panel
	 */
	public Component getComponent()
	{
		return root;
	}

	/**
	 * @return true when rendered in multi-tabbed mode ({@code Tabbox}), false in standalone single-tab mode
	 */
	public boolean isTabbedMode()
	{
		return tabbox != null;
	}

	/**
	 * Discover enabled {@link IRightPanelTabProvider} services, deduplicated by {@code tabId}
	 * (first/highest {@code service.ranking} wins) and ordered by ascending {@link IRightPanelTabProvider#getPriority()}.
	 * @param ctx context
	 * @return ordered list of active providers
	 */
	public static List<IRightPanelTabProvider> discoverTabProviders(Properties ctx)
	{
		List<IRightPanelTabProvider> raw = null;
		try {
			raw = Service.locator().list(IRightPanelTabProvider.class).getServices();
		} catch (Exception e) {
			log.log(Level.FINE, "OSGi lookup for IRightPanelTabProvider unavailable; falling back to built-ins", e);
		}
		if (raw == null || raw.isEmpty()) {
			raw = Arrays.asList(new SummaryRightPanelTabProvider(), new HelpRightPanelTabProvider());
		}
		return resolveTabProviders(ctx, raw);
	}

	/**
	 * Deduplicate providers by {@code tabId} (first wins, matching descending OSGi {@code service.ranking}),
	 * filter by {@link IRightPanelTabProvider#isEnabled(Properties)}, and sort ascending by priority.
	 * @param ctx context
	 * @param rawProviders providers in descending OSGi ranking order
	 * @return ordered active providers
	 */
	public static List<IRightPanelTabProvider> resolveTabProviders(Properties ctx, List<IRightPanelTabProvider> rawProviders)
	{
		Map<String, IRightPanelTabProvider> byId = new LinkedHashMap<>();
		if (rawProviders != null) {
			for (IRightPanelTabProvider provider : rawProviders) {
				if (provider == null || Util.isEmpty(provider.getTabId())) {
					continue;
				}
				byId.putIfAbsent(provider.getTabId(), provider);
			}
		}

		List<IRightPanelTabProvider> enabled = new ArrayList<>();
		for (IRightPanelTabProvider provider : byId.values()) {
			try {
				if (provider.isEnabled(ctx)) {
					enabled.add(provider);
				}
			} catch (Exception e) {
				log.log(Level.WARNING, "Failed to check isEnabled on right panel tab provider: " + provider.getTabId(), e);
			}
		}
		enabled.sort(Comparator.comparingInt(IRightPanelTabProvider::getPriority));
		return enabled;
	}

	/**
	 * Render active right panel tabs (standalone when 1 tab is active, tabbed {@link Tabbox} when 2+ tabs are active).
	 * @param parent
	 * @param desktopImpl
	 */
	public void render(Component parent, IDesktop desktopImpl)
	{
		this.desktop = parent != null ? parent.getDesktop() : null;
		parent.appendChild(root);

		Properties ctx = Env.getCtx();
		List<IRightPanelTabProvider> providers = discoverTabProviders(ctx);
		if (providers.isEmpty()) {
			return;
		}

		List<IRightPanelTabProvider> activeProviders = new ArrayList<>();
		List<IRightPanelTab> activeTabs = new ArrayList<>();
		boolean anyOwnsQuickInfo = false;
		for (IRightPanelTabProvider provider : providers) {
			try {
				IRightPanelTab tabImpl = provider.createTab(desktopImpl);
				if (tabImpl != null) {
					activeProviders.add(provider);
					activeTabs.add(tabImpl);
					if (tabImpl.ownsQuickInfo()) {
						anyOwnsQuickInfo = true;
					}
				}
			} catch (Exception e) {
				log.log(Level.WARNING, "Failed to create right panel tab: " + provider.getTabId(), e);
			}
		}
		if (activeTabs.isEmpty()) {
			return;
		}

		boolean standalone = activeTabs.size() == 1;
		boolean delegateQuickInfo = !anyOwnsQuickInfo;

		if (standalone) {
			tabbox = null;
			IRightPanelTabProvider provider = activeProviders.get(0);
			IRightPanelTab tabImpl = activeTabs.get(0);
			tabImpl.render(root, desktopImpl, true, delegateQuickInfo);
			tabEntries.put(provider.getTabId(), new TabEntry(provider.getTabId(), tabImpl, null, null));
		} else {
			tabbox = new Tabbox();
			tabbox.setSclass("right-panel-tabbox");
			ZKUpdateUtil.setVflex(tabbox, "1");
			ZKUpdateUtil.setHflex(tabbox, "1");
			root.appendChild(tabbox);

			Tabs tabs = new Tabs();
			tabbox.appendChild(tabs);
			Tabpanels tabpanels = new Tabpanels();
			tabbox.appendChild(tabpanels);

			for (int i = 0; i < activeTabs.size(); i++) {
				IRightPanelTabProvider provider = activeProviders.get(i);
				IRightPanelTab tabImpl = activeTabs.get(i);

				Tab tab = new Tab(Util.cleanAmp(provider.getLabel(ctx)));
				if (!Util.isEmpty(provider.getIconSclass())) {
					tab.setIconSclass(provider.getIconSclass());
				}
				tab.setAttribute("tabId", provider.getTabId());
				tabs.appendChild(tab);

				Tabpanel tabpanel = new Tabpanel();
				tabpanel.setSclass("right-panel-tabpanel");
				tabImpl.render(tabpanel, desktopImpl, false, delegateQuickInfo);
				tabpanels.appendChild(tabpanel);

				tabEntries.put(provider.getTabId(), new TabEntry(provider.getTabId(), tabImpl, tab, tabpanel));
			}

			tabbox.addEventListener(Events.ON_SELECT, event -> {
				if (!programmaticSelect && tabbox.getSelectedTab() != null) {
					Object id = tabbox.getSelectedTab().getAttribute("tabId");
					userPinnedTabId = id != null ? id.toString() : null;
				}
			});
		}

		renderToolTip(null);
		renderCtxHelp(X_AD_CtxHelp.CTXTYPE_Home, 0);
		renderQuickInfo(null);
	}

	/**
	 * Re-register client-side scripts and component IDs after moving between docked East and slide-over overlay.
	 */
	public void setupFieldTooltip()
	{
		for (TabEntry entry : tabEntries.values()) {
			try {
				entry.tabImpl.onReattached();
			} catch (Exception e) {
				log.log(Level.WARNING, "Error in onReattached for right panel tab: " + entry.tabId, e);
			}
		}
	}

	/**
	 * Render tooltip content for a field
	 * @param field
	 */
	public void renderToolTip(GridField field)
	{
		for (TabEntry entry : tabEntries.values()) {
			try {
				entry.tabImpl.onToolTipChanged(field);
			} catch (Exception e) {
				log.log(Level.WARNING, "Error in onToolTipChanged for right panel tab: " + entry.tabId, e);
			}
		}
	}

	/**
	 * Render tooltip content, when hdr == null, show otherContent
	 * @param hdr
	 * @param desc
	 * @param help
	 * @param otherContent
	 * @param entityType
	 */
	public void renderToolTip(String hdr, String desc, String help, String otherContent, String entityType)
	{
		for (TabEntry entry : tabEntries.values()) {
			try {
				entry.tabImpl.onToolTipChanged(hdr, desc, help, otherContent, entityType);
			} catch (Exception e) {
				log.log(Level.WARNING, "Error in onToolTipChanged for right panel tab: " + entry.tabId, e);
			}
		}
	}

	/**
	 * Render context help (AD_CtxHelpMsg)
	 * @param ctxType
	 * @param recordId
	 */
	public void renderCtxHelp(String ctxType, int recordId)
	{
		if (ctxType != X_AD_CtxHelp.CTXTYPE_Home && ctxType != X_AD_CtxHelp.CTXTYPE_Tab &&
				ctxType != X_AD_CtxHelp.CTXTYPE_Process && ctxType != X_AD_CtxHelp.CTXTYPE_Form &&
				ctxType != X_AD_CtxHelp.CTXTYPE_Info && ctxType != X_AD_CtxHelp.CTXTYPE_Workflow &&
				ctxType != X_AD_CtxHelp.CTXTYPE_Task && ctxType != X_AD_CtxHelp.CTXTYPE_Node)
			ctxType = X_AD_CtxHelp.CTXTYPE_Home;

		if (recordId == 0)
			ctxType = X_AD_CtxHelp.CTXTYPE_Home;

		this.currentCtxType = ctxType;
		this.currentCtxRecordId = recordId;

		for (TabEntry entry : tabEntries.values()) {
			try {
				entry.tabImpl.onCtxHelpChanged(ctxType, recordId);
			} catch (Exception e) {
				log.log(Level.WARNING, "Error in onCtxHelpChanged for right panel tab: " + entry.tabId, e);
			}
		}
	}

	/**
	 * Render quick info / Entity 360° summary (backward-compatible entry point).
	 * @param obj {@link GridTab}, {@link InfoPanel}, or null
	 */
	public void renderQuickInfo(Object obj)
	{
		if (obj instanceof GridTab) {
			renderQuickInfo((GridTab) obj, null);
		} else if (obj instanceof InfoPanel) {
			renderQuickInfo((InfoPanel) obj);
		} else {
			updateContext(EntitySummaryContext.empty(currentCtxType, currentCtxRecordId, resolveDesktop()), null);
		}
	}

	/**
	 * Render quick info / Entity 360° summary for an active AD Window tab.
	 * @param gridTab active tab (may be null)
	 * @param windowContent active window content (may be null)
	 */
	public void renderQuickInfo(GridTab gridTab, AbstractADWindowContent windowContent)
	{
		if (gridTab == null) {
			updateContext(EntitySummaryContext.empty(currentCtxType, currentCtxRecordId, resolveDesktop()), null);
			return;
		}
		String widget = gridTab.getStatusLinesWidget();
		EntitySummaryContext ctxSnapshot = EntitySummaryContext.fromGridTab(
				currentCtxType, currentCtxRecordId, gridTab, windowContent, !Util.isEmpty(widget), resolveDesktop());
		updateContext(ctxSnapshot, widget);
	}

	/**
	 * Render quick info / Entity 360° summary for an active Info Window.
	 * @param infoPanel active info panel (may be null)
	 */
	public void renderQuickInfo(InfoPanel infoPanel)
	{
		if (infoPanel == null) {
			updateContext(EntitySummaryContext.empty(currentCtxType, currentCtxRecordId, resolveDesktop()), null);
			return;
		}
		String widget = infoPanel.getStatusLinesWidget();
		EntitySummaryContext ctxSnapshot = EntitySummaryContext.fromInfoPanel(
				currentCtxType, currentCtxRecordId, infoPanel, !Util.isEmpty(widget), resolveDesktop());
		updateContext(ctxSnapshot, widget);
	}

	/**
	 * Clean up all active tabs (timers, caches, listeners) on desktop detach/logout.
	 */
	public void cleanup()
	{
		for (TabEntry entry : tabEntries.values()) {
			try {
				entry.tabImpl.onCleanup();
			} catch (Exception e) {
				log.log(Level.WARNING, "Error cleaning up right panel tab: " + entry.tabId, e);
			}
		}
	}

	private void updateContext(EntitySummaryContext context, String quickInfoWidgetHtml)
	{
		for (TabEntry entry : tabEntries.values()) {
			try {
				boolean visible = entry.tabImpl.isVisible(context);
				if (entry.tab != null && entry.tabpanel != null) {
					entry.tab.setVisible(visible);
					entry.tabpanel.setVisible(visible);
				}
				entry.tabImpl.onContextChanged(context, quickInfoWidgetHtml);
			} catch (Exception e) {
				log.log(Level.WARNING, "Error updating right panel tab: " + entry.tabId, e);
			}
		}
		applySmartTabSelection(context);
	}

	private void applySmartTabSelection(EntitySummaryContext context)
	{
		if (tabbox == null || tabEntries.isEmpty()) {
			return;
		}

		// Determine natural default tab for this context
		TabEntry preferred = null;
		TabEntry fallback = null;
		for (TabEntry entry : tabEntries.values()) {
			if (entry.tab == null || !entry.tab.isVisible()) {
				continue;
			}
			if (preferred == null && entry.tabImpl.prefersSelection(context)) {
				preferred = entry;
			} else if (fallback == null) {
				fallback = entry;
			}
		}
		TabEntry targetDefault = preferred != null ? preferred : fallback;
		String preferredId = preferred != null ? preferred.tabId : null;

		// Respect pinned tab while visible; reset built-in preference pin only when preferred context shifts
		if (userPinnedTabId != null) {
			TabEntry pinned = tabEntries.get(userPinnedTabId);
			boolean stillVisible = pinned != null && pinned.tab != null && pinned.tab.isVisible();
			boolean isStandardPin = IRightPanelTabProvider.TAB_ID_SUMMARY.equals(userPinnedTabId)
					|| IRightPanelTabProvider.TAB_ID_HELP.equals(userPinnedTabId);
			boolean preferenceChanged = (preferredId == null ? lastPreferredTabId != null : !preferredId.equals(lastPreferredTabId));

			if (!stillVisible || (isStandardPin && preferenceChanged)) {
				userPinnedTabId = null;
			} else {
				lastPreferredTabId = preferredId;
				selectTabProgrammatically(pinned.tab);
				return;
			}
		}

		lastPreferredTabId = preferredId;
		if (targetDefault != null) {
			selectTabProgrammatically(targetDefault.tab);
		}
	}

	private void selectTabProgrammatically(Tab tab)
	{
		if (tab == null || tabbox == null || tabbox.getSelectedTab() == tab) {
			return;
		}
		programmaticSelect = true;
		try {
			tabbox.setSelectedTab(tab);
		} finally {
			programmaticSelect = false;
		}
	}

	private Desktop resolveDesktop()
	{
		if (desktop != null && desktop.isAlive()) {
			return desktop;
		}
		return root.getDesktop();
	}

	/**
	 * @param content content
	 * @return masked content or empty string if <code>content</code> is null
	 */
	public static String escapeJavascriptContent(String content)
	{
		if (content == null)
			return "function(){return '';}";
		StringBuilder out = new StringBuilder("function(){return '");
		char[] chars = content.toCharArray();
		for (int i = 0; i < chars.length; i++) {
			char c = chars[i];
			switch (c) {
			case '\r':
				out.append("");
				break;
			case '\'':
				out.append("\\'");
				break;
			case '\n':
				out.append("<br>");
				break;
			default:
				out.append(c);
				break;
			}
		}
		out.append("';}");
		return out.toString();
	}

	private static final class TabEntry
	{
		final String tabId;
		final IRightPanelTab tabImpl;
		final Tab tab;
		final Tabpanel tabpanel;

		TabEntry(String tabId, IRightPanelTab tabImpl, Tab tab, Tabpanel tabpanel)
		{
			this.tabId = tabId;
			this.tabImpl = tabImpl;
			this.tab = tab;
			this.tabpanel = tabpanel;
		}
	}
}
