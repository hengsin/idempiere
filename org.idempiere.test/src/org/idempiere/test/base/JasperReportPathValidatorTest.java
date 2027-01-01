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
package org.idempiere.test.base;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.compiere.util.JasperReportPathValidator;
import org.compiere.util.JasperReportPathValidator.ParsedEntry;
import org.compiere.util.JasperReportPathValidator.SourceType;
import org.compiere.util.JasperReportPathValidator.ValidationResult;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link JasperReportPathValidator}.
 */
public class JasperReportPathValidatorTest {

	@Test
	public void testEmptyAndNullAllowed() {
		assertTrue(JasperReportPathValidator.validate(null).isValid());
		assertTrue(JasperReportPathValidator.validate("").isValid());
		assertTrue(JasperReportPathValidator.validate("   ").isValid());
	}

	@Test
	public void testValidSchemes() {
		ValidationResult att = JasperReportPathValidator.validate("attachment:AR_Invoice.jrxml");
		assertTrue(att.isValid(), "attachment: should be valid");
		assertEquals(1, att.getEntries().size());
		assertEquals(SourceType.ATTACHMENT, att.getEntries().get(0).getSourceType());
		assertEquals("AR_Invoice.jrxml", att.getEntries().get(0).getPath());

		ValidationResult bundleWithName = JasperReportPathValidator.validate("bundle:org.idempiere.test:/AR_Invoice_Bundle.jrxml");
		assertTrue(bundleWithName.isValid(), "bundle: with symbolic name should be valid");
		assertEquals(SourceType.BUNDLE, bundleWithName.getEntries().get(0).getSourceType());
		assertEquals("org.idempiere.test", bundleWithName.getEntries().get(0).getBundleSymbolicName());
		assertEquals("/AR_Invoice_Bundle.jrxml", bundleWithName.getEntries().get(0).getPath());

		ValidationResult bundleDefault = JasperReportPathValidator.validate("bundle:reports/MyReport.jasper");
		assertTrue(bundleDefault.isValid(), "bundle: without symbolic name should be valid");
		assertNull(bundleDefault.getEntries().get(0).getBundleSymbolicName());

		ValidationResult resource = JasperReportPathValidator.validate("resource:org.idempiere.test:org/idempiere/test/jasper/AR_Invoice.jrxml");
		assertTrue(resource.isValid(), "resource: with symbolic name should be valid");
		assertEquals(SourceType.RESOURCE, resource.getEntries().get(0).getSourceType());
		assertEquals("org.idempiere.test", resource.getEntries().get(0).getBundleSymbolicName());

		ValidationResult fileUri = JasperReportPathValidator.validate("file:///tmp/reports/AR_Invoice.jrxml");
		assertTrue(fileUri.isValid(), "file:/// URI should be valid");
		assertEquals(SourceType.FILE_URI, fileUri.getEntries().get(0).getSourceType());

		ValidationResult absPath = JasperReportPathValidator.validate("/opt/idempiere/reports/AR_Invoice.jasper");
		assertTrue(absPath.isValid(), "Absolute path should be valid");
		assertEquals(SourceType.ABSOLUTE_PATH, absPath.getEntries().get(0).getSourceType());

		ValidationResult relPath = JasperReportPathValidator.validate("sales/AR_Invoice.jrxml");
		assertTrue(relPath.isValid(), "Relative REPORT_HOME path should be valid");
		assertEquals(SourceType.RELATIVE_PATH, relPath.getEntries().get(0).getSourceType());

		ValidationResult https = JasperReportPathValidator.validate("https://reports.example.com/v1/invoice.jrxml?v=2");
		assertTrue(https.isValid(), "HTTPS URL with query string should be valid");
		assertEquals(SourceType.HTTP_URL, https.getEntries().get(0).getSourceType());

		ValidationResult localHttp = JasperReportPathValidator.validate("@#LocalHttpAddr@/reports/invoice.jrxml");
		assertTrue(localHttp.isValid(), "@#LocalHttpAddr@ token URL should be valid");
		assertEquals(SourceType.HTTP_URL, localHttp.getEntries().get(0).getSourceType());
	}

	@Test
	public void testMultiReportBatchPaths() {
		ValidationResult multi = JasperReportPathValidator.validate(
				"attachment:Part1.jrxml; bundle:org.idempiere.test:/AR_Invoice_Bundle.jrxml");
		assertTrue(multi.isValid(), "Semicolon-separated valid paths should be valid");
		assertEquals(2, multi.getEntries().size());
		assertEquals(SourceType.ATTACHMENT, multi.getEntries().get(0).getSourceType());
		assertEquals(SourceType.BUNDLE, multi.getEntries().get(1).getSourceType());
	}

	@Test
	public void testInvalidPathsRejected() {
		assertInvalid("attachment:", JasperReportPathValidator.MSG_MISSING_FILENAME);
		assertInvalid("attachment:folder/report.jrxml", JasperReportPathValidator.MSG_INVALID_PATH);
		assertInvalid("attachment:report.pdf", JasperReportPathValidator.MSG_INVALID_EXTENSION);
		assertInvalid("bundle:", JasperReportPathValidator.MSG_MISSING_FILENAME);
		assertInvalid("bundle::/report.jrxml", JasperReportPathValidator.MSG_INVALID_PATH);
		assertInvalid("bundle:org.test:../secret.jrxml", JasperReportPathValidator.MSG_INVALID_PATH);
		assertInvalid("resource:org.test:report.xml", JasperReportPathValidator.MSG_INVALID_EXTENSION);
		assertInvalid("ftp://example.com/report.jrxml", JasperReportPathValidator.MSG_UNSUPPORTED_SCHEME);
		assertInvalid("classpath:org/example/report.jrxml", JasperReportPathValidator.MSG_UNSUPPORTED_SCHEME);
		assertInvalid("http://example.com/", JasperReportPathValidator.MSG_MISSING_FILENAME);
		assertInvalid("https://example.com/report.html", JasperReportPathValidator.MSG_INVALID_EXTENSION);
		assertInvalid("file://host/path/report.jrxml", JasperReportPathValidator.MSG_INVALID_URI);
		assertInvalid("report1.jrxml;;report2.jrxml", JasperReportPathValidator.MSG_EMPTY_SEGMENT);
		assertInvalid("report1.jrxml;", JasperReportPathValidator.MSG_EMPTY_SEGMENT);
		assertInvalid("../escape.jrxml", JasperReportPathValidator.MSG_INVALID_PATH);
		assertInvalid(".jrxml", JasperReportPathValidator.MSG_INVALID_EXTENSION);
		assertInvalid("SourceJasper", JasperReportPathValidator.MSG_INVALID_EXTENSION);
	}

	@Test
	public void testFormatAndJoinRoundTrip() {
		List<ParsedEntry> entries = List.of(
				new ParsedEntry(SourceType.ATTACHMENT, null, null, "First.jrxml"),
				new ParsedEntry(SourceType.BUNDLE, null, "org.example.plugin", "/reports/Second.jasper")
		);
		String joined = JasperReportPathValidator.joinEntries(entries);
		assertEquals("attachment:First.jrxml;bundle:org.example.plugin:/reports/Second.jasper", joined);
		assertTrue(JasperReportPathValidator.validate(joined).isValid());
	}

	private void assertInvalid(String input, String expectedKey) {
		ValidationResult result = JasperReportPathValidator.validate(input);
		assertFalse(result.isValid(), "Expected invalid for: " + input);
		assertEquals(expectedKey, result.getMessageKey(), "Unexpected error key for: " + input);
		assertNotNull(result.getLocalizedMessage(null), "Fallback error message should be non-null");
	}
}
