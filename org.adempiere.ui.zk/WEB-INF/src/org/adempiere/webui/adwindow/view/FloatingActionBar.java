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
import java.util.List;

import org.adempiere.webui.adwindow.ADTabpanel;
import org.adempiere.webui.adwindow.AbstractADWindowContent;
import org.adempiere.webui.adwindow.ProcessButtonPopup;
import org.adempiere.webui.component.Button;
import org.adempiere.webui.component.Label;
import org.compiere.util.Env;
import org.compiere.util.Msg;
import org.zkoss.zk.ui.event.Events;
import org.zkoss.zul.Div;
import org.zkoss.zul.Hlayout;
import org.zkoss.zul.Span;

/**
 * Unified sticky bottom action bar displayed when 1+ rows are selected in Table view.
 * Surfaces tab processes, DocAction, Report, Export, and Delete in one contextual bar.
 */
public class FloatingActionBar extends Div {

	private static final long serialVersionUID = 1L;

	private final IViewDataSource dataSource;
	private final ADTabpanel tabPanel;
	private final AbstractADWindowContent windowPanel;
	private final Label countLabel;
	private final Button btnProcesses;
	private final Button btnDelete;

	public FloatingActionBar(IViewDataSource dataSource, ADTabpanel tabPanel, AbstractADWindowContent windowPanel) {
		this.dataSource = dataSource;
		this.tabPanel = tabPanel;
		this.windowPanel = windowPanel;

		setSclass("floating-action-bar");
		setVisible(false);

		Hlayout row = new Hlayout();
		row.setValign("middle");
		row.setSpacing("8px");
		row.setSclass("floating-action-bar-inner");
		appendChild(row);

		countLabel = new Label();
		countLabel.setSclass("floating-action-count");
		row.appendChild(countLabel);

		Span sep = new Span();
		sep.setSclass("floating-action-sep");
		row.appendChild(sep);

		btnProcesses = new Button(Msg.getMsg(Env.getCtx(), "Process"));
		btnProcesses.setIconSclass("z-icon-cog");
		btnProcesses.setSclass("floating-action-btn");
		btnProcesses.addEventListener(Events.ON_CLICK, e -> openProcessesPopup());
		row.appendChild(btnProcesses);

		Button btnReport = new Button(Msg.getMsg(Env.getCtx(), "Report"));
		btnReport.setIconSclass("z-icon-print");
		btnReport.setSclass("floating-action-btn");
		btnReport.addEventListener(Events.ON_CLICK, e -> {
			if (windowPanel != null)
				windowPanel.onReport();
		});
		row.appendChild(btnReport);

		Button btnExport = new Button(Msg.getMsg(Env.getCtx(), "Export"));
		btnExport.setIconSclass("z-icon-download");
		btnExport.setSclass("floating-action-btn");
		btnExport.addEventListener(Events.ON_CLICK, e -> {
			if (windowPanel != null)
				windowPanel.onExport();
		});
		row.appendChild(btnExport);

		btnDelete = new Button(Msg.getMsg(Env.getCtx(), "Delete"));
		btnDelete.setIconSclass("z-icon-trash");
		btnDelete.setSclass("floating-action-btn floating-action-danger");
		btnDelete.setVisible(dataSource.isAllowDelete());
		btnDelete.addEventListener(Events.ON_CLICK, e -> {
			if (windowPanel != null)
				windowPanel.onDelete();
		});
		row.appendChild(btnDelete);

		Button btnClear = new Button(Msg.getMsg(Env.getCtx(), "Reset"));
		btnClear.setSclass("floating-action-clear-btn");
		btnClear.addEventListener(Events.ON_CLICK, e -> dataSource.clearSelection());
		row.appendChild(btnClear);
	}

	public void updateSelectionCount(int count) {
		if (count <= 0) {
			setVisible(false);
			return;
		}
		countLabel.setValue(Msg.getMsg(Env.getCtx(), "SelectedCount", new Object[] { count }));
		List<org.zkoss.zul.Button> procButtons = collectProcessButtons();
		btnProcesses.setVisible(!procButtons.isEmpty());
		btnDelete.setVisible(dataSource.isAllowDelete());
		setVisible(true);
	}

	private void openProcessesPopup() {
		List<org.zkoss.zul.Button> buttons = collectProcessButtons();
		if (buttons.isEmpty())
			return;
		ProcessButtonPopup popup = new ProcessButtonPopup();
		popup.render(buttons);
		popup.setPage(getPage());
		popup.open(btnProcesses, "before_start");
	}

	private List<org.zkoss.zul.Button> collectProcessButtons() {
		List<org.zkoss.zul.Button> list = new ArrayList<>();
		if (tabPanel == null)
			return list;
		List<org.zkoss.zul.Button> buttons = tabPanel.getToolbarButtons();
		if (buttons != null) {
			for (org.zkoss.zul.Button btn : buttons) {
				if (btn != null && btn.isVisible()) {
					list.add(btn);
				}
			}
		}
		return list;
	}
}
