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

import org.adempiere.webui.action.IAction;
import org.adempiere.webui.adwindow.ADWindow;
import org.adempiere.webui.adwindow.ADWindowContent;
import org.adempiere.webui.apps.AEnv;
import org.adempiere.webui.apps.form.WJasperReportWizard;
import org.adempiere.webui.component.Window;
import org.compiere.model.GridTab;
import org.compiere.model.MProcess;
import org.compiere.util.Util;
import org.osgi.service.component.annotations.Component;

/**
 * Toolbar action on the Report &amp; Process window launching {@link WJasperReportWizard}
 * pre-loaded with the active Jasper Report process (or blank to create a new one).
 */
@Component(name = "org.adempiere.webui.jasper.ConfigureJasperReportAction", service = { IAction.class })
public class ConfigureJasperReportAction implements IAction {

	public ConfigureJasperReportAction() {
	}

	@Override
	public void execute(Object target) {
		if (!(target instanceof ADWindow adwindow))
			return;
		ADWindowContent content = adwindow.getADWindowContent();
		GridTab gridTab = content.getADTab().getADTabpanel(0).getGridTab();

		int existingProcessId = 0;
		if (MProcess.Table_Name.equals(gridTab.getTableName()) && gridTab.getRecord_ID() > 0) {
			String jr = gridTab.get_ValueAsString(MProcess.COLUMNNAME_JasperReport);
			if (!Util.isEmpty(jr, true)) {
				existingProcessId = gridTab.getRecord_ID();
			}
		}

		WJasperReportWizard wizard = new WJasperReportWizard(existingProcessId, savedProcessId -> {
			gridTab.dataRefreshAll();
		});
		wizard.setAttribute(Window.MODE_KEY, Window.MODE_HIGHLIGHTED);
		wizard.setWidth("920px");
		wizard.setHeight("680px");
		wizard.setClosable(true);
		wizard.setSizable(true);
		wizard.setBorder("normal");
		AEnv.showWindow(wizard);
	}
}
