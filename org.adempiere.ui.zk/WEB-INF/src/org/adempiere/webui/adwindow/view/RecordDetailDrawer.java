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

import org.adempiere.webui.ClientInfo;
import org.adempiere.webui.component.Button;
import org.adempiere.webui.component.Label;
import org.adempiere.webui.util.ZKUpdateUtil;
import org.compiere.model.GridField;
import org.compiere.model.GridTab;
import org.compiere.util.Env;
import org.compiere.util.Msg;
import org.compiere.util.Util;
import org.zkoss.zk.ui.Component;
import org.zkoss.zk.ui.event.Events;
import org.zkoss.zul.Div;
import org.zkoss.zul.Hlayout;
import org.zkoss.zul.Vlayout;

/**
 * Split-pane (desktop) / slide-over (tablet/mobile) record detail drawer.
 * Reuses the tab's live {@code ADTabpanel} form in compact single-column mode
 * to avoid duplicating editors or {@code GridTabDataBinder} instances.
 */
public class RecordDetailDrawer extends Div {

	private static final long serialVersionUID = 1L;

	private final Label titleLabel;
	private final Div formHost;
	private final Runnable onSave;
	private final Runnable onOpenFullForm;
	private final Runnable onClose;

	private Component mountedForm;
	private Component originalFormParent;

	public RecordDetailDrawer(Runnable onSave, Runnable onOpenFullForm, Runnable onClose) {
		this.onSave = onSave;
		this.onOpenFullForm = onOpenFullForm;
		this.onClose = onClose;

		setSclass(ClientInfo.isMobile() ? "record-detail-drawer is-overlay" : "record-detail-drawer is-split");
		setVisible(false);

		Vlayout shell = new Vlayout();
		shell.setSpacing("0px");
		shell.setSclass("record-detail-drawer-shell");
		ZKUpdateUtil.setHflex(shell, "1");
		ZKUpdateUtil.setVflex(shell, "1");
		appendChild(shell);

		// Drawer header
		Hlayout header = new Hlayout();
		header.setValign("middle");
		header.setSpacing("6px");
		header.setSclass("record-detail-drawer-header");
		ZKUpdateUtil.setHflex(header, "1");

		titleLabel = new Label();
		titleLabel.setSclass("record-detail-drawer-title");
		ZKUpdateUtil.setHflex(titleLabel, "1");
		header.appendChild(titleLabel);

		Button btnSave = new Button();
		btnSave.setIconSclass("z-icon-save");
		btnSave.setSclass("drawer-icon-btn");
		btnSave.setTooltiptext(Msg.getMsg(Env.getCtx(), "Save"));
		btnSave.addEventListener(Events.ON_CLICK, e -> {
			if (onSave != null)
				onSave.run();
		});
		header.appendChild(btnSave);

		Button btnExpand = new Button();
		btnExpand.setIconSclass("z-icon-expand");
		btnExpand.setSclass("drawer-icon-btn");
		btnExpand.setTooltiptext(Msg.getMsg(Env.getCtx(), "OpenFullForm"));
		btnExpand.addEventListener(Events.ON_CLICK, e -> {
			if (onOpenFullForm != null)
				onOpenFullForm.run();
		});
		header.appendChild(btnExpand);

		Button btnClose = new Button();
		btnClose.setIconSclass("z-icon-times");
		btnClose.setSclass("drawer-icon-btn");
		btnClose.setTooltiptext(Msg.getMsg(Env.getCtx(), "Close"));
		btnClose.addEventListener(Events.ON_CLICK, e -> {
			if (onClose != null)
				onClose.run();
		});
		header.appendChild(btnClose);

		shell.appendChild(header);

		// Scrollable form host
		formHost = new Div();
		formHost.setSclass("record-detail-drawer-body adtab-drawer-mode");
		ZKUpdateUtil.setHflex(formHost, "1");
		ZKUpdateUtil.setVflex(formHost, "1");
		shell.appendChild(formHost);
	}

	/**
	 * Reparent the live {@code ADTabpanel} form into the drawer and display the current record.
	 */
	public void openWithLiveForm(Component form, Component originalParent, GridTab gridTab) {
		if (form == null)
			return;
		if (this.mountedForm != form) {
			this.mountedForm = form;
			this.originalFormParent = originalParent;
		}
		if (form.getParent() != formHost) {
			formHost.appendChild(form);
		}
		form.setVisible(true);
		updateTitle(gridTab);
		setVisible(true);
	}

	/**
	 * Update header title from the current {@link GridTab} record.
	 */
	public void updateTitle(GridTab gridTab) {
		if (gridTab == null) {
			titleLabel.setValue("");
			return;
		}
		StringBuilder sb = new StringBuilder();
		for (GridField f : gridTab.getFields()) {
			if (f != null && org.idempiere.view.SavedViewQueryCompiler.isIdentifier(f) && f.getValue() != null) {
				if (sb.length() > 0)
					sb.append(" - ");
				sb.append(f.getValue());
			}
		}
		if (sb.length() == 0 && gridTab.getRecord_ID() > 0) {
			sb.append(gridTab.getName()).append(" #").append(gridTab.getRecord_ID());
		}
		titleLabel.setValue(Util.isEmpty(sb.toString(), true) ? gridTab.getName() : sb.toString());
	}

	/**
	 * Return the live {@code form} component back to its original {@code ADTabpanel} container.
	 */
	public void restoreLiveForm() {
		if (mountedForm != null && originalFormParent != null && mountedForm.getParent() == formHost) {
			originalFormParent.appendChild(mountedForm);
		}
		setVisible(false);
	}

	public boolean isOpen() {
		return isVisible();
	}
}
