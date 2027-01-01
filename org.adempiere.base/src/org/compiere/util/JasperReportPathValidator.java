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
package org.compiere.util;

import java.io.File;
import java.net.MalformedURLException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Syntax validator, parser, and formatter for {@code AD_Process.JasperReport} values.
 * Supports all path formats accepted by {@code ReportStarter}:
 * <ul>
 *   <li>{@code attachment:<filename>}</li>
 *   <li>{@code bundle:[<bundleSymbolicName>:]<path>}</li>
 *   <li>{@code resource:[<bundleSymbolicName>:]<path>}</li>
 *   <li>{@code file:/<path>} (including {@code file:///...})</li>
 *   <li>{@code http://...} / {@code https://...} (with optional {@code @#LocalHttpAddr@} prefix)</li>
 *   <li>{@code /<absolute-path>}</li>
 *   <li>{@code <relative-path>} (resolved relative to {@code REPORT_HOME})</li>
 * </ul>
 * Multiple report paths may be separated by semicolons ({@code ;}).
 */
public final class JasperReportPathValidator {

	public static final String PREFIX_ATTACHMENT = "attachment:";
	public static final String PREFIX_BUNDLE = "bundle:";
	public static final String PREFIX_RESOURCE = "resource:";
	public static final String PREFIX_FILE = "file:/";
	public static final String PREFIX_HTTP = "http://";
	public static final String PREFIX_HTTPS = "https://";
	public static final String LOCAL_HTTP_ADDR_TOKEN = "@#LocalHttpAddr@";

	public static final String EXT_JRXML = ".jrxml";
	public static final String EXT_JASPER = ".jasper";

	public static final String MSG_INVALID_PATH = "JasperReportInvalidPath";
	public static final String MSG_EMPTY_SEGMENT = "JasperReportEmptySegment";
	public static final String MSG_UNSUPPORTED_SCHEME = "JasperReportUnsupportedScheme";
	public static final String MSG_MISSING_FILENAME = "JasperReportMissingFileName";
	public static final String MSG_INVALID_EXTENSION = "JasperReportInvalidExtension";
	public static final String MSG_INVALID_URI = "JasperReportInvalidURI";

	private static final Pattern SCHEME_PATTERN = Pattern.compile("^([a-zA-Z][a-zA-Z0-9+.-]*):.*");

	private JasperReportPathValidator() {
	}

	/**
	 * Supported Jasper report source types.
	 */
	public enum SourceType {
		ATTACHMENT,
		BUNDLE,
		RESOURCE,
		FILE_URI,
		HTTP_URL,
		ABSOLUTE_PATH,
		RELATIVE_PATH
	}

	/**
	 * Parsed representation of one report entry (single segment in a semicolon-separated list).
	 */
	public static final class ParsedEntry {
		private final SourceType sourceType;
		private final String rawSegment;
		private final String bundleSymbolicName;
		private final String path;

		/**
		 * @param sourceType detected source type
		 * @param rawSegment trimmed original segment
		 * @param bundleSymbolicName optional OSGi bundle symbolic name (for BUNDLE/RESOURCE)
		 * @param path report path or URL without scheme prefix (or full URL for HTTP_URL/FILE_URI)
		 */
		public ParsedEntry(SourceType sourceType, String rawSegment, String bundleSymbolicName, String path) {
			this.sourceType = sourceType;
			this.rawSegment = rawSegment;
			this.bundleSymbolicName = bundleSymbolicName;
			this.path = path;
		}

		public SourceType getSourceType() {
			return sourceType;
		}

		public String getRawSegment() {
			return rawSegment;
		}

		public String getBundleSymbolicName() {
			return bundleSymbolicName;
		}

		public String getPath() {
			return path;
		}

		/**
		 * Serialize this entry back to the canonical string stored in {@code AD_Process.JasperReport}.
		 * @return serialized path segment
		 */
		public String toJasperPath() {
			return formatEntry(sourceType, bundleSymbolicName, path);
		}
	}

	/**
	 * Result of syntax validation for a JasperReport field value.
	 */
	public static final class ValidationResult {
		private final boolean valid;
		private final String messageKey;
		private final Object[] messageArgs;
		private final String fallbackMessage;
		private final List<ParsedEntry> entries;

		private ValidationResult(boolean valid, String messageKey, Object[] messageArgs, String fallbackMessage,
				List<ParsedEntry> entries) {
			this.valid = valid;
			this.messageKey = messageKey;
			this.messageArgs = messageArgs;
			this.fallbackMessage = fallbackMessage;
			this.entries = entries != null ? Collections.unmodifiableList(entries) : Collections.emptyList();
		}

		public static ValidationResult ok(List<ParsedEntry> entries) {
			return new ValidationResult(true, null, null, null, entries);
		}

		public static ValidationResult error(String messageKey, String fallbackMessage, Object... args) {
			return new ValidationResult(false, messageKey, args, fallbackMessage, Collections.emptyList());
		}

		public boolean isValid() {
			return valid;
		}

		public String getMessageKey() {
			return messageKey;
		}

		public Object[] getMessageArgs() {
			return messageArgs;
		}

		public List<ParsedEntry> getEntries() {
			return entries;
		}

		/**
		 * Resolve a localized user-facing error message using {@code AD_Message},
		 * falling back to English if the message key is not yet registered in the database.
		 * @param ctx context
		 * @return localized error message, or {@code null} when valid
		 */
		public String getLocalizedMessage(Properties ctx) {
			if (valid || messageKey == null)
				return null;
			String translated = null;
			if (ctx != null) {
				translated = (messageArgs != null && messageArgs.length > 0)
						? Msg.getMsg(ctx, messageKey, messageArgs)
						: Msg.getMsg(ctx, messageKey);
			}
			if (Util.isEmpty(translated, true) || messageKey.equals(translated)) {
				return (messageArgs != null && messageArgs.length > 0 && fallbackMessage != null)
						? MessageFormat.format(fallbackMessage, messageArgs)
						: fallbackMessage;
			}
			return translated;
		}
	}

	/**
	 * Validate a {@code AD_Process.JasperReport} value.
	 * Empty/null values are considered valid (process is not a Jasper Report).
	 * @param jasperReport raw JasperReport string
	 * @return validation result with parsed entries when valid
	 */
	public static ValidationResult validate(String jasperReport) {
		if (Util.isEmpty(jasperReport, true))
			return ValidationResult.ok(Collections.emptyList());

		String trimmed = jasperReport.trim();
		String[] segments = trimmed.split(";", -1);
		List<ParsedEntry> parsedEntries = new ArrayList<>(segments.length);
		for (String raw : segments) {
			String segment = raw.trim();
			if (segment.isEmpty()) {
				return ValidationResult.error(MSG_EMPTY_SEGMENT,
						"Jasper Report path contains an empty entry between semicolons.");
			}
			ValidationResult singleResult = validateSingle(segment);
			if (!singleResult.isValid())
				return singleResult;
			parsedEntries.addAll(singleResult.getEntries());
		}
		return ValidationResult.ok(parsedEntries);
	}

	/**
	 * Validate and parse a single JasperReport path segment.
	 * @param segment trimmed non-empty segment
	 * @return validation result
	 */
	public static ValidationResult validateSingle(String segment) {
		if (Util.isEmpty(segment, true)) {
			return ValidationResult.error(MSG_EMPTY_SEGMENT,
					"Jasper Report path contains an empty entry between semicolons.");
		}
		String s = segment.trim();

		// 1. HTTP/HTTPS or @#LocalHttpAddr@
		if (s.startsWith(LOCAL_HTTP_ADDR_TOKEN) || s.startsWith(PREFIX_HTTP) || s.startsWith(PREFIX_HTTPS)) {
			return validateWebUrl(s);
		}

		// 2. attachment:<filename>
		if (s.startsWith(PREFIX_ATTACHMENT)) {
			String fileName = s.substring(PREFIX_ATTACHMENT.length()).trim();
			if (fileName.isEmpty()) {
				return ValidationResult.error(MSG_MISSING_FILENAME,
						"Missing report file name in \"{0}\".", s);
			}
			if (fileName.contains("/") || fileName.contains("\\") || containsTraversal(fileName)) {
				return ValidationResult.error(MSG_INVALID_PATH,
						"Invalid Jasper Report path: {0}", s);
			}
			if (!hasSupportedExtension(fileName)) {
				return ValidationResult.error(MSG_INVALID_EXTENSION,
						"Jasper Report \"{0}\" must end with .jrxml or .jasper.", s);
			}
			return ValidationResult.ok(List.of(new ParsedEntry(SourceType.ATTACHMENT, s, null, fileName)));
		}

		// 3. bundle:[symbolicName:]path
		if (s.startsWith(PREFIX_BUNDLE)) {
			return validateBundleOrResource(s, PREFIX_BUNDLE, SourceType.BUNDLE);
		}

		// 4. resource:[symbolicName:]path
		if (s.startsWith(PREFIX_RESOURCE)) {
			return validateBundleOrResource(s, PREFIX_RESOURCE, SourceType.RESOURCE);
		}

		// 5. file:/...
		if (s.startsWith(PREFIX_FILE)) {
			return validateFileUri(s);
		}

		// 6. /absolute/path
		if (s.startsWith("/")) {
			if (containsTraversal(s)) {
				return ValidationResult.error(MSG_INVALID_PATH,
						"Invalid Jasper Report path: {0}", s);
			}
			if (!hasSupportedExtension(s)) {
				return ValidationResult.error(MSG_INVALID_EXTENSION,
						"Jasper Report \"{0}\" must end with .jrxml or .jasper.", s);
			}
			return ValidationResult.ok(List.of(new ParsedEntry(SourceType.ABSOLUTE_PATH, s, null, s)));
		}

		// 7. Reject unknown URI schemes (e.g. ftp://, classpath:, attachments:, file:foo)
		Matcher matcher = SCHEME_PATTERN.matcher(s);
		if (matcher.matches()) {
			String scheme = matcher.group(1);
			return ValidationResult.error(MSG_UNSUPPORTED_SCHEME,
					"Unsupported Jasper Report URI scheme \"{0}\". Supported prefixes: attachment:, bundle:, resource:, file:/, http://, https://, or a file path.",
					scheme + ":");
		}

		// 8. Relative path under REPORT_HOME
		if (containsTraversal(s)) {
			return ValidationResult.error(MSG_INVALID_PATH,
					"Invalid Jasper Report path: {0}", s);
		}
		if (!hasSupportedExtension(s)) {
			return ValidationResult.error(MSG_INVALID_EXTENSION,
					"Jasper Report \"{0}\" must end with .jrxml or .jasper.", s);
		}
		return ValidationResult.ok(List.of(new ParsedEntry(SourceType.RELATIVE_PATH, s, null, s)));
	}

	private static ValidationResult validateWebUrl(String raw) {
		String effective = raw;
		if (raw.startsWith(LOCAL_HTTP_ADDR_TOKEN)) {
			String suffix = raw.substring(LOCAL_HTTP_ADDR_TOKEN.length());
			if (suffix.isEmpty()) {
				return ValidationResult.error(MSG_MISSING_FILENAME,
						"Missing report file name in \"{0}\".", raw);
			}
			if (!suffix.startsWith("/"))
				suffix = "/" + suffix;
			effective = "http://localhost" + suffix;
		}
		try {
			URI uri = new URI(effective);
			URL url = uri.toURL();
			if (Util.isEmpty(url.getHost(), true)) {
				return ValidationResult.error(MSG_INVALID_URI,
						"Malformed URI in Jasper Report path \"{0}\": {1}", raw, "missing host");
			}
			String urlPath = url.getPath();
			if (Util.isEmpty(urlPath, true) || "/".equals(urlPath)) {
				return ValidationResult.error(MSG_MISSING_FILENAME,
						"Missing report file name in \"{0}\".", raw);
			}
			if (!hasSupportedExtension(urlPath)) {
				return ValidationResult.error(MSG_INVALID_EXTENSION,
						"Jasper Report \"{0}\" must end with .jrxml or .jasper.", raw);
			}
		} catch (URISyntaxException | MalformedURLException | IllegalArgumentException e) {
			return ValidationResult.error(MSG_INVALID_URI,
					"Malformed URI in Jasper Report path \"{0}\": {1}", raw, e.getMessage());
		}
		return ValidationResult.ok(List.of(new ParsedEntry(SourceType.HTTP_URL, raw, null, raw)));
	}

	private static ValidationResult validateBundleOrResource(String raw, String prefix, SourceType type) {
		String rest = raw.substring(prefix.length()).trim();
		if (rest.isEmpty()) {
			return ValidationResult.error(MSG_MISSING_FILENAME,
					"Missing report file name in \"{0}\".", raw);
		}
		String bundleName = null;
		String resourcePath = rest;
		int colonIdx = rest.indexOf(':');
		if (colonIdx == 0) {
			return ValidationResult.error(MSG_INVALID_PATH,
					"Invalid Jasper Report path: {0}", raw);
		}
		if (colonIdx > 0) {
			bundleName = rest.substring(0, colonIdx).trim();
			resourcePath = rest.substring(colonIdx + 1).trim();
			if (bundleName.isEmpty() || resourcePath.isEmpty() || resourcePath.indexOf(':') >= 0) {
				return ValidationResult.error(MSG_INVALID_PATH,
						"Invalid Jasper Report path: {0}", raw);
			}
		}
		if (containsTraversal(resourcePath)) {
			return ValidationResult.error(MSG_INVALID_PATH,
					"Invalid Jasper Report path: {0}", raw);
		}
		if (!hasSupportedExtension(resourcePath)) {
			return ValidationResult.error(MSG_INVALID_EXTENSION,
					"Jasper Report \"{0}\" must end with .jrxml or .jasper.", raw);
		}
		return ValidationResult.ok(List.of(new ParsedEntry(type, raw, bundleName, resourcePath)));
	}

	private static ValidationResult validateFileUri(String raw) {
		try {
			URI uri = new URI(raw);
			File file = new File(uri);
			String fileName = file.getName();
			if (Util.isEmpty(fileName, true)) {
				return ValidationResult.error(MSG_MISSING_FILENAME,
						"Missing report file name in \"{0}\".", raw);
			}
			if (containsTraversal(uri.getPath())) {
				return ValidationResult.error(MSG_INVALID_PATH,
						"Invalid Jasper Report path: {0}", raw);
			}
			if (!hasSupportedExtension(fileName)) {
				return ValidationResult.error(MSG_INVALID_EXTENSION,
						"Jasper Report \"{0}\" must end with .jrxml or .jasper.", raw);
			}
		} catch (URISyntaxException | IllegalArgumentException e) {
			return ValidationResult.error(MSG_INVALID_URI,
					"Malformed URI in Jasper Report path \"{0}\": {1}", raw, e.getMessage());
		}
		return ValidationResult.ok(List.of(new ParsedEntry(SourceType.FILE_URI, raw, null, raw)));
	}

	/**
	 * Check whether the given path ends with {@code .jrxml} or {@code .jasper} (case-insensitive).
	 * @param path file or URI path
	 * @return true if supported extension
	 */
	public static boolean hasSupportedExtension(String path) {
		if (Util.isEmpty(path, true))
			return false;
		String lower = path.trim().toLowerCase(Locale.ROOT);
		int lastSlash = Math.max(lower.lastIndexOf('/'), lower.lastIndexOf('\\'));
		String baseName = lastSlash >= 0 ? lower.substring(lastSlash + 1) : lower;
		if (baseName.equals(EXT_JRXML) || baseName.equals(EXT_JASPER))
			return false;
		return baseName.endsWith(EXT_JRXML) || baseName.endsWith(EXT_JASPER);
	}

	private static boolean containsTraversal(String path) {
		if (path == null)
			return false;
		String normalized = path.replace('\\', '/');
		String[] parts = normalized.split("/");
		for (String part : parts) {
			if ("..".equals(part))
				return true;
		}
		return false;
	}

	/**
	 * Parse a JasperReport value into entries on a best-effort basis for UI editing,
	 * even if the current text has syntax issues.
	 * @param jasperReport raw value
	 * @return list of parsed entries
	 */
	public static List<ParsedEntry> parseBestEffort(String jasperReport) {
		if (Util.isEmpty(jasperReport, true))
			return Collections.emptyList();

		List<ParsedEntry> entries = new ArrayList<>();
		for (String raw : jasperReport.trim().split(";")) {
			String s = raw.trim();
			if (s.isEmpty())
				continue;
			ValidationResult single = validateSingle(s);
			if (single.isValid() && !single.getEntries().isEmpty()) {
				entries.addAll(single.getEntries());
			} else {
				entries.add(parseSegmentBestEffort(s));
			}
		}
		return entries;
	}

	private static ParsedEntry parseSegmentBestEffort(String s) {
		if (s.startsWith(PREFIX_ATTACHMENT)) {
			return new ParsedEntry(SourceType.ATTACHMENT, s, null, s.substring(PREFIX_ATTACHMENT.length()).trim());
		}
		if (s.startsWith(PREFIX_BUNDLE)) {
			return parseBundleSegmentBestEffort(s, PREFIX_BUNDLE, SourceType.BUNDLE);
		}
		if (s.startsWith(PREFIX_RESOURCE)) {
			return parseBundleSegmentBestEffort(s, PREFIX_RESOURCE, SourceType.RESOURCE);
		}
		if (s.startsWith(PREFIX_FILE)) {
			return new ParsedEntry(SourceType.FILE_URI, s, null, s);
		}
		if (s.startsWith(PREFIX_HTTP) || s.startsWith(PREFIX_HTTPS) || s.startsWith(LOCAL_HTTP_ADDR_TOKEN)) {
			return new ParsedEntry(SourceType.HTTP_URL, s, null, s);
		}
		if (s.startsWith("/")) {
			return new ParsedEntry(SourceType.ABSOLUTE_PATH, s, null, s);
		}
		return new ParsedEntry(SourceType.RELATIVE_PATH, s, null, s);
	}

	private static ParsedEntry parseBundleSegmentBestEffort(String s, String prefix, SourceType type) {
		String rest = s.substring(prefix.length()).trim();
		int idx = rest.indexOf(':');
		if (idx > 0) {
			return new ParsedEntry(type, s, rest.substring(0, idx).trim(), rest.substring(idx + 1).trim());
		}
		return new ParsedEntry(type, s, null, rest);
	}

	/**
	 * Format a single entry back to its canonical {@code AD_Process.JasperReport} string representation.
	 * @param sourceType source type
	 * @param bundleSymbolicName optional bundle symbolic name for BUNDLE/RESOURCE
	 * @param path path or URL
	 * @return formatted JasperReport path
	 */
	public static String formatEntry(SourceType sourceType, String bundleSymbolicName, String path) {
		String cleanPath = path != null ? path.trim() : "";
		String cleanBundle = bundleSymbolicName != null ? bundleSymbolicName.trim() : "";
		if (sourceType == null)
			return cleanPath;
		switch (sourceType) {
			case ATTACHMENT:
				if (cleanPath.startsWith(PREFIX_ATTACHMENT))
					return cleanPath;
				return PREFIX_ATTACHMENT + cleanPath;
			case BUNDLE:
				if (cleanPath.startsWith(PREFIX_BUNDLE))
					return cleanPath;
				return cleanBundle.isEmpty()
						? PREFIX_BUNDLE + cleanPath
						: PREFIX_BUNDLE + cleanBundle + ":" + cleanPath;
			case RESOURCE:
				if (cleanPath.startsWith(PREFIX_RESOURCE))
					return cleanPath;
				return cleanBundle.isEmpty()
						? PREFIX_RESOURCE + cleanPath
						: PREFIX_RESOURCE + cleanBundle + ":" + cleanPath;
			case FILE_URI:
				if (cleanPath.startsWith(PREFIX_FILE) || cleanPath.isEmpty())
					return cleanPath;
				if (cleanPath.startsWith("/"))
					return "file://" + cleanPath;
				return PREFIX_FILE + cleanPath;
			case HTTP_URL:
			case ABSOLUTE_PATH:
			case RELATIVE_PATH:
			default:
				return cleanPath;
		}
	}

	/**
	 * Join multiple entries with semicolons, skipping empty entries.
	 * @param entries entries to join
	 * @return semicolon-joined JasperReport string, or {@code null} if empty
	 */
	public static String joinEntries(List<ParsedEntry> entries) {
		if (entries == null || entries.isEmpty())
			return null;
		StringBuilder sb = new StringBuilder();
		for (ParsedEntry entry : entries) {
			if (entry == null)
				continue;
			String formatted = entry.toJasperPath();
			if (Util.isEmpty(formatted, true))
				continue;
			if (sb.length() > 0)
				sb.append(';');
			sb.append(formatted);
		}
		return sb.length() > 0 ? sb.toString() : null;
	}
}
