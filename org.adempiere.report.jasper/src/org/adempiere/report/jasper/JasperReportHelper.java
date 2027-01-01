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

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.net.URLConnection;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.logging.Level;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.adempiere.util.ProcessUtil;
import org.compiere.model.MAttachment;
import org.compiere.model.MAttachmentEntry;
import org.compiere.model.MProcess;
import org.compiere.model.MProcessPara;
import org.compiere.model.MTable;
import org.compiere.model.M_Element;
import org.compiere.util.CLogger;
import org.compiere.util.DisplayType;
import org.compiere.util.Env;
import org.compiere.util.JasperReportPathValidator;
import org.compiere.util.JasperReportPathValidator.ParsedEntry;
import org.compiere.util.JasperReportPathValidator.SourceType;
import org.compiere.util.JasperReportPathValidator.ValidationResult;
import org.compiere.util.Msg;
import org.compiere.util.Util;
import org.osgi.framework.Bundle;
import org.osgi.framework.BundleContext;
import org.osgi.framework.wiring.BundleWiring;

import net.sf.jasperreports.engine.JRBand;
import net.sf.jasperreports.engine.JRChild;
import net.sf.jasperreports.engine.JRElementGroup;
import net.sf.jasperreports.engine.JRExpression;
import net.sf.jasperreports.engine.JRParameter;
import net.sf.jasperreports.engine.JRSection;
import net.sf.jasperreports.engine.JRSubreport;
import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.JasperReport;
import net.sf.jasperreports.engine.design.JasperDesign;
import net.sf.jasperreports.engine.util.JRLoader;
import net.sf.jasperreports.engine.xml.JRXmlLoader;

/**
 * Headless helper for Jasper Report resource discovery, test-resolution/compilation,
 * subreport checking, parameter extraction, and {@link MProcessPara} synchronization.
 */
public final class JasperReportHelper {

	private static final CLogger log = CLogger.getCLogger(JasperReportHelper.class);

	private static final int HTTP_TIMEOUT_MS = 5000;
	private static final int MAX_REPORT_HOME_FILES = 500;
	private static final Pattern SUBREPORT_FILE_PATTERN = Pattern.compile("\"([^\"]+\\.(?:jasper|jrxml))\"", Pattern.CASE_INSENSITIVE);
	private static final Pattern STRING_LITERAL_PATTERN = Pattern.compile("^\"((?:[^\"\\\\]|\\\\.)*)\"$");
	private static final Pattern NUMBER_LITERAL_PATTERN = Pattern.compile("^(?:new\\s+(?:java\\.math\\.)?BigDecimal\\s*\\(\\s*\"?(-?\\d+(?:\\.\\d+)?)\"?\\s*\\)|(?:Integer|Long)\\.valueOf\\s*\\(\\s*(-?\\d+)\\s*\\)|(-?\\d+(?:\\.\\d+)?)[lLdDfF]?)$");
	private static final Pattern BOOLEAN_LITERAL_PATTERN = Pattern.compile("^(?:Boolean\\.(TRUE|FALSE)|Boolean\\.valueOf\\s*\\(\\s*(true|false)\\s*\\)|(true|false))$", Pattern.CASE_INSENSITIVE);

	private static final Set<String> HIGH_VOLUME_SEARCH_TABLES = Set.of(
			"C_BPartner", "M_Product", "C_Order", "C_Invoice", "M_InOut", "C_Payment",
			"GL_Journal", "M_Movement", "M_Inventory", "C_Project", "A_Asset", "AD_User"
	);

	private static final Set<String> BUILTIN_PARAMS_UPPER;
	static {
		Set<String> set = new HashSet<>();
		for (String p : ReportStarter.BUILTIN_PARAMETERS) {
			set.add(p.toUpperCase(Locale.ROOT));
		}
		BUILTIN_PARAMS_UPPER = Collections.unmodifiableSet(set);
	}

	private JasperReportHelper() {
	}

	/**
	 * In-memory staged file (e.g. uploaded in the wizard before saving the {@link MProcess}).
	 */
	public static final class StagedFile {
		private final String fileName;
		private final byte[] data;

		public StagedFile(String fileName, byte[] data) {
			this.fileName = fileName;
			this.data = data;
		}

		public String getFileName() {
			return fileName;
		}

		public byte[] getData() {
			return data;
		}
	}

	/**
	 * Parameter candidate extracted from a JasperReport (.jrxml or .jasper).
	 */
	public static final class ExtractedParameter {
		private String columnName;
		private String name;
		private String description;
		private String help;
		private int adReferenceId;
		private int fieldLength;
		private String defaultValue;
		private boolean range;
		private boolean mandatory;
		private boolean forPrompting;
		private int seqNo;
		private int adElementId;
		private String javaTypeName;
		private boolean existsOnProcess;
		private boolean selected;

		public String getColumnName() {
			return columnName;
		}

		public void setColumnName(String columnName) {
			this.columnName = columnName;
		}

		public String getName() {
			return name;
		}

		public void setName(String name) {
			this.name = name;
		}

		public String getDescription() {
			return description;
		}

		public void setDescription(String description) {
			this.description = description;
		}

		public String getHelp() {
			return help;
		}

		public void setHelp(String help) {
			this.help = help;
		}

		public int getAD_Reference_ID() {
			return adReferenceId;
		}

		public void setAD_Reference_ID(int adReferenceId) {
			this.adReferenceId = adReferenceId;
		}

		public int getFieldLength() {
			return fieldLength;
		}

		public void setFieldLength(int fieldLength) {
			this.fieldLength = fieldLength;
		}

		public String getDefaultValue() {
			return defaultValue;
		}

		public void setDefaultValue(String defaultValue) {
			this.defaultValue = defaultValue;
		}

		public boolean isRange() {
			return range;
		}

