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
 **********************************************************************/
package org.idempiere.ui.command;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;

import org.compiere.util.Msg;
import org.compiere.util.Util;
import org.idempiere.ui.command.CommandItem.HighlightRange;

/**
 * Deterministic accent-folded multi-token and subsequence fuzzy matcher with verb parsing.
 */
public final class CommandFuzzyMatcher {

	public static final int SCORE_EXACT = 1000;
	public static final int SCORE_PREFIX = 800;
	public static final int SCORE_WORD_PREFIX = 650;
	public static final int SCORE_SUBSTRING = 500;
	public static final int SCORE_ALL_TOKENS = 400;
	public static final int SCORE_FUZZY_BASE = 200;
	public static final int SCORE_FUZZY_MAX = 350;

	/** Intent verb kind parsed from a Command Palette query. */
	public enum VerbType {
		NONE,
		CREATE,
		FIND
	}

	/** Parsed verb query result. */
	public record ParsedVerbQuery(VerbType verbType, String verb, String remainder) {
		public boolean hasVerb() {
			return verbType != VerbType.NONE;
		}
	}

	/** Fuzzy match outcome with score and merged highlight ranges in the original title string. */
	public record MatchResult(int score, List<HighlightRange> highlights) {
		public static final MatchResult NO_MATCH = new MatchResult(0, List.of());

		public boolean isMatch() {
			return score > 0;
		}
	}

	private static final List<String> DEFAULT_CREATE_VERBS = List.of("new", "create", "add");
	private static final List<String> DEFAULT_FIND_VERBS = List.of("find", "search", "lookup", "query");

	private CommandFuzzyMatcher() {
	}

	/**
	 * Fold accents and lowercase for deterministic comparisons.
	 */
	public static String normalize(String text) {
		if (text == null) {
			return "";
		}
		return Util.deleteAccents(text).toLowerCase(Locale.ROOT).trim();
	}

	/**
	 * Parse a leading creation or find intent verb from a query string.
	 */
	public static ParsedVerbQuery parseVerbQuery(String query, Properties ctx) {
		if (Util.isEmpty(query, true)) {
			return new ParsedVerbQuery(VerbType.NONE, "", "");
		}
		String trimmed = query.trim();
		String norm = normalize(trimmed);

		Set<String> createVerbs = new LinkedHashSet<>(DEFAULT_CREATE_VERBS);
		Set<String> findVerbs = new LinkedHashSet<>(DEFAULT_FIND_VERBS);
		if (ctx != null) {
			addLocalizedVerb(createVerbs, Msg.getMsg(ctx, "New"));
			addLocalizedVerb(findVerbs, Msg.getMsg(ctx, "Find"));
		}

		for (String verb : createVerbs) {
			ParsedVerbQuery parsed = matchLeadingVerb(VerbType.CREATE, verb, trimmed, norm);
			if (parsed != null) {
				return parsed;
			}
		}
		for (String verb : findVerbs) {
			ParsedVerbQuery parsed = matchLeadingVerb(VerbType.FIND, verb, trimmed, norm);
			if (parsed != null) {
				return parsed;
			}
		}
		return new ParsedVerbQuery(VerbType.NONE, "", trimmed);
	}

	private static void addLocalizedVerb(Set<String> target, String msg) {
		if (Util.isEmpty(msg, true)) {
			return;
		}
		String cleaned = normalize(Util.cleanAmp(msg));
		if (!cleaned.isEmpty() && cleaned.indexOf(' ') < 0 && cleaned.length() >= 2) {
			target.add(cleaned);
		}
	}

	private static ParsedVerbQuery matchLeadingVerb(VerbType type, String verb, String original, String normalized) {
		if (normalized.equals(verb)) {
			return new ParsedVerbQuery(type, verb, "");
		}
		if (normalized.startsWith(verb + " ")) {
			int spaceIdx = original.indexOf(' ');
			String remainder = spaceIdx >= 0 ? original.substring(spaceIdx + 1).trim() : "";
			return new ParsedVerbQuery(type, verb, remainder);
		}
		return null;
	}

