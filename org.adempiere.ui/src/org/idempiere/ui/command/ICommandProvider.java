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
 * Tier 1 OSGi SPI for deterministic Unified Command Palette providers.
 */
public interface ICommandProvider {

	/**
	 * @return unique provider identifier
	 */
	String getId();

	/**
	 * @return provider priority (lower runs and orders first)
	 */
	default int getPriority() {
		return 100;
	}

	/**
	 * @return true if this provider should run asynchronously off the UI thread
	 */
	default boolean isAsync() {
		return false;
	}

	/**
	 * @param scope current query scope
	 * @return true if this provider participates in the given scope
	 */
	default boolean supportsScope(CommandScope scope) {
		return scope != CommandScope.AI;
	}

	/**
	 * Produce ranked command items for the current query context.
	 * Implementations performing I/O should check {@link CommandContext#isCancelled()} periodically.
	 *
	 * @param context query context
	 * @return matching items (never null)
	 */
	List<CommandItem> search(CommandContext context);
}
