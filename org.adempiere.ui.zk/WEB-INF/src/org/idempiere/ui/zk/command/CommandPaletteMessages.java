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
package org.idempiere.ui.zk.command;

import java.text.MessageFormat;
import java.util.Properties;

import org.compiere.util.Env;
import org.compiere.util.Msg;
import org.compiere.util.Util;

/**
 * Localized message helper for Command Palette UI with English fallbacks
 * so the palette works cleanly even before optional AD_Message records are installed.
 */
public final class CommandPaletteMessages {

	/** Shared {@link org.idempiere.ui.command.CommandContext} attribute holding the session's ZK Menu Tree. */
	public static final String ATTR_MENU_TREE = "zk.menu.tree";
	/** Shared {@link org.idempiere.ui.command.CommandContext} attribute holding the active {@code ADWindow}. */
	public static final String ATTR_ACTIVE_AD_WINDOW = "zk.active.adwindow";
	/** Shared {@link org.idempiere.ui.command.CommandContext} attribute holding the cached menu catalog list. */
	public static final String ATTR_MENU_ITEMS = "zk.menu.items";

	private CommandPaletteMessages() {
	}

	public static String get(String key, String fallback) {
		return get(Env.getCtx(), key, fallback);
	}

	public static String get(Properties ctx, String key, String fallback) {
		String msg = Msg.getMsg(ctx, key);
		if (Util.isEmpty(msg, true) || key.equals(msg)) {
			return fallback;
		}
		return Util.cleanAmp(msg);
	}

	public static String format(String key, String fallbackPattern, Object... args) {
		String pattern = get(key, fallbackPattern);
		return MessageFormat.format(pattern, args);
	}
}
