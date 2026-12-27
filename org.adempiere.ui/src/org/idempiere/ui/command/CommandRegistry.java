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
 **********************************************************************/
package org.idempiere.ui.command;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.adempiere.base.Service;

/**
 * OSGi service lookup registry for Unified Command Palette providers and handoff handlers.
 */
public final class CommandRegistry {

	private CommandRegistry() {
	}

	/**
	 * @return all registered {@link ICommandProvider} services sorted by priority ascending
	 */
	public static List<ICommandProvider> getProviders() {
		List<ICommandProvider> providers = Service.locator().list(ICommandProvider.class).getServices();
		if (providers == null || providers.isEmpty()) {
			return List.of();
		}
		List<ICommandProvider> sorted = new ArrayList<>(providers);
		sorted.sort(Comparator.comparingInt(ICommandProvider::getPriority));
		return sorted;
	}

	/**
	 * @return all registered {@link IAICommandProvider} services
	 */
	public static List<IAICommandProvider> getAIProviders() {
		List<IAICommandProvider> providers = Service.locator().list(IAICommandProvider.class).getServices();
		if (providers == null || providers.isEmpty()) {
			return List.of();
		}
		return new ArrayList<>(providers);
	}

	/**
	 * @return true if at least one {@link IAICommandProvider} OSGi service is registered
	 */
	public static boolean hasAIProviders() {
		List<IAICommandProvider> providers = getAIProviders();
		return !providers.isEmpty();
	}

	/**
	 * @return true if at least one {@link IAICommandProvider} is registered and available for context
	 */
	public static boolean hasAvailableAIProviders(CommandContext context) {
		for (IAICommandProvider provider : getAIProviders()) {
			if (provider.isAvailable(context)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * @return all registered {@link IAIAssistantHandoffHandler} services
	 */
	public static List<IAIAssistantHandoffHandler> getHandoffHandlers() {
		List<IAIAssistantHandoffHandler> handlers = Service.locator().list(IAIAssistantHandoffHandler.class).getServices();
		if (handlers == null || handlers.isEmpty()) {
			return List.of();
		}
		return new ArrayList<>(handlers);
	}
}
