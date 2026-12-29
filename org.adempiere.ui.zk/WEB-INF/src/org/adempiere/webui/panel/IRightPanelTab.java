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

import org.adempiere.webui.desktop.IDesktop;
import org.compiere.model.GridField;
import org.zkoss.zk.ui.Component;

/**
 * Per-desktop instance of a tab hosted inside the right panel ({@link HelpController}).
 * <p>
 * Created by {@link IRightPanelTabProvider#createTab(IDesktop)} so each user desktop
 * maintains isolated ZK components, timers, and session state.
 */
public interface IRightPanelTab {

	/**
	 * Unique identifier of this tab (matches {@link IRightPanelTabProvider#getTabId()}).
	 * @return tab ID
	 */
	String getTabId();

	/**
	 * Render this tab's content once and attach it to {@code parent}.
	 * @param parent container component (a {@code Tabpanel} in tabbed mode, or the right-panel root in standalone mode)
	 * @param desktop owning desktop instance
	 * @param standalone true when this is the sole active tab and no {@code Tabbox} header strip is rendered
	 * @param showQuickInfo true when no other active tab claims ownership of the {@code AD_StatusLine} Quick Info widget
	 * @return root component created inside {@code parent}
	 */
	Component render(Component parent, IDesktop desktop, boolean standalone, boolean showQuickInfo);

	/**
	 * Whether this tab should be visible for the given context.
	 * @param context active entity summary context
	 * @return true if visible (default {@code true})
	 */
	default boolean isVisible(EntitySummaryContext context) {
		return true;
	}

	/**
	 * Whether this tab prefers to be auto-selected when the given context becomes active
	 * (and the user has not explicitly pinned another tab).
	 * @param context active entity summary context
	 * @return true if this tab should be auto-selected
	 */
	default boolean prefersSelection(EntitySummaryContext context) {
		return false;
	}

	/**
	 * Whether this tab natively renders the {@code AD_StatusLine} Quick Info widget.
	 * When no active tab returns {@code true}, {@link HelpController} passes
	 * {@code showQuickInfo = true} to {@link #render(Component, IDesktop, boolean, boolean)}
	 * so classic {@code Help} mode displays Quick Info.
	 * @return true if this tab owns Quick Info rendering
	 */
	default boolean ownsQuickInfo() {
		return false;
	}

	/**
	 * Called whenever the active window, tab, InfoWindow, or record changes.
	 * @param context immutable snapshot of the active context
	 * @param quickInfoWidgetHtml HTML from {@code GridTab.getStatusLinesWidget()} / {@code InfoPanel.getStatusLinesWidget()}, or null
	 */
	default void onContextChanged(EntitySummaryContext context, String quickInfoWidgetHtml) {
	}

	/**
	 * Called when a field receives focus and a {@link GridField} tooltip should be rendered.
	 * @param field focused field (may be null)
	 */
	default void onToolTipChanged(GridField field) {
	}

	/**
	 * Called when an explicit tooltip payload should be rendered.
	 * @param hdr header
	 * @param desc description
	 * @param help help text
	 * @param otherContent fallback content when hdr is empty
	 * @param entityType entity type (shown when technical info is enabled)
	 */
	default void onToolTipChanged(String hdr, String desc, String help, String otherContent, String entityType) {
	}

	/**
	 * Called when the active context help target changes.
	 * @param ctxType {@code X_AD_CtxHelp.CTXTYPE_*}
	 * @param recordId target AD record ID
	 */
	default void onCtxHelpChanged(String ctxType, int recordId) {
	}

	/**
	 * Called when the right panel is moved between docked {@code East} and slide-over overlay
	 * so tabs can re-register client-side listeners or component UUIDs.
	 */
	default void onReattached() {
	}

	/**
	 * Called when the owning desktop is cleaned up or logged out.
	 */
	default void onCleanup() {
	}
}