		public void setRange(boolean range) {
			this.range = range;
		}

		public boolean isMandatory() {
			return mandatory;
		}

		public void setMandatory(boolean mandatory) {
			this.mandatory = mandatory;
		}

		public boolean isForPrompting() {
			return forPrompting;
		}

		public void setForPrompting(boolean forPrompting) {
			this.forPrompting = forPrompting;
		}

		public int getSeqNo() {
			return seqNo;
		}

		public void setSeqNo(int seqNo) {
			this.seqNo = seqNo;
		}

		public int getAD_Element_ID() {
			return adElementId;
		}

		public void setAD_Element_ID(int adElementId) {
			this.adElementId = adElementId;
		}

		public String getJavaTypeName() {
			return javaTypeName;
		}

		public void setJavaTypeName(String javaTypeName) {
			this.javaTypeName = javaTypeName;
		}

		public boolean isExistsOnProcess() {
			return existsOnProcess;
		}

		public void setExistsOnProcess(boolean existsOnProcess) {
			this.existsOnProcess = existsOnProcess;
		}

		public boolean isSelected() {
			return selected;
		}

		public void setSelected(boolean selected) {
			this.selected = selected;
		}
	}

	/**
	 * Result of verifying, compiling, and inspecting one or more Jasper report paths.
	 */
	public static final class VerificationResult {
		private boolean success;
		private String reportName;
		private final List<String> errors = new ArrayList<>();
		private final List<String> warnings = new ArrayList<>();
		private final List<ExtractedParameter> parameters = new ArrayList<>();
		private final List<String> detectedSubreports = new ArrayList<>();

		public boolean isSuccess() {
			return success;
		}

		public void setSuccess(boolean success) {
			this.success = success;
		}

		public String getReportName() {
			return reportName;
		}

		public void setReportName(String reportName) {
			this.reportName = reportName;
		}

		public List<String> getErrors() {
			return errors;
		}

		public List<String> getWarnings() {
			return warnings;
		}

		public List<ExtractedParameter> getParameters() {
			return parameters;
		}

		public List<String> getDetectedSubreports() {
			return detectedSubreports;
		}
	}

	/**
	 * Result of synchronizing extracted parameters into {@code AD_Process_Para}.
	 */
	public static final class SyncResult {
		private final int added;
		private final int updated;
		private final int skipped;

		public SyncResult(int added, int updated, int skipped) {
			this.added = added;
			this.updated = updated;
			this.skipped = skipped;
		}

		public int getAdded() {
			return added;
		}

		public int getUpdated() {
			return updated;
		}

		public int getSkipped() {
			return skipped;
		}
	}

	/**
	 * Return non-blocking cross-field warnings for a process configuration.
	 * @param ctx context
	 * @param process process model (may be null)
	 * @return list of localized warning messages
	 */
	public static List<String> getCrossFieldWarnings(Properties ctx, MProcess process) {
		if (process == null)
			return Collections.emptyList();
		return getCrossFieldWarnings(ctx, process.getClassname(), process.getAD_PrintFormat_ID(), process.getAD_ReportView_ID());
	}

	/**
	 * Return non-blocking cross-field warnings for given process field values.
	 * @param ctx context
	 * @param classname process Classname
	 * @param adPrintFormatId AD_PrintFormat_ID
	 * @param adReportViewId AD_ReportView_ID
	 * @return list of localized warning messages
	 */
	public static List<String> getCrossFieldWarnings(Properties ctx, String classname, int adPrintFormatId, int adReportViewId) {
		List<String> warnings = new ArrayList<>();
		if (ProcessUtil.JASPER_STARTER_CLASS.equals(classname)
				|| ProcessUtil.JASPER_STARTER_CLASS_DEPRECATED.equals(classname)) {
			warnings.add(getMessage(ctx, "JasperReportRedundantClassnameWarning",
					"Classname is set to ReportStarter, which is automatic when Jasper Report is filled and can be left blank."));
		}
		if (adPrintFormatId > 0 || adReportViewId > 0) {
			warnings.add(getMessage(ctx, "JasperReportConflictPrintFormatWarning",
					"Print Format or Report View is also set; Jasper Report takes precedence when executed."));
		}
		return warnings;
	}

	/**
	 * List attachment entry names on a saved {@link MProcess}.
	 * @param process process record
	 * @return list of entry names (report files first)
	 */
	public static List<String> listAttachments(MProcess process) {
		if (process == null || process.getAD_Process_ID() <= 0)
			return Collections.emptyList();
		MAttachment attachment = process.getAttachment(true);
		if (attachment == null)
			return Collections.emptyList();
		MAttachmentEntry[] entries = attachment.getEntries();
		if (entries == null || entries.length == 0)
			return Collections.emptyList();
		List<String> reports = new ArrayList<>();
		List<String> others = new ArrayList<>();
		for (MAttachmentEntry entry : entries) {
			if (entry == null || Util.isEmpty(entry.getName(), true))
				continue;
			if (JasperReportPathValidator.hasSupportedExtension(entry.getName()))
				reports.add(entry.getName());
			else
				others.add(entry.getName());
		}
		Collections.sort(reports, String.CASE_INSENSITIVE_ORDER);
		Collections.sort(others, String.CASE_INSENSITIVE_ORDER);
		List<String> result = new ArrayList<>(reports.size() + others.size());
		result.addAll(reports);
		result.addAll(others);
		return result;
	}

