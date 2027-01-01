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
package org.adempiere.report.jasper;

import java.util.Collections;

import org.adempiere.exceptions.AdempiereException;
import org.adempiere.report.jasper.JasperReportHelper.ExtractedParameter;
import org.adempiere.report.jasper.JasperReportHelper.SyncResult;
import org.adempiere.report.jasper.JasperReportHelper.VerificationResult;
import org.compiere.model.MProcess;
import org.compiere.model.MProcessPara;
import org.compiere.process.ProcessInfoParameter;
import org.compiere.process.SvrProcess;
import org.compiere.util.Util;

/**
 * Headless process to inspect a saved Jasper Report {@link MProcess} and synchronize
 * its user-defined report parameters into {@code AD_Process_Para}.
 */
public class SyncJasperParameters extends SvrProcess {

	private boolean p_isOverwriteExisting = false;

	@Override
	protected void prepare() {
		for (ProcessInfoParameter para : getParameter()) {
			String name = para.getParameterName();
			if ("IsOverwriteExisting".equals(name)) {
				p_isOverwriteExisting = para.getParameterAsBoolean();
			} else {
				MProcessPara.validateUnknownParameter(getProcessInfo().getAD_Process_ID(), para);
			}
		}
	}

	@Override
	protected String doIt() throws Exception {
		int processId = getRecord_ID();
		if (processId <= 0) {
			throw new AdempiereException("@NoRecordSelected@");
		}
		MProcess process = new MProcess(getCtx(), processId, get_TrxName());
		if (process.getAD_Process_ID() <= 0) {
			throw new AdempiereException("@NotFound@ AD_Process_ID=" + processId);
		}
		if (Util.isEmpty(process.getJasperReport(), true)) {
			throw new AdempiereException(JasperReportHelper.getMessage(getCtx(),
					"JasperReportMissingFileName", "Missing report file name in \"{0}\".", process.getName()));
		}

		VerificationResult verification = JasperReportHelper.verify(
				getCtx(), process, process.getJasperReport(), Collections.emptyList(), true);
		if (!verification.isSuccess()) {
			throw new AdempiereException(String.join("; ", verification.getErrors()));
		}

		if (p_isOverwriteExisting) {
			for (ExtractedParameter ep : verification.getParameters()) {
				if (ep.isForPrompting())
					ep.setSelected(true);
			}
		}

		SyncResult sync = JasperReportHelper.syncParameters(
				getCtx(), process, verification.getParameters(), p_isOverwriteExisting, get_TrxName());

		return JasperReportHelper.getMessage(getCtx(), "JasperReportSyncParamsSuccess",
				"Synchronized Jasper parameters: {0} added, {1} updated, {2} skipped.",
				sync.getAdded(), sync.getUpdated(), sync.getSkipped());
	}
}
