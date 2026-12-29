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

/**
 * OSGi extension point for tabs hosted inside the right panel ({@link HelpController}).
 * <p>
 * Both built-in tabs ({@link #TAB_ID_SUMMARY} and {@link #TAB_ID_HELP}) and third-party
 * plugin tabs (such as an AI Assistant) are registered through this interface.
 * <p>
 * Providers are deduplicated by {@link #getTabId()} using OSGi {@code service.ranking}
 * (highest ranking wins), allowing plugins to override or replace built-in tabs as well
 * as contribute new ones. When only one enabled tab is present, {@link HelpController}
 * renders it directly without a {@code Tabbox} header strip.
 */
public interface IRightPanelTabProvider {

	/** Built-in Summary tab identifier */
	String TAB_ID_SUMMARY = "summary";

	/** Built-in Help tab identifier */
	String TAB_ID_HELP = "help";

	/**
	 * Unique identifier for this tab (e.g. {@link #TAB_ID_SUMMARY}, {@link #TAB_ID_HELP},
	 * or a plugin-defined ID such as {@code "ai-assistant"}).
	 * @return tab ID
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
	 * Ordering priority among tabs (lower renders further left; Help is 10, Summary is 20, default 100).
	 * @return priority value
	 */
	default int getPriority() {
		return 100;
	}

	/**
	 * Whether this tab provider is enabled for the current session/tenant context.
	 * Returning {@code false} omits the tab completely (for example, disabling
	 * {@link #TAB_ID_SUMMARY} restores classic non-tabbed Help panel mode when no other tabs exist).
	 * @param ctx current context
	 * @return true if enabled (default {@code true})
	 */
	default boolean isEnabled(Properties ctx) {
		return true;
	}

	/**
	 * Create a per-desktop {@link IRightPanelTab} instance for the given desktop.
	 * @param desktop owning desktop instance
	 * @return new tab instance
	 */
	IRightPanelTab createTab(IDesktop desktop);
}