	/**
	 * List installed OSGi bundle symbolic names.
	 * @param onlyWithReports if true, return only bundles containing at least one .jrxml or .jasper file
	 * @return sorted list of bundle symbolic names
	 */
	public static List<String> listInstalledBundles(boolean onlyWithReports) {
		BundleContext bc = Activator.getBundleContext();
		if (bc == null)
			return Collections.emptyList();
		Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
		for (Bundle bundle : bc.getBundles()) {
			String symbolicName = bundle.getSymbolicName();
			if (Util.isEmpty(symbolicName, true))
				continue;
			if (!onlyWithReports || !listBundleReports(symbolicName, false).isEmpty()) {
				names.add(symbolicName);
			}
		}
		return new ArrayList<>(names);
	}

	/**
	 * Discover {@code .jrxml} and {@code .jasper} resources inside an OSGi bundle.
	 * @param symbolicName bundle symbolic name (when empty, defaults to {@code org.adempiere.report.jasper})
	 * @param classpathResource true for {@code resource:} paths (strips leading slash), false for {@code bundle:} paths
	 * @return sorted list of discovered report paths
	 */
	public static List<String> listBundleReports(String symbolicName, boolean classpathResource) {
		Bundle bundle = findBundle(symbolicName);
		if (bundle == null)
			return Collections.emptyList();
		Set<String> found = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
		collectBundleEntries(bundle, "*.jrxml", classpathResource, found);
		collectBundleEntries(bundle, "*.jasper", classpathResource, found);
		return new ArrayList<>(found);
	}

	private static void collectBundleEntries(Bundle bundle, String filePattern, boolean stripLeadingSlash, Set<String> out) {
		Enumeration<URL> entries = bundle.findEntries("/", filePattern, true);
		if (entries == null)
			return;
		while (entries.hasMoreElements()) {
			URL url = entries.nextElement();
			if (url == null)
				continue;
			String path = url.getPath();
			if (Util.isEmpty(path, true))
				continue;
			if (stripLeadingSlash) {
				while (path.startsWith("/"))
					path = path.substring(1);
				if (path.startsWith("bin/"))
					path = path.substring(4);
				else if (path.startsWith("target/classes/"))
					path = path.substring("target/classes/".length());
			}
			out.add(path);
		}
	}

	private static Bundle findBundle(String symbolicName) {
		BundleContext bc = Activator.getBundleContext();
		if (bc == null)
			return null;
		if (Util.isEmpty(symbolicName, true))
			return bc.getBundle();
		return Arrays.stream(bc.getBundles())
				.filter(b -> symbolicName.equals(b.getSymbolicName()))
				.findFirst()
				.orElse(null);
	}

	/**
	 * List {@code .jrxml} and {@code .jasper} files strictly under {@code REPORT_HOME}.
	 * Canonical path checks prevent symlink traversal outside {@code REPORT_HOME}.
	 * @return sorted list of relative paths using forward slashes
	 */
	public static List<String> listReportHomeFiles() {
		File reportHome = ReportStarter.getReportHome();
		if (reportHome == null || !reportHome.exists() || !reportHome.isDirectory())
			return Collections.emptyList();
		try {
			Path canonicalRoot = reportHome.toPath().toRealPath();
			List<String> files = new ArrayList<>();
			try (Stream<Path> walk = Files.walk(canonicalRoot, 6)) {
				walk.filter(Files::isRegularFile)
					.forEach(p -> {
						if (files.size() >= MAX_REPORT_HOME_FILES)
							return;
						try {
							Path real = p.toRealPath();
							if (!real.startsWith(canonicalRoot))
								return;
							String rel = canonicalRoot.relativize(real).toString().replace(File.separatorChar, '/');
							if (JasperReportPathValidator.hasSupportedExtension(rel))
								files.add(rel);
						} catch (IOException ignored) {
						}
					});
			}
			Collections.sort(files, String.CASE_INSENSITIVE_ORDER);
			return files;
		} catch (IOException e) {
			log.log(Level.WARNING, "Unable to list REPORT_HOME files", e);
			return Collections.emptyList();
		}
	}

	/**
	 * Verify syntax, resolve resources, test-compile {@code .jrxml} (or load {@code .jasper}),
	 * check subreports, and extract parameters for a JasperReport value.
	 * @param ctx context
	 * @param process optional saved or unsaved process (used for attachment lookup and existing param status)
	 * @param jasperReportPath JasperReport path string (may be semicolon-separated)
	 * @param stagedAttachments optional staged files not yet saved to {@link MAttachment}
	 * @param allowHttpCheck if true, performs a short-timeout HTTP/HTTPS fetch for web URLs; otherwise skips remote fetch with a warning
	 * @return detailed verification result
	 */
	public static VerificationResult verify(Properties ctx, MProcess process, String jasperReportPath,
			List<StagedFile> stagedAttachments, boolean allowHttpCheck) {
		VerificationResult result = new VerificationResult();
		ValidationResult syntax = JasperReportPathValidator.validate(jasperReportPath);
		if (!syntax.isValid()) {
			result.setSuccess(false);
			result.getErrors().add(syntax.getLocalizedMessage(ctx));
			return result;
		}
		if (syntax.getEntries().isEmpty()) {
			result.setSuccess(false);
			result.getErrors().add(getMessage(ctx, JasperReportPathValidator.MSG_MISSING_FILENAME,
					"Missing report file name in \"{0}\".", ""));
			return result;
		}

		if (process != null) {
			result.getWarnings().addAll(getCrossFieldWarnings(ctx, process));
		}

		Set<String> availableSupportingFiles = collectAvailableSupportingNames(process, stagedAttachments);
		Map<String, ExtractedParameter> mergedParams = new LinkedHashMap<>();
		Set<String> subreportNames = new LinkedHashSet<>();

		ClassLoader prevCl = Thread.currentThread().getContextClassLoader();
		ClassLoader jrCl = JasperReport.class.getClassLoader();
		try {
			if (jrCl != null && !jrCl.equals(prevCl))
				Thread.currentThread().setContextClassLoader(jrCl);

			for (ParsedEntry entry : syntax.getEntries()) {
				verifySingleEntry(ctx, process, entry, stagedAttachments, allowHttpCheck,
						availableSupportingFiles, mergedParams, subreportNames, result);
			}
		} finally {
			if (prevCl != null && !prevCl.equals(Thread.currentThread().getContextClassLoader()))
				Thread.currentThread().setContextClassLoader(prevCl);
		}

		// Mark existing parameters on process and assign sequence numbers
		Map<String, MProcessPara> existingByName = new HashMap<>();
		int maxSeqNo = 0;
		if (process != null && process.getAD_Process_ID() > 0) {
			for (MProcessPara existing : process.getParameters()) {
				existingByName.put(existing.getColumnName().toUpperCase(Locale.ROOT), existing);
				if (existing.getSeqNo() > maxSeqNo)
					maxSeqNo = existing.getSeqNo();
			}
		}

		int nextSeqNo = maxSeqNo + 10;
		for (ExtractedParameter ep : mergedParams.values()) {
			MProcessPara existing = existingByName.get(ep.getColumnName().toUpperCase(Locale.ROOT));
			if (existing != null) {
				ep.setExistsOnProcess(true);
				ep.setSelected(false);
				ep.setSeqNo(existing.getSeqNo());
			} else {
				ep.setExistsOnProcess(false);
				ep.setSelected(ep.isForPrompting());
				ep.setSeqNo(nextSeqNo);
				nextSeqNo += 10;
			}
			result.getParameters().add(ep);
		}

		result.getDetectedSubreports().addAll(subreportNames);
		result.setSuccess(result.getErrors().isEmpty());
		return result;
	}

