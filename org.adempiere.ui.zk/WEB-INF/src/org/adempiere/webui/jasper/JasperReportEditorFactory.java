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

import org.adempiere.webui.editor.IEditorConfiguration;
import org.adempiere.webui.editor.WEditor;
import org.adempiere.webui.factory.IEditorFactory;
import org.compiere.model.GridField;
import org.compiere.model.GridTab;
import org.compiere.model.MColumn;
import org.compiere.model.MProcess;
import org.compiere.util.Env;
import org.osgi.service.component.annotations.Component;

/**
 * Field editor factory binding {@link WJasperReportEditor} to {@code AD_Process.JasperReport}
 * while preserving the column's String display type for full backward compatibility.
 */
@Component(name = "org.adempiere.webui.jasper.JasperReportEditorFactory",
		service = { IEditorFactory.class },
		immediate = true,
		property = { "service.ranking:Integer=1" })
public class JasperReportEditorFactory implements IEditorFactory {

	public JasperReportEditorFactory() {
	}

	@Override
	public WEditor getEditor(GridTab gridTab, GridField gridField, boolean tableEditor) {
		return getEditor(gridTab, gridField, tableEditor, null);
	}

	@Override
	public WEditor getEditor(GridTab gridTab, GridField gridField, boolean tableEditor,
			IEditorConfiguration editorConfiguration) {
		if (gridField == null || !MProcess.COLUMNNAME_JasperReport.equals(gridField.getColumnName()))
			return null;

		if (isProcessTable(gridTab, gridField)) {
			return new WJasperReportEditor(gridTab, gridField, tableEditor, editorConfiguration);
		}
		return null;
	}

	private boolean isProcessTable(GridTab gridTab, GridField gridField) {
		GridTab effectiveTab = gridTab != null ? gridTab : gridField.getGridTab();
		if (effectiveTab != null) {
			return MProcess.Table_Name.equals(effectiveTab.getTableName());
		}
		if (gridField.getAD_Column_ID() > 0) {
			MColumn col = MColumn.get(Env.getCtx(), gridField.getAD_Column_ID());
			if (col != null && col.getAD_Table_ID() == MProcess.Table_ID)
				return true;
		}
		return false;
	}
}
