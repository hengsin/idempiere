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
package org.idempiere.test.jasper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.util.Collections;
import java.util.List;
import java.util.Properties;
import java.util.UUID;

import org.adempiere.report.jasper.JasperReportHelper;
import org.adempiere.report.jasper.JasperReportHelper.ExtractedParameter;
import org.adempiere.report.jasper.JasperReportHelper.StagedFile;
import org.adempiere.report.jasper.JasperReportHelper.SyncResult;
import org.adempiere.report.jasper.JasperReportHelper.VerificationResult;
import org.compiere.model.MProcess;
import org.compiere.model.MProcessPara;
import org.compiere.util.DisplayType;
import org.compiere.util.Env;
import org.compiere.util.Language;
import org.idempiere.test.AbstractTestCase;
import org.idempiere.test.LoginDetails;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

/**
 * Integration tests for {@link JasperReportHelper}: bundle discovery, verification/compilation,
 * parameter extraction (built-in exclusion, range-pair merging, AD_Element matching),
 * and non-destructive {@code AD_Process_Para} synchronization.
 */
public class JasperReportHelperTest extends AbstractTestCase {

	private static final String SAMPLE_JRXML = """
			<?xml version="1.0" encoding="UTF-8"?>
			<jasperReport xmlns="http://jasperreports.sourceforge.net/jasperreports"
			              name="TestSalesSummary" pageWidth="595" pageHeight="842" columnWidth="555"
			              leftMargin="20" rightMargin="20" topMargin="20" bottomMargin="20">
			    <parameter name="RECORD_ID" class="java.lang.Integer"/>
			    <parameter name="AD_PINSTANCE_ID" class="java.lang.Integer"/>
			    <parameter name="SUBREPORT_DIR" class="java.lang.String" isForPrompting="false"/>
			    <parameter name="C_BPartner_ID" class="java.lang.Integer"/>
			    <parameter name="DateAcct1" class="java.sql.Timestamp"/>
			    <parameter name="DateAcct2" class="java.sql.Timestamp"/>
			    <parameter name="IsSOTrx" class="java.lang.Boolean">
			        <defaultValueExpression><![CDATA[Boolean.TRUE]]></defaultValueExpression>
			    </parameter>
			    <parameter name="CustomNote" class="java.lang.String">
			        <defaultValueExpression><![CDATA["DefaultNote"]]></defaultValueExpression>
			    </parameter>
			    <detail>
			        <band height="20"/>
			    </detail>
			</jasperReport>
			""";

	@Override
	protected LoginDetails newLoginDetails(TestInfo testInfo) {
		return new LoginDetails(0, 0, 0, 0, 0, new Timestamp(System.currentTimeMillis()),
				Language.getLanguage("en_US"));
	}

	@Test
	public void testBundleDiscoveryAndVerification() {
		List<String> bundleReports = JasperReportHelper.listBundleReports("org.idempiere.test", false);
		assertTrue(bundleReports.stream().anyMatch(p -> p.endsWith("AR_Invoice_Bundle.jrxml")),
				"Should discover AR_Invoice_Bundle.jrxml in org.idempiere.test bundle");

		VerificationResult result = JasperReportHelper.verify(
				Env.getCtx(), null, "bundle:org.idempiere.test:/AR_Invoice_Bundle.jrxml",
				Collections.emptyList(), false);
		assertTrue(result.isSuccess(), "AR_Invoice_Bundle.jrxml should resolve and compile: " + result.getErrors());
		assertEquals(0, result.getParameters().size(),
				"AR_Invoice_Bundle.jrxml only declares built-in parameters (RECORD_ID, SUBREPORT_DIR, CURRENT_LANG)");
	}

	@Test
	public void testExtractParametersAndNonDestructiveSync() {
		Properties ctx = Env.getCtx();
		StagedFile staged = new StagedFile("TestSalesSummary.jrxml", SAMPLE_JRXML.getBytes(StandardCharsets.UTF_8));

		VerificationResult vr = JasperReportHelper.verify(
				ctx, null, "attachment:TestSalesSummary.jrxml", List.of(staged), false);
		assertTrue(vr.isSuccess(), "Sample JRXML must compile cleanly: " + vr.getErrors());
		assertEquals("TestSalesSummary", vr.getReportName());

		List<ExtractedParameter> params = vr.getParameters();
		assertEquals(4, params.size(), "Built-in params excluded and DateAcct1/2 merged into 1 range param");

		ExtractedParameter bp = findParam(params, "C_BPartner_ID");
		assertNotNull(bp, "C_BPartner_ID should be extracted");
		assertEquals(DisplayType.Search, bp.getAD_Reference_ID(), "C_BPartner_ID should map to Search reference");
		assertTrue(bp.getAD_Element_ID() > 0, "C_BPartner_ID should match AD_Element");
		assertFalse(bp.isRange());

		ExtractedParameter dateAcct = findParam(params, "DateAcct");
		assertNotNull(dateAcct, "DateAcct1/DateAcct2 should merge into DateAcct");
		assertTrue(dateAcct.isRange(), "Merged DateAcct should have IsRange=true");
		assertEquals(DisplayType.Date, dateAcct.getAD_Reference_ID());

		ExtractedParameter isSoTrx = findParam(params, "IsSOTrx");
		assertNotNull(isSoTrx, "IsSOTrx should be extracted");
		assertEquals(DisplayType.YesNo, isSoTrx.getAD_Reference_ID());
		assertEquals("Y", isSoTrx.getDefaultValue());

		ExtractedParameter customNote = findParam(params, "CustomNote");
		assertNotNull(customNote, "CustomNote should be extracted");
		assertEquals(DisplayType.String, customNote.getAD_Reference_ID());
		assertEquals("DefaultNote", customNote.getDefaultValue());

		// Save MProcess and sync parameters
		MProcess process = new MProcess(ctx, 0, getTrxName());
		process.setValue("TestJasperSync_" + UUID.randomUUID().toString().substring(0, 8));
		process.setName("Test Jasper Sync");
		process.setJasperReport("attachment:TestSalesSummary.jrxml");
		process.saveEx();

		SyncResult firstSync = JasperReportHelper.syncParameters(ctx, process, params, false, getTrxName());
		assertEquals(4, firstSync.getAdded(), "All 4 parameters should be added on first sync");
		assertEquals(0, firstSync.getUpdated());

		// Re-sync without updateExisting must not duplicate or overwrite existing parameters
		MProcess reloaded = new MProcess(ctx, process.getAD_Process_ID(), getTrxName());
		MProcessPara existingNote = reloaded.getParameter("CustomNote");
		assertNotNull(existingNote);
		existingNote.setName("Customized Note Label");
		existingNote.saveEx(getTrxName());

		SyncResult secondSync = JasperReportHelper.syncParameters(ctx, reloaded, params, false, getTrxName());
		assertEquals(0, secondSync.getAdded(), "No duplicate parameters should be added on second sync");
		assertEquals(0, secondSync.getUpdated());

		MProcess afterSecond = new MProcess(ctx, process.getAD_Process_ID(), getTrxName());
		assertEquals("Customized Note Label", afterSecond.getParameter("CustomNote").getName(),
				"Existing parameter label must be preserved on non-destructive sync");
	}

	private static ExtractedParameter findParam(List<ExtractedParameter> list, String columnName) {
		for (ExtractedParameter ep : list) {
			if (columnName.equals(ep.getColumnName()))
				return ep;
		}
		return null;
	}
}