	private static void verifySingleEntry(Properties ctx, MProcess process, ParsedEntry entry,
			List<StagedFile> stagedAttachments, boolean allowHttpCheck,
			Set<String> availableSupportingFiles,
			Map<String, ExtractedParameter> mergedParams,
			Set<String> subreportNames,
			VerificationResult result) {
		String raw = entry.getRawSegment();
		if (entry.getSourceType() == SourceType.HTTP_URL && !allowHttpCheck) {
			result.getWarnings().add("HTTP/HTTPS reachability check is skipped until you click Test: " + raw);
			return;
		}

		byte[] content = null;
		File baseDir = null;
		String fileName = extractFileName(entry);

		try {
			switch (entry.getSourceType()) {
				case ATTACHMENT: {
					content = findAttachmentBytes(process, stagedAttachments, entry.getPath());
					if (content == null) {
						result.getErrors().add(getMessage(ctx, "JasperReportResourceNotFoundWarning",
								"Report resource could not be resolved right now: {0}.", raw));
						return;
					}
					break;
				}
				case BUNDLE: {
					Bundle bundle = findBundle(entry.getBundleSymbolicName());
					if (bundle == null) {
						result.getErrors().add("OSGi bundle not found: " + entry.getBundleSymbolicName());
						return;
					}
					URL url = resolveBundleUrl(bundle, entry.getPath());
					if (url == null) {
						result.getErrors().add(getMessage(ctx, "JasperReportResourceNotFoundWarning",
								"Report resource could not be resolved right now: {0}.", raw));
						return;
					}
					content = readAllBytes(url);
					break;
				}
				case RESOURCE: {
					URL url = resolveClassResourceUrl(entry.getBundleSymbolicName(), entry.getPath());
					if (url == null) {
						result.getErrors().add(getMessage(ctx, "JasperReportResourceNotFoundWarning",
								"Report resource could not be resolved right now: {0}.", raw));
						return;
					}
					content = readAllBytes(url);
					break;
				}
				case FILE_URI: {
					File file = new File(new URI(raw));
					if (!file.exists() || !file.isFile()) {
						result.getErrors().add(getMessage(ctx, "JasperReportResourceNotFoundWarning",
								"Report resource could not be resolved right now: {0}.", raw));
						return;
					}
					baseDir = file.getParentFile();
					content = Files.readAllBytes(file.toPath());
					break;
				}
				case ABSOLUTE_PATH: {
					File file = new File(raw);
					if (!file.exists() || !file.isFile()) {
						result.getErrors().add(getMessage(ctx, "JasperReportResourceNotFoundWarning",
								"Report resource could not be resolved right now: {0}.", raw));
						return;
					}
					baseDir = file.getParentFile();
					content = Files.readAllBytes(file.toPath());
					break;
				}
				case RELATIVE_PATH: {
					File reportHome = ReportStarter.getReportHome();
					File file = new File(reportHome, raw);
					if (!file.exists() || !file.isFile()) {
						result.getErrors().add(getMessage(ctx, "JasperReportResourceNotFoundWarning",
								"Report resource could not be resolved right now: {0}.",
								file.getAbsolutePath()));
						return;
					}
					baseDir = file.getParentFile();
					content = Files.readAllBytes(file.toPath());
					break;
				}
				case HTTP_URL: {
					String resolvedUrl = raw;
					if (resolvedUrl.startsWith(JasperReportPathValidator.LOCAL_HTTP_ADDR_TOKEN)) {
						String localAddr = Env.getContext(ctx != null ? ctx : Env.getCtx(), Env.LOCAL_HTTP_ADDRESS);
						if (Util.isEmpty(localAddr, true)) {
							result.getWarnings().add("Cannot resolve @#LocalHttpAddr@ outside an active web session: " + raw);
							return;
						}
						resolvedUrl = resolvedUrl.replace(JasperReportPathValidator.LOCAL_HTTP_ADDR_TOKEN, localAddr);
					}
					content = downloadHttpWithTimeout(resolvedUrl);
					if (content == null) {
						result.getErrors().add(getMessage(ctx, "JasperReportResourceNotFoundWarning",
								"Report resource could not be resolved right now: {0}.", resolvedUrl));
						return;
					}
					break;
				}
			}

			// Compile .jrxml or load .jasper
			JasperReport compiled;
			boolean isJrxml = fileName.toLowerCase(Locale.ROOT).endsWith(JasperReportPathValidator.EXT_JRXML);
			if (isJrxml) {
				try (InputStream is = new ByteArrayInputStream(content)) {
					JasperDesign design = JRXmlLoader.load(is);
					JasperCompileManager compiler = JasperCompileManager.getInstance(ReportStarter.getJasperReportsContext());
					compiled = compiler.compile(design);
				}
			} else {
				try (InputStream is = new ByteArrayInputStream(content)) {
					Object loaded = JRLoader.loadObject(is);
					if (!(loaded instanceof JasperReport)) {
						result.getErrors().add("File is not a valid compiled JasperReport: " + raw);
						return;
					}
					compiled = (JasperReport) loaded;
				}
			}

			if (Util.isEmpty(result.getReportName(), true) && !Util.isEmpty(compiled.getName(), true)) {
				result.setReportName(compiled.getName());
			}

			// Detect subreports and verify availability where possible
			Set<String> entrySubreports = extractSubreportReferences(compiled);
			subreportNames.addAll(entrySubreports);
			checkSubreports(entry, baseDir, entrySubreports, availableSupportingFiles, result);

			// Extract parameters
			List<ExtractedParameter> extracted = extractParameters(ctx, compiled, availableSupportingFiles);
			for (ExtractedParameter ep : extracted) {
				mergedParams.putIfAbsent(ep.getColumnName().toUpperCase(Locale.ROOT), ep);
			}
		} catch (Exception e) {
			log.log(Level.WARNING, "Jasper verification failed for " + raw, e);
			String detail = e.getLocalizedMessage();
			if (e.getCause() != null && !Util.isEmpty(e.getCause().getLocalizedMessage(), true)) {
				detail = detail + " -> " + e.getCause().getLocalizedMessage();
			}
			result.getErrors().add(raw + ": " + detail);
		}
	}

