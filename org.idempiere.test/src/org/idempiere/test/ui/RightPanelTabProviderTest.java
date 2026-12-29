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
 *                                                                     *
 * Contributors:                                                       *
 * - hengsin                                                           *
 **********************************************************************/
package org.idempiere.test.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.Properties;

import org.adempiere.webui.desktop.IDesktop;
import org.adempiere.webui.panel.EntitySummaryContext;
import org.adempiere.webui.panel.HelpController;
import org.adempiere.webui.panel.HelpRightPanelTabProvider;
import org.adempiere.webui.panel.IRightPanelTab;
import org.adempiere.webui.panel.IRightPanelTabProvider;
import org.adempiere.webui.panel.SummaryRightPanelTabProvider;
import org.compiere.model.MBPartner;
import org.compiere.model.X_AD_CtxHelp;
import org.compiere.util.Env;
import org.idempiere.test.AbstractTestCase;
import org.junit.jupiter.api.Test;
import org.zkoss.zk.ui.Component;

/**
 * Unit tests for OSGi discovery, ranking override, disabling (classic mode),
 * priority ordering, and per-desktop isolation of {@link IRightPanelTabProvider}.
 */
public class RightPanelTabProviderTest extends AbstractTestCase {

	@Test
	public void testOsgiDiscoveryIncludesBuiltInTabsInOrder() {
		Properties ctx = Env.getCtx();
		List<IRightPanelTabProvider> providers = HelpController.discoverTabProviders(ctx);

		assertTrue(providers.size() >= 2, "Built-in Help and Summary providers should be discovered via OSGi");
		assertEquals(IRightPanelTabProvider.TAB_ID_HELP, providers.get(0).getTabId());
		assertEquals(IRightPanelTabProvider.TAB_ID_SUMMARY, providers.get(1).getTabId());

		// Per-desktop isolation: createTab() returns distinct instances
		IRightPanelTab help1 = providers.get(0).createTab(null);
		IRightPanelTab help2 = providers.get(0).createTab(null);
		assertNotSame(help1, help2);
		assertFalse(help1.ownsQuickInfo());

		IRightPanelTab summary1 = providers.get(1).createTab(null);
		IRightPanelTab summary2 = providers.get(1).createTab(null);
		assertNotSame(summary1, summary2);
		assertTrue(summary1.ownsQuickInfo());

		EntitySummaryContext recordCtx = new EntitySummaryContext.Builder()
				.ctxType(X_AD_CtxHelp.CTXTYPE_Tab)
				.tableId(MBPartner.Table_ID)
				.recordId(118)
				.build();
		assertTrue(summary1.prefersSelection(recordCtx));
		assertFalse(help1.prefersSelection(recordCtx));

		EntitySummaryContext homeCtx = EntitySummaryContext.empty(X_AD_CtxHelp.CTXTYPE_Home, 0, null);
		assertFalse(summary1.prefersSelection(homeCtx));
		assertFalse(help1.prefersSelection(homeCtx));
	}

	@Test
	public void testHigherRankedProviderOverridesBuiltInTab() {
		Properties ctx = Env.getCtx();
		IRightPanelTabProvider customSummary = stubProvider(IRightPanelTabProvider.TAB_ID_SUMMARY, 20, true);
		IRightPanelTabProvider defaultSummary = new SummaryRightPanelTabProvider();
		IRightPanelTabProvider defaultHelp = new HelpRightPanelTabProvider();

		// Service.locator().list(...) returns highest service.ranking first
		List<IRightPanelTabProvider> resolved = HelpController.resolveTabProviders(
				ctx, Arrays.asList(customSummary, defaultSummary, defaultHelp));

		assertEquals(2, resolved.size());
		assertSame(defaultHelp, resolved.get(0));
		assertSame(customSummary, resolved.get(1), "Higher-ranked provider must replace built-in summary");
	}

	@Test
	public void testDisablingSummaryLeavesSingleHelpTabForClassicMode() {
		Properties ctx = Env.getCtx();
		IRightPanelTabProvider disabledSummary = stubProvider(IRightPanelTabProvider.TAB_ID_SUMMARY, 10, false);
		IRightPanelTabProvider defaultSummary = new SummaryRightPanelTabProvider();
		IRightPanelTabProvider defaultHelp = new HelpRightPanelTabProvider();

		List<IRightPanelTabProvider> resolved = HelpController.resolveTabProviders(
				ctx, Arrays.asList(disabledSummary, defaultSummary, defaultHelp));

		assertEquals(1, resolved.size(), "Disabling summary should leave only the classic Help tab");
		assertEquals(IRightPanelTabProvider.TAB_ID_HELP, resolved.get(0).getTabId());
	}

	@Test
	public void testPluginTabsSortedByPriority() {
		Properties ctx = Env.getCtx();
		IRightPanelTabProvider aiTab = stubProvider("ai-assistant", 100, true);
		IRightPanelTabProvider pinnedTopTab = stubProvider("pinned-alerts", 5, true);
		IRightPanelTabProvider defaultHelp = new HelpRightPanelTabProvider();
		IRightPanelTabProvider defaultSummary = new SummaryRightPanelTabProvider();

		List<IRightPanelTabProvider> resolved = HelpController.resolveTabProviders(
				ctx, Arrays.asList(aiTab, defaultHelp, pinnedTopTab, defaultSummary));

		assertEquals(4, resolved.size());
		assertEquals("pinned-alerts", resolved.get(0).getTabId());
		assertEquals(IRightPanelTabProvider.TAB_ID_HELP, resolved.get(1).getTabId());
		assertEquals(IRightPanelTabProvider.TAB_ID_SUMMARY, resolved.get(2).getTabId());
		assertEquals("ai-assistant", resolved.get(3).getTabId());
	}

	private static IRightPanelTabProvider stubProvider(String tabId, int priority, boolean enabled) {
		return new IRightPanelTabProvider() {
			@Override
			public String getTabId() {
				return tabId;
			}

			@Override
			public String getLabel(Properties ctx) {
				return tabId;
			}

			@Override
			public int getPriority() {
				return priority;
			}

			@Override
			public boolean isEnabled(Properties ctx) {
				return enabled;
			}

			@Override
			public IRightPanelTab createTab(IDesktop desktop) {
				return new IRightPanelTab() {
					@Override
					public String getTabId() {
						return tabId;
					}

					@Override
					public Component render(Component parent, IDesktop desktop, boolean standalone, boolean showQuickInfo) {
						return parent;
					}
				};
			}
		};
	}
}