	/**
	 * Match a query against title and optional subtitle.
	 */
	public static MatchResult match(String query, String title, String subtitle) {
		if (Util.isEmpty(query, true)) {
			return new MatchResult(1, List.of());
		}
		if (title == null) {
			title = "";
		}
		String normQuery = normalize(query);
		if (normQuery.isEmpty()) {
			return new MatchResult(1, List.of());
		}
		String normTitle = normalize(title);
		String normSubtitle = normalize(subtitle);

		if (normTitle.equals(normQuery)) {
			return new MatchResult(SCORE_EXACT, List.of(new HighlightRange(0, title.length())));
		}
		if (normTitle.startsWith(normQuery)) {
			return new MatchResult(SCORE_PREFIX + bonusForCompactness(normQuery, normTitle),
					toOriginalRanges(title, normTitle, normQuery, 0));
		}

		int wordIdx = findWordBoundaryIndex(normTitle, normQuery);
		if (wordIdx >= 0) {
			return new MatchResult(SCORE_WORD_PREFIX + bonusForCompactness(normQuery, normTitle),
					toOriginalRanges(title, normTitle, normQuery, wordIdx));
		}

		int subIdx = normTitle.indexOf(normQuery);
		if (subIdx >= 0) {
			return new MatchResult(SCORE_SUBSTRING + bonusForCompactness(normQuery, normTitle),
					toOriginalRanges(title, normTitle, normQuery, subIdx));
		}

		// Multi-token match across title + subtitle
		String[] tokens = normQuery.split("\\s+");
		if (tokens.length > 1) {
			List<HighlightRange> ranges = new ArrayList<>();
			boolean allMatched = true;
			int titleHits = 0;
			for (String token : tokens) {
				if (token.isEmpty()) {
					continue;
				}
				int ti = normTitle.indexOf(token);
				if (ti >= 0) {
					titleHits++;
					ranges.addAll(toOriginalRanges(title, normTitle, token, ti));
				} else if (!normSubtitle.isEmpty() && normSubtitle.contains(token)) {
					// matched in subtitle
				} else {
					allMatched = false;
					break;
				}
			}
			if (allMatched) {
				int score = SCORE_ALL_TOKENS + (titleHits * 20);
				return new MatchResult(score, mergeRanges(ranges));
			}
		}

		// Subtitle substring fallback (requires >= 3 chars to avoid noise)
		if (normQuery.length() >= 3 && !normSubtitle.isEmpty() && normSubtitle.contains(normQuery)) {
			return new MatchResult(SCORE_FUZZY_BASE + 40, List.of());
		}

		// Ordered subsequence fuzzy match on title (requires >= 2 chars)
		if (normQuery.length() >= 2 && !normTitle.isEmpty()) {
			MatchResult fuzzy = fuzzySubsequence(title, normTitle, normQuery);
			if (fuzzy.isMatch()) {
				return fuzzy;
			}
		}

		return MatchResult.NO_MATCH;
	}

	/**
	 * Match a single word or split a FIND remainder like {@code "sales order 80000"} into
	 * a window match plus trailing search term.
	 *
	 * @param remainder full remainder after the FIND verb
	 * @param title     candidate window title
	 * @return pair of (windowMatch, trailingTerm), or null if no prefix token combination matches
	 */
	public static FindSplitResult matchWindowPrefixWithTrailingTerm(String remainder, String title) {
		if (Util.isEmpty(remainder, true) || Util.isEmpty(title, true)) {
			return null;
		}
		String[] tokens = remainder.trim().split("\\s+");
		if (tokens.length < 2) {
			return null;
		}
		// Prefer longest prefix matching the window label
		for (int split = tokens.length - 1; split >= 1; split--) {
			StringBuilder winPart = new StringBuilder();
			for (int i = 0; i < split; i++) {
				if (i > 0) winPart.append(' ');
				winPart.append(tokens[i]);
			}
			String winQuery = winPart.toString();
			MatchResult mr = match(winQuery, title, null);
			// Require strong match (>= ALL_TOKENS) so random words don't falsely split
			if (mr.score() >= SCORE_ALL_TOKENS) {
				StringBuilder termPart = new StringBuilder();
				for (int i = split; i < tokens.length; i++) {
					if (i > split) termPart.append(' ');
					termPart.append(tokens[i]);
				}
				return new FindSplitResult(winQuery, termPart.toString(), mr);
			}
		}
		return null;
	}