	private static URL resolveBundleUrl(Bundle bundle, String resourcePath) {
		String normalized = resourcePath;
		String parentPath = "/";
		String fileName = normalized;
		if (normalized.lastIndexOf('/') > 0) {
			parentPath = normalized.startsWith("/")
					? normalized.substring(0, normalized.lastIndexOf('/'))
					: "/" + normalized.substring(0, normalized.lastIndexOf('/'));
			fileName = normalized.substring(normalized.lastIndexOf('/') + 1);
		} else if (normalized.startsWith("/")) {
			fileName = normalized.substring(1);
		}
		Enumeration<URL> entries = bundle.findEntries(parentPath, fileName, false);
		return (entries != null && entries.hasMoreElements()) ? entries.nextElement() : null;
	}

	private static URL resolveClassResourceUrl(String bundleSymbolicName, String resourcePath) {
		ClassLoader cl = null;
		if (!Util.isEmpty(bundleSymbolicName, true)) {
			Bundle bundle = findBundle(bundleSymbolicName);
			if (bundle != null) {
				BundleWiring wiring = bundle.adapt(BundleWiring.class);
				if (wiring != null)
					cl = wiring.getClassLoader();
			}
		} else {
			cl = ClassResourceLoader.class.getClassLoader();
		}
		return cl != null ? cl.getResource(resourcePath) : null;
	}

	private static byte[] readAllBytes(URL url) throws IOException {
		try (InputStream is = url.openStream()) {
			return is != null ? is.readAllBytes() : null;
		}
	}

	private static byte[] downloadHttpWithTimeout(String urlString) throws IOException {
		URL url = URI.create(urlString).toURL();
		URLConnection conn = url.openConnection();
		conn.setConnectTimeout(HTTP_TIMEOUT_MS);
		conn.setReadTimeout(HTTP_TIMEOUT_MS);
		if (conn instanceof HttpURLConnection http) {
			http.setInstanceFollowRedirects(true);
			int status = http.getResponseCode();
			if (status < 200 || status >= 300) {
				throw new IOException("HTTP " + status + " " + http.getResponseMessage());
			}
		}
		try (InputStream is = conn.getInputStream()) {
			return is != null ? is.readAllBytes() : null;
		}
	}

	private static byte[] findAttachmentBytes(MProcess process, List<StagedFile> stagedAttachments, String fileName) {
		if (stagedAttachments != null) {
			for (StagedFile sf : stagedAttachments) {
				if (sf != null && fileName.equals(sf.getFileName()))
					return sf.getData();
			}
		}
		if (process != null && process.getAD_Process_ID() > 0) {
			MAttachment attachment = process.getAttachment(true);
			if (attachment != null) {
				for (MAttachmentEntry entry : attachment.getEntries()) {
					if (entry != null && fileName.equals(entry.getName()))
						return entry.getData();
				}
			}
		}
		return null;
	}

	private static Set<String> collectAvailableSupportingNames(MProcess process, List<StagedFile> stagedAttachments) {
		Set<String> names = new HashSet<>();
		if (stagedAttachments != null) {
			for (StagedFile sf : stagedAttachments) {
				if (sf != null && !Util.isEmpty(sf.getFileName(), true))
					names.add(sf.getFileName());
			}
		}
		if (process != null && process.getAD_Process_ID() > 0) {
			MAttachment attachment = process.getAttachment(true);
			if (attachment != null) {
				for (MAttachmentEntry entry : attachment.getEntries()) {
					if (entry != null && !Util.isEmpty(entry.getName(), true))
						names.add(entry.getName());
				}
			}
		}
		return names;
	}

