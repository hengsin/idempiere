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
package org.adempiere.webui.panel;

import java.util.Properties;

import org.adempiere.webui.desktop.IDesktop;
import org.adempiere.webui.util.Icon;
import org.compiere.model.MSysConfig;
import org.compiere.util.Env;
import org.compiere.util.Msg;
import org.compiere.util.Util;
import org.osgi.service.component.annotations.Component;

/**
 * Built-in {@link IRightPanelTabProvider} supplying the Entity 360° <b>Summary</b> tab
 * ({@link EntitySummaryPanel}).
 * <p>
 * Installations wishing to keep the classic non-tabbed Help panel layout can set
 * {@code AD_SysConfig} key {@value #SYSCONFIG_RIGHT_PANEL_SUMMARY} to {@code N},
 * or plugins can override this tab by registering a higher-ranked {@link IRightPanelTabProvider}
 * with {@link #getTabId()} equal to {@link IRightPanelTabProvider#TAB_ID_SUMMARY}.
 */
@Component(immediate = true, service = IRightPanelTabProvider.class, property = { "service.ranking:Integer=0" })
public class SummaryRightPanelTabProvider implements IRightPanelTabProvider {

	/**
	 * Optional {@code AD_SysConfig} boolean key controlling whether the Summary tab is enabled
	 * (defaults to {@code true}; set to {@code N} to keep classic non-tabbed Help mode).
	 */
	public static final String SYSCONFIG_RIGHT_PANEL_SUMMARY = "ZK_RIGHT_PANEL_SUMMARY";

	@Override
	public String getTabId() {
		return TAB_ID_SUMMARY;
	}

	@Override
	public String getLabel(Properties ctx) {
		return Util.cleanAmp(Msg.getMsg(ctx, "Summary"));
	}

	@Override
	public String getIconSclass() {
		return Icon.getIconSclass(Icon.INFO);
	}

	@Override
	public int getPriority() {
		return 20;
	}

	@Override
	public boolean isEnabled(Properties ctx) {
		return MSysConfig.getBooleanValue(SYSCONFIG_RIGHT_PANEL_SUMMARY, true, Env.getAD_Client_ID(ctx));
	}

	@Override
	public IRightPanelTab createTab(IDesktop desktop) {
		return new SummaryRightPanelTab();
	}

	private static final class SummaryRightPanelTab implements IRightPanelTab {

		private EntitySummaryPanel summaryPanel;

		@Override
		public String getTabId() {
			return TAB_ID_SUMMARY;
		}

		@Override
		public org.zkoss.zk.ui.Component render(org.zkoss.zk.ui.Component parent, IDesktop desktop,
				boolean standalone, boolean showQuickInfo) {
			summaryPanel = new EntitySummaryPanel();
			parent.appendChild(summaryPanel);
			return summaryPanel;
		}

		@Override
		public boolean prefersSelection(EntitySummaryContext context) {
			return context != null && context.prefersSummaryTab();
		}

		@Override
		public boolean ownsQuickInfo() {
			return true;
		}

		@Override
		public void onContextChanged(EntitySummaryContext context, String quickInfoWidgetHtml) {
			if (summaryPanel != null) {
				summaryPanel.render(context, quickInfoWidgetHtml);
			}
		}

		@Override
		public void onReattached() {
			if (summaryPanel != null) {
				summaryPanel.registerQuickInfoComponentId();
			}
		}

		@Override
		public void onCleanup() {
			if (summaryPanel != null) {
				summaryPanel.cleanup();
			}
		}
	}
}