	/** Result of splitting a find-verb remainder into a window query and trailing record filter term. */
	public record FindSplitResult(String windowQuery, String searchTerm, MatchResult matchResult) { }

	private static int bonusForCompactness(String query, String title) {
		int diff = Math.max(0, title.length() - query.length());
		return Math.max(0, 50 - Math.min(50, diff));
	}

	private static int findWordBoundaryIndex(String normTitle, String normQuery) {
		int idx = normTitle.indexOf(normQuery);
		while (idx >= 0) {
			if (idx == 0) {
				return 0;
			}
			char prev = normTitle.charAt(idx - 1);
			if (!Character.isLetterOrDigit(prev)) {
				return idx;
			}
			idx = normTitle.indexOf(normQuery, idx + 1);
		}
		return -1;
	}

	private static MatchResult fuzzySubsequence(String originalTitle, String normTitle, String normQuery) {
		int qi = 0;
		int consecutive = 0;
		int maxConsecutive = 0;
		int wordStarts = 0;
		int firstMatch = -1;
		int lastMatch = -1;
		List<HighlightRange> ranges = new ArrayList<>();

		for (int ti = 0; ti < normTitle.length() && qi < normQuery.length(); ti++) {
			if (normTitle.charAt(ti) == normQuery.charAt(qi)) {
				if (firstMatch < 0) {
					firstMatch = ti;
				}
				if (lastMatch == ti - 1) {
					consecutive++;
				} else {
					consecutive = 1;
				}
				if (consecutive > maxConsecutive) {
					maxConsecutive = consecutive;
				}
				if (ti == 0 || !Character.isLetterOrDigit(normTitle.charAt(ti - 1))) {
					wordStarts++;
				}
				lastMatch = ti;
				if (ti < originalTitle.length()) {
					ranges.add(new HighlightRange(ti, Math.min(originalTitle.length(), ti + 1)));
				}
				qi++;
			}
		}

		if (qi < normQuery.length()) {
			return MatchResult.NO_MATCH;
		}
		int span = Math.max(1, (lastMatch - firstMatch + 1));
		// Reject extremely loose matches spread across long unrelated strings
		if (span > normQuery.length() * 4 && maxConsecutive < 2) {
			return MatchResult.NO_MATCH;
		}
		int score = SCORE_FUZZY_BASE + (maxConsecutive * 20) + (wordStarts * 15)
				- Math.min(40, (span - normQuery.length()) * 2);
		score = Math.max(SCORE_FUZZY_BASE, Math.min(SCORE_FUZZY_MAX, score));
		return new MatchResult(score, mergeRanges(ranges));
	}

	private static List<HighlightRange> toOriginalRanges(String original, String normalized, String needle, int startIdx) {
		if (startIdx < 0 || needle.isEmpty()) {
			return List.of();
		}
		// Only index directly if accent folding preserved length (true for standard Latin/accented text)
		if (original.length() == normalized.length()) {
			int end = Math.min(original.length(), startIdx + needle.length());
			return List.of(new HighlightRange(startIdx, end));
		}
		return List.of();
	}

	private static List<HighlightRange> mergeRanges(List<HighlightRange> input) {
		if (input.size() <= 1) {
			return input;
		}
		List<HighlightRange> sorted = new ArrayList<>(input);
		sorted.sort(Comparator.comparingInt(HighlightRange::start).thenComparingInt(HighlightRange::end));
		List<HighlightRange> merged = new ArrayList<>();
		HighlightRange current = sorted.get(0);
		for (int i = 1; i < sorted.size(); i++) {
			HighlightRange next = sorted.get(i);
			if (next.start() <= current.end()) {
				current = new HighlightRange(current.start(), Math.max(current.end(), next.end()));
			} else {
				merged.add(current);
				current = next;
			}
		}
		merged.add(current);
		return merged;
	}
}