	private static String extractFileName(ParsedEntry entry) {
		String p = entry.getPath();
		if (p == null)
			return "";
		int q = p.indexOf('?');
		if (q >= 0)
			p = p.substring(0, q);
		int slash = Math.max(p.lastIndexOf('/'), p.lastIndexOf('\\'));
		return slash >= 0 ? p.substring(slash + 1) : p;
	}

	private static Set<String> extractSubreportReferences(JasperReport report) {
		Set<String> refs = new LinkedHashSet<>();
		List<JRBand> bands = new ArrayList<>();
		addIfNotNull(bands, report.getTitle());
		addIfNotNull(bands, report.getPageHeader());
		addIfNotNull(bands, report.getColumnHeader());
		addIfNotNull(bands, report.getColumnFooter());
		addIfNotNull(bands, report.getPageFooter());
		addIfNotNull(bands, report.getLastPageFooter());
		addIfNotNull(bands, report.getSummary());
		addIfNotNull(bands, report.getNoData());
		addIfNotNull(bands, report.getBackground());
		JRSection detail = report.getDetailSection();
		if (detail != null && detail.getBands() != null) {
			bands.addAll(Arrays.asList(detail.getBands()));
		}
		if (report.getGroups() != null) {
			for (var group : report.getGroups()) {
				if (group.getGroupHeaderSection() != null && group.getGroupHeaderSection().getBands() != null)
					bands.addAll(Arrays.asList(group.getGroupHeaderSection().getBands()));
				if (group.getGroupFooterSection() != null && group.getGroupFooterSection().getBands() != null)
					bands.addAll(Arrays.asList(group.getGroupFooterSection().getBands()));
			}
		}
		for (JRBand band : bands) {
			collectSubreportsFromGroup(band, refs);
		}
		return refs;
	}

	private static void addIfNotNull(List<JRBand> list, JRBand band) {
		if (band != null)
			list.add(band);
	}

	private static void collectSubreportsFromGroup(JRElementGroup group, Set<String> refs) {
		if (group == null || group.getChildren() == null)
			return;
		for (JRChild child : group.getChildren()) {
			if (child instanceof JRSubreport sub) {
				JRExpression expr = sub.getExpression();
				if (expr != null && !Util.isEmpty(expr.getText(), true)) {
					Matcher m = SUBREPORT_FILE_PATTERN.matcher(expr.getText());
					while (m.find()) {
						refs.add(m.group(1));
					}
				}
			} else if (child instanceof JRElementGroup nested) {
				collectSubreportsFromGroup(nested, refs);
			}
		}
	}

	private static void checkSubreports(ParsedEntry entry, File baseDir, Set<String> subreports,
			Set<String> availableAttachments, VerificationResult result) {
		if (subreports.isEmpty())
			return;
		for (String sub : subreports) {
			String baseName = sub.contains("/") ? sub.substring(sub.lastIndexOf('/') + 1) : sub;
			String jrxmlAlt = baseName.toLowerCase(Locale.ROOT).endsWith(".jasper")
					? baseName.substring(0, baseName.length() - ".jasper".length()) + ".jrxml"
					: baseName;
			if (entry.getSourceType() == SourceType.ATTACHMENT) {
				if (!availableAttachments.contains(baseName) && !availableAttachments.contains(jrxmlAlt)) {
					result.getWarnings().add("Referenced subreport not found in attachments: " + baseName);
				}
			} else if (baseDir != null) {
				File f1 = new File(baseDir, sub);
				File f2 = new File(baseDir, jrxmlAlt);
				if (!f1.exists() && !f2.exists()) {
					result.getWarnings().add("Referenced subreport not found in report folder: " + sub);
				}
			}
		}
	}

	/**
	 * Extract user-defined parameters from a compiled {@link JasperReport}, filtering out
	 * system/built-in parameters, merging {@code <Name>1}/{@code <Name>2} range pairs,
	 * and matching {@link M_Element} metadata where available.
	 * @param ctx context
	 * @param report compiled JasperReport
	 * @param attachmentNames optional attachment filenames (used to exclude legacy subreport parameter stems)
	 * @return ordered list of extracted parameters
	 */
	public static List<ExtractedParameter> extractParameters(Properties ctx, JasperReport report, Set<String> attachmentNames) {
		if (report == null || report.getParameters() == null)
			return Collections.emptyList();

		Set<String> subreportStems = new HashSet<>();
		if (attachmentNames != null) {
			for (String att : attachmentNames) {
				if (JasperReportPathValidator.hasSupportedExtension(att)) {
					int dot = att.lastIndexOf('.');
					if (dot > 0)
						subreportStems.add(att.substring(0, dot).toUpperCase(Locale.ROOT));
				}
			}
		}

		// Collect candidate JRParameters preserving declaration order
		Map<String, JRParameter> rawByName = new LinkedHashMap<>();
		for (JRParameter param : report.getParameters()) {
			if (param == null || param.isSystemDefined())
				continue;
			String paramName = param.getName();
			if (Util.isEmpty(paramName, true))
				continue;
			String upper = paramName.toUpperCase(Locale.ROOT);
			if (BUILTIN_PARAMS_UPPER.contains(upper))
				continue;
			if (subreportStems.contains(upper))
				continue;
			rawByName.put(paramName, param);
		}

		// Detect <Base>1 / <Base>2 range pairs (matching ReportStarter.addProcessParameters)
		Set<String> consumed = new HashSet<>();
		List<ExtractedParameter> result = new ArrayList<>();
		for (Map.Entry<String, JRParameter> mapEntry : rawByName.entrySet()) {
			String paramName = mapEntry.getKey();
			if (consumed.contains(paramName))
				continue;

			JRParameter jrParam = mapEntry.getValue();
			boolean isRange = false;
			String columnName = paramName;

			if (paramName.length() > 1 && paramName.endsWith("1")) {
				String base = paramName.substring(0, paramName.length() - 1);
				String pair2 = base + "2";
				JRParameter jrParam2 = rawByName.get(pair2);
				if (jrParam2 != null && !rawByName.containsKey(base)
						&& jrParam.getValueClassName().equals(jrParam2.getValueClassName())) {
					columnName = base;
					isRange = true;
					consumed.add(pair2);
				}
			}
			consumed.add(paramName);

			ExtractedParameter ep = buildExtractedParameter(ctx, columnName, jrParam, isRange);
			result.add(ep);
		}
		return result;
	}

