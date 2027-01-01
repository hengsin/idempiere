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
 * - Heng Sin Low                                                      *
 **********************************************************************/
package org.adempiere.webui.jasper;

import java.util.Collections;

import org.adempiere.report.jasper.JasperReportHelper;
import org.adempiere.report.jasper.JasperReportHelper.SyncResult;
import org.adempiere.report.jasper.JasperReportHelper.VerificationResult;
import org.adempiere.webui.action.IAction;
import org.adempiere.webui.adwindow.ADWindow;
import org.adempiere.webui.adwindow.ADWindowContent;
import org.adempiere.webui.apps.AEnv;
import org.adempiere.webui.component.ConfirmPanel;
import org.adempiere.webui.component.Window;
import org.adempiere.webui.window.Dialog;
import org.compiere.model.GridTab;
import org.compiere.model.MProcess;
import org.compiere.util.Env;
import org.compiere.util.Util;
import org.osgi.service.component.annotations.Component;
import org.zkoss.zul.Vlayout;

/**
 * Toolbar action on the Report &amp; Process window to inspect the current Jasper Report
 * and interactively synchronize its parameters into {@code AD_Process_Para}.
 */
@Component(name = "org.adempiere.webui.jasper.SyncJasperParametersAction", service = { IAction.class })
public class SyncJasperParametersAction implements IAction {

	public SyncJasperParametersAction() {
	}

	@Override
	public void execute(Object target) {
		if (!(target instanceof ADWindow adwindow))
			return;
		ADWindowContent content = adwindow.getADWindowContent();
		GridTab gridTab = content.getADTab().getADTabpanel(0).getGridTab();
		if (!MProcess.Table_Name.equals(gridTab.getTableName()) || gridTab.getRecord_ID() <= 0) {
			Dialog.warn(content.getWindowNo(), "SaveRecordFirst");
			return;
		}

		MProcess process = new MProcess(Env.getCtx(), gridTab.getRecord_ID(), null);
		if (Util.isEmpty(process.getJasperReport(), true)) {
			Dialog.warn(content.getWindowNo(), JasperReportHelper.getMessage(Env.getCtx(),
					"JasperReportMissingFileName", "Missing report file name in \"{0}\".", process.getName()));
			return;
		}

		VerificationResult verification = JasperReportHelper.verify(
				Env.getCtx(), process, process.getJasperReport(), Collections.emptyList(), true);
		if (!verification.isSuccess()) {
			Dialog.error(content.getWindowNo(), "Error", String.join("\n", verification.getErrors()));
			return;
		}

		Window modal = new Window();
		modal.setTitle("Sync Jasper Parameters - " + process.getName());
		modal.setWidth("880px");
		modal.setClosable(true);
		modal.setSizable(true);
		modal.setBorder("normal");
		modal.setAttribute(Window.MODE_KEY, Window.MODE_HIGHLIGHTED);

		Vlayout layout = new Vlayout();
		layout.setWidth("100%");
		layout.setSpacing("8px");
		layout.setStyle("padding: 8px;");

		WJasperReportParamPanel paramPanel = new WJasperReportParamPanel();
		paramPanel.setParameters(verification.getParameters());
		layout.appendChild(paramPanel);

		ConfirmPanel confirmPanel = new ConfirmPanel(true);
		confirmPanel.addActionListener(e -> {
			if (ConfirmPanel.A_OK.equals(e.getTarget().getId())) {
				boolean updateExisting = paramPanel.hasSelectedExistingParameters();
				SyncResult sr = JasperReportHelper.syncParameters(
						Env.getCtx(), process, paramPanel.getEditedParameters(), updateExisting, null);
				modal.detach();
				content.getADTab().getSelectedTabpanel().query(false, 0, 0);
				Dialog.info(content.getWindowNo(), JasperReportHelper.getMessage(Env.getCtx(),
						"JasperReportSyncParamsSuccess",
						"Synchronized Jasper parameters: {0} added, {1} updated, {2} skipped.",
						sr.getAdded(), sr.getUpdated(), sr.getSkipped()));
			} else {
				modal.detach();
			}
		});
		layout.appendChild(confirmPanel);
		modal.appendChild(layout);
		AEnv.showWindow(modal);
	}
}
