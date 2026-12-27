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

import java.util.List;

/**
 * Tier 2 OSGi SPI for optional AI/semantic command resolvers.
 * Runs asynchronously and must return typed {@link CommandAction} outcomes
 * (never raw SQL and never silent write mutations).
 */
public interface IAICommandProvider {

	/**
	 * @return unique AI provider identifier
	 */
	String getId();

	/**
	 * @return human-readable provider label
	 */
	String getDisplayName();

	/**
	 * @param context current query context
	 * @return true if this provider is configured and ready for the caller
	 */
	default boolean isAvailable(CommandContext context) {
		return true;
	}

	/**
	 * Resolve natural-language intent into typed {@link CommandItem} suggestions.
	 * Implementations should respect {@link CommandContext#isCancelled()}.
	 *
	 * @param context query context (includes lazy role-filtered AD catalog)
	 * @return suggested items (never null)
	 */
	List<CommandItem> resolve(CommandContext context);
}