	private static ExtractedParameter buildExtractedParameter(Properties ctx, String columnName, JRParameter jrParam, boolean isRange) {
		ExtractedParameter ep = new ExtractedParameter();
		ep.setColumnName(columnName);
		ep.setRange(isRange);
		ep.setForPrompting(jrParam.isForPrompting());
		ep.setJavaTypeName(jrParam.getValueClassName());
		ep.setMandatory(false);

		// Match AD_Element if DB is available
		M_Element element = null;
		if (ctx != null) {
			try {
				element = M_Element.get(ctx, columnName);
			} catch (Exception e) {
				log.log(Level.FINE, "AD_Element lookup skipped for " + columnName, e);
			}
		}

		if (element != null && element.getAD_Element_ID() > 0) {
			ep.setAD_Element_ID(element.getAD_Element_ID());
			ep.setName(element.getName());
			ep.setDescription(!Util.isEmpty(jrParam.getDescription(), true) ? jrParam.getDescription() : element.getDescription());
			ep.setHelp(element.getHelp());
		} else {
			ep.setName(humanizeColumnName(columnName));
			ep.setDescription(jrParam.getDescription());
		}

		int refId = inferDisplayType(columnName, jrParam.getValueClassName());
		ep.setAD_Reference_ID(refId);
		ep.setFieldLength(defaultFieldLength(refId));

		if (jrParam.getDefaultValueExpression() != null) {
			String parsedDefault = extractSimpleDefault(jrParam.getDefaultValueExpression().getText(), refId);
			if (parsedDefault != null)
				ep.setDefaultValue(parsedDefault);
		}
		return ep;
	}

	/**
	 * Infer an iDempiere {@link DisplayType} from parameter ColumnName and Jasper Java class name.
	 * @param columnName parameter column name
	 * @param javaClassName JRParameter value class name
	 * @return AD_Reference_ID
	 */
	public static int inferDisplayType(String columnName, String javaClassName) {
		if (!Util.isEmpty(columnName, true)) {
			if (columnName.endsWith("_ID") && columnName.length() > 3) {
				String tableName = columnName.substring(0, columnName.length() - 3);
				if (isKnownTable(tableName)) {
					return HIGH_VOLUME_SEARCH_TABLES.contains(tableName) ? DisplayType.Search : DisplayType.TableDir;
				}
			} else if (columnName.endsWith("_UU") && columnName.length() > 3) {
				String tableName = columnName.substring(0, columnName.length() - 3);
				if (isKnownTable(tableName)) {
					return DisplayType.TableDirUU;
				}
			}
		}

		if (javaClassName == null)
			return DisplayType.String;
		switch (javaClassName) {
			case "java.lang.Integer":
			case "java.lang.Long":
			case "java.lang.Short":
				return DisplayType.Integer;
			case "java.math.BigDecimal":
			case "java.lang.Double":
			case "java.lang.Float":
				return DisplayType.Number;
			case "java.sql.Timestamp":
			case "java.util.Date":
			case "java.sql.Date":
				return DisplayType.Date;
			case "java.lang.Boolean":
				return DisplayType.YesNo;
			case "java.lang.String":
			default:
				return DisplayType.String;
		}
	}

	private static boolean isKnownTable(String tableName) {
		try {
			return MTable.getTable_ID(tableName) > 0;
		} catch (Exception e) {
			return false;
		}
	}

	private static int defaultFieldLength(int displayType) {
		if (displayType == DisplayType.String || displayType == DisplayType.Text)
			return 60;
		if (displayType == DisplayType.YesNo)
			return 1;
		if (displayType == DisplayType.Integer || DisplayType.isID(displayType))
			return 10;
		if (DisplayType.isNumeric(displayType))
			return 22;
		if (DisplayType.isDate(displayType))
			return 7;
		return 60;
	}

	/**
	 * Convert a technical parameter name (e.g., {@code C_BPartner_ID} or {@code DateAcct}) to a readable label.
	 * @param columnName raw parameter name
	 * @return readable label
	 */
	public static String humanizeColumnName(String columnName) {
		if (Util.isEmpty(columnName, true))
			return "";
		String s = columnName.trim();
		if (s.endsWith("_ID"))
			s = s.substring(0, s.length() - 3);
		else if (s.endsWith("_UU"))
			s = s.substring(0, s.length() - 3);
		// Strip common 1-2 char table prefix like C_, M_, AD_
		s = s.replaceFirst("^[A-Z]{1,2}_", "");
		s = s.replace('_', ' ');
		// Insert spaces before camelCase transitions
		s = s.replaceAll("([a-z])([A-Z])", "$1 $2");
		return s.trim();
	}

	private static String extractSimpleDefault(String expression, int displayType) {
		if (Util.isEmpty(expression, true))
			return null;
		String expr = expression.trim();
		Matcher strM = STRING_LITERAL_PATTERN.matcher(expr);
		if (strM.matches()) {
			return strM.group(1).replace("\\\"", "\"").replace("\\\\", "\\");
		}
		Matcher boolM = BOOLEAN_LITERAL_PATTERN.matcher(expr);
		if (boolM.matches()) {
			String val = boolM.group(1) != null ? boolM.group(1) : (boolM.group(2) != null ? boolM.group(2) : boolM.group(3));
			return "true".equalsIgnoreCase(val) ? "Y" : "N";
		}
		Matcher numM = NUMBER_LITERAL_PATTERN.matcher(expr);
		if (numM.matches()) {
			return numM.group(1) != null ? numM.group(1) : (numM.group(2) != null ? numM.group(2) : numM.group(3));
		}
		return null;
	}

