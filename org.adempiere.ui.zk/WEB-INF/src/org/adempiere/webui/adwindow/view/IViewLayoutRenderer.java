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
package org.adempiere.webui.adwindow.view;

import org.idempiere.view.SavedViewConfig;
import org.zkoss.zk.ui.Component;

/**
 * Renderer instance for a Unified Saved Views layout mode (Table or plugin).
 */
public interface IViewLayoutRenderer {

	String getId();

	Component getComponent();

	void activate(SavedViewConfig config);

	void refresh(SavedViewConfig config);

	void deactivate();

	void onRecordUpdated(int recordId);

	void onSelectionChanged();

	/**
	 * Optional layout-specific configuration UI shown in the View Settings popover.
	 * @param config current mutable view config
	 * @param onConfigChanged callback fired when settings change
	 * @return ZK component or null
	 */
	Component createSettingsPanel(SavedViewConfig config, Runnable onConfigChanged);
}
