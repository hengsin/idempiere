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

import java.util.Properties;

import org.compiere.util.Msg;
import org.idempiere.view.SavedViewConfig;
import org.osgi.service.component.annotations.Component;

/**
 * OSGi factory for the built-in Table (and server-side Grouped Accordion) layout renderer.
 */
@Component(immediate = true, service = IViewLayoutRendererFactory.class, property = { "service.ranking:Integer=10" })
public class TableViewRendererFactory implements IViewLayoutRendererFactory {

	public static final String ID = SavedViewConfig.LAYOUT_TABLE;

	@Override
	public String getId() {
		return ID;
	}

	@Override
	public String getLabel(Properties ctx) {
		return Msg.getMsg(ctx, "LayoutTable");
	}

	@Override
	public String getIconSclass() {
		return "z-icon-table";
	}

	@Override
	public int getOrder() {
		return 10;
	}

	@Override
	public boolean isSupported(IViewDataSource dataSource) {
		return true;
	}

	@Override
	public IViewLayoutRenderer createRenderer(ViewRendererContext context) {
		return new TableViewRenderer(context);
	}
}