	/**
	 * Synchronize selected {@link ExtractedParameter} entries into {@code AD_Process_Para}
	 * without deleting existing parameters.
	 * @param ctx context
	 * @param process target saved process
	 * @param params extracted parameters
	 * @param updateExisting if true, updates selected parameters that already exist
	 * @param trxName transaction name
	 * @return counts of added, updated, and skipped parameters
	 */
	public static SyncResult syncParameters(Properties ctx, MProcess process, List<ExtractedParameter> params,
			boolean updateExisting, String trxName) {
		if (process == null || process.getAD_Process_ID() <= 0 || params == null || params.isEmpty())
			return new SyncResult(0, 0, 0);

		MProcess freshProcess = new MProcess(ctx, process.getAD_Process_ID(), trxName);
		Map<String, MProcessPara> existingByName = new HashMap<>();
		int maxSeqNo = 0;
		for (MProcessPara existing : freshProcess.getParameters()) {
			existingByName.put(existing.getColumnName().toUpperCase(Locale.ROOT), existing);
			if (existing.getSeqNo() > maxSeqNo)
				maxSeqNo = existing.getSeqNo();
		}

		int added = 0;
		int updated = 0;
		int skipped = 0;

		List<ExtractedParameter> sorted = new ArrayList<>(params);
		sorted.sort(Comparator.comparingInt(ExtractedParameter::getSeqNo));

		for (ExtractedParameter ep : sorted) {
			if (ep == null || !ep.isSelected() || Util.isEmpty(ep.getColumnName(), true)) {
				skipped++;
				continue;
			}
			String key = ep.getColumnName().trim().toUpperCase(Locale.ROOT);
			MProcessPara existing = existingByName.get(key);
			if (existing != null) {
				if (!updateExisting) {
					skipped++;
					continue;
				}
				applyParameterFields(existing, ep);
				existing.saveEx(trxName);
				updated++;
			} else {
				MProcessPara para = new MProcessPara(freshProcess);
				para.setColumnName(ep.getColumnName().trim());
				int seqNo = ep.getSeqNo() > 0 ? ep.getSeqNo() : (maxSeqNo + 10);
				if (seqNo > maxSeqNo)
					maxSeqNo = seqNo;
				para.setSeqNo(seqNo);
				applyParameterFields(para, ep);
				para.saveEx(trxName);
				existingByName.put(key, para);
				added++;
			}
		}

		return new SyncResult(added, updated, skipped);
	}

	private static void applyParameterFields(MProcessPara para, ExtractedParameter ep) {
		para.setName(!Util.isEmpty(ep.getName(), true) ? ep.getName().trim() : humanizeColumnName(ep.getColumnName()));
		if (!Util.isEmpty(ep.getDescription(), true))
			para.setDescription(ep.getDescription().trim());
		if (!Util.isEmpty(ep.getHelp(), true))
			para.setHelp(ep.getHelp().trim());
		para.setAD_Reference_ID(ep.getAD_Reference_ID() > 0 ? ep.getAD_Reference_ID() : DisplayType.String);
		para.setFieldLength(ep.getFieldLength() > 0 ? ep.getFieldLength() : defaultFieldLength(para.getAD_Reference_ID()));
		para.setIsRange(ep.isRange());
		para.setIsMandatory(ep.isMandatory());
		if (ep.getAD_Element_ID() > 0) {
			para.setAD_Element_ID(ep.getAD_Element_ID());
			para.setIsCentrallyMaintained(true);
		} else {
			para.setIsCentrallyMaintained(false);
		}
		if (!Util.isEmpty(ep.getDefaultValue(), true))
			para.setDefaultValue(ep.getDefaultValue().trim());
	}

	/**
	 * Save (add or replace by filename) staged files into the {@link MAttachment} of the given {@link MProcess}.
	 * @param process saved process
	 * @param files staged files to attach
	 */
	public static void saveStagedAttachments(MProcess process, List<StagedFile> files) {
		if (process == null || process.getAD_Process_ID() <= 0 || files == null || files.isEmpty())
			return;
		MAttachment attachment = process.createAttachment();
		for (StagedFile sf : files) {
			if (sf == null || Util.isEmpty(sf.getFileName(), true) || sf.getData() == null)
				continue;
			// Replace existing entry with same name if present
			MAttachmentEntry[] existing = attachment.getEntries();
			if (existing != null) {
				for (int i = existing.length - 1; i >= 0; i--) {
					if (sf.getFileName().equals(existing[i].getName())) {
						attachment.deleteEntry(i);
					}
				}
			}
			attachment.addEntry(sf.getFileName(), sf.getData());
		}
		attachment.saveEx(process.get_TrxName());
	}

	/**
	 * Resolve a localized message via {@link Msg#getMsg}, with English fallback when the key is not yet in {@code AD_Message}.
	 * @param ctx context
	 * @param key AD_Message.Value
	 * @param fallback English MessageFormat pattern
	 * @param args format arguments
	 * @return formatted message
	 */
	public static String getMessage(Properties ctx, String key, String fallback, Object... args) {
		String translated = null;
		if (ctx != null) {
			translated = (args != null && args.length > 0)
					? Msg.getMsg(ctx, key, args)
					: Msg.getMsg(ctx, key);
		}
		if (Util.isEmpty(translated, true) || key.equals(translated)) {
			return (args != null && args.length > 0 && fallback != null)
					? MessageFormat.format(fallback, args)
					: fallback;
		}
		return translated;
	}
}
