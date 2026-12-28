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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.adempiere.base.Service;

/**
 * Discovers registered {@link IViewLayoutRendererFactory} OSGi services
 * (plus built-in fallbacks if DS services are not yet active).
 */
public class ViewLayoutRendererRegistry {

	private ViewLayoutRendererRegistry() {
	}

	/**
	 * Return all supported renderer factories sorted by {@link IViewLayoutRendererFactory#getOrder()}.
	 */
	public static List<IViewLayoutRendererFactory> getSupportedFactories(IViewDataSource dataSource) {
		Map<String, IViewLayoutRendererFactory> byId = new LinkedHashMap<>();
		List<IViewLayoutRendererFactory> services = Service.locator()
				.list(IViewLayoutRendererFactory.class)
				.getServices();
		if (services != null) {
			for (IViewLayoutRendererFactory f : services) {
				if (f != null && f.getId() != null) {
					byId.putIfAbsent(f.getId().toLowerCase(), f);
				}
			}
		}
		// Ensure built-in Table renderer is always available even in non-DS test setups
		byId.putIfAbsent(TableViewRendererFactory.ID, new TableViewRendererFactory());

		List<IViewLayoutRendererFactory> result = new ArrayList<>();
		for (IViewLayoutRendererFactory f : byId.values()) {
			if (dataSource == null || f.isSupported(dataSource)) {
				result.add(f);
			}
		}
		result.sort(Comparator.comparingInt(IViewLayoutRendererFactory::getOrder));
		return result;
	}

	/**
	 * Look up a factory by layout ID (case-insensitive).
	 */
	public static IViewLayoutRendererFactory getFactory(String id, IViewDataSource dataSource) {
		if (id == null)
			return getFactory(TableViewRendererFactory.ID, dataSource);
		String key = id.trim().toLowerCase();
		for (IViewLayoutRendererFactory f : getSupportedFactories(dataSource)) {
			if (key.equals(f.getId().toLowerCase()))
				return f;
		}
		for (IViewLayoutRendererFactory f : getSupportedFactories(dataSource)) {
			if (TableViewRendererFactory.ID.equals(f.getId().toLowerCase()))
				return f;
		}
		return null;
	}
}
