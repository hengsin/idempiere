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
import org.zkoss.zk.ui.Component;

/**
 * OSGi extension point allowing plugins (such as an AI Assistant in Phase 3)
 * to register additional tabs inside the unified contextual right panel ({@link HelpController}).
 */
public interface IRightPanelTabProvider {

	/**
	 * Unique identifier for this tab.
	 * @return tab ID (e.g. "ai-assistant")
	 */
	String getTabId();

	/**
	 * Localized label displayed on the tab header.
	 * @param ctx current context
	 * @return localized tab label
	 */
	String getLabel(Properties ctx);

	/**
	 * Optional font icon CSS class for the tab header (e.g. from {@link org.adempiere.webui.util.Icon}).
	 * @return icon sclass or null
	 */
	default String getIconSclass() {
		return null;
	}

	/**
	 * Ordering priority after built-in Summary (10) and Help (20) tabs.
	 * @return priority value (default 100)
	 */
	default int getPriority() {
		return 100;
	}

	/**
	 * Whether this tab should be visible for the given context.
	 * @param context active entity summary context
	 * @return true if visible
	 */
	default boolean isVisible(EntitySummaryContext context) {
		return true;
	}

	/**
	 * Create the tab's content component once and attach it to {@code parent}.
	 * @param parent owning {@code Tabpanel}
	 * @param desktop owning desktop instance
	 * @return created root component
	 */
	Component createTabContent(Component parent, IDesktop desktop);

	/**
	 * Notify the tab when the active window, tab, or record context changes.
	 * @param context updated context snapshot
	 */
	default void onContextChanged(EntitySummaryContext context) {
	}

	/**
	 * Called when the owning desktop is cleaned up or logged out.
	 */
	default void onCleanup() {
	}
}
