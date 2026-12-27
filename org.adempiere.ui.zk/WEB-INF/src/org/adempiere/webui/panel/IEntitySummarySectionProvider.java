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

import org.zkoss.zk.ui.Component;

/**
 * OSGi extension point allowing plugins to contribute custom interactive cards
 * into the Summary tab of the unified contextual right panel ({@link HelpController}).
 */
public interface IEntitySummarySectionProvider {

	/**
	 * Unique identifier for this summary section.
	 * @return section ID
	 */
	String getSectionId();

	/**
	 * Ordering priority among contributed sections (lower renders higher).
	 * @return priority value (default 100)
	 */
	default int getPriority() {
		return 100;
	}

	/**
	 * Whether this provider applies to the given context.
	 * @param context active entity summary context
	 * @return true if this section should be rendered
	 */
	boolean isSupported(EntitySummaryContext context);

	/**
	 * Render this section's UI into the provided parent container.
	 * Called on the ZK UI thread; providers needing expensive queries should
	 * execute them asynchronously using {@code ServerPushTemplate} with {@code context.getDesktop()}.
	 * @param context active entity summary context
	 * @param parent container component owned by the Summary tab
	 */
	void render(EntitySummaryContext context, Component parent);
}
