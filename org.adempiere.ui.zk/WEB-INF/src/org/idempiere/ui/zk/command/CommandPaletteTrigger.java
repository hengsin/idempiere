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

import org.adempiere.webui.component.Label;
import org.zkoss.json.JSONValue;
import org.zkoss.zk.ui.event.EventListener;
import org.zkoss.zk.ui.event.Events;
import org.zkoss.zk.ui.event.KeyEvent;
import org.zkoss.zk.ui.event.MouseEvent;
import org.zkoss.zk.ui.util.Clients;
import org.zkoss.zul.Div;
import org.zkoss.zul.Span;

/**
 * Compact header button that opens the popup {@link CommandPaletteDialog}.
 * Coexists alongside the header {@code GlobalSearch} box ({@code Alt+G}).
 */
public class CommandPaletteTrigger extends Div {

	private static final long serialVersionUID = 5820917463018452711L;

	private final Runnable onOpen;

	public CommandPaletteTrigger(Runnable onOpen) {
		this.onOpen = onOpen;
		setSclass("command-palette-trigger");
		setClientAttribute("role", "button");
		setClientAttribute("tabindex", "0");
		setClientAttribute("aria-haspopup", "dialog");
		setClientAttribute("aria-keyshortcuts", "Control+K Meta+K");

		String label = CommandPaletteMessages.get("CommandPaletteTitle", "Command Palette");
		setClientAttribute("aria-label", label);
		setTooltiptext(label + " (Ctrl+K)");

		Span icon = new Span();
		icon.setSclass("z-icon-terminal command-palette-trigger-icon");
		icon.setClientAttribute("aria-hidden", "true");
		appendChild(icon);

		Span shortcutChip = new Span();
		shortcutChip.setSclass("command-palette-trigger-kbd");
		shortcutChip.setClientAttribute("aria-hidden", "true");
		Label kbdText = new Label("Ctrl K");
		shortcutChip.appendChild(kbdText);
		appendChild(shortcutChip);

		addEventListener(Events.ON_CLICK, (EventListener<MouseEvent>) e -> openPalette());
		setCtrlKeys("#enter");
		addEventListener(Events.ON_CTRL_KEY, (EventListener<KeyEvent>) e -> {
			if (e.getKeyCode() == 13) { // Enter
				openPalette();
			}
		});
		addEventListener(Events.ON_CREATE, e -> Clients.evalJavaScript(
				"(function(){var isMac=/Mac|iPhone|iPad|iPod/i.test(navigator.platform||navigator.userAgent||'');"
				+ "if(isMac){var el=jq('#" + kbdText.getUuid() + "');if(el.length){el.text('\\u2318K');}"
				+ "var trg=jq('#" + getUuid() + "')[0];if(trg){trg.title="
				+ JSONValue.toJSONString(label + " (\u2318K)") + ";}}})();"));
	}

	private void openPalette() {
		if (onOpen != null) {
			onOpen.run();
		}
	}
}
