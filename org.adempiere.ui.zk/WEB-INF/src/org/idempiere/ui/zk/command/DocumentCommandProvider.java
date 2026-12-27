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
package org.idempiere.ui.zk.command;

import static org.adempiere.base.markdown.IMarkdownRenderer.MARKDOWN_CLOSING_TAG;
import static org.adempiere.base.markdown.IMarkdownRenderer.MARKDOWN_OPENING_TAG;

import java.text.Format;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.logging.Level;

import org.adempiere.base.Core;
import org.adempiere.base.search.ISearchProvider;
import org.adempiere.base.search.SearchResult;
import org.adempiere.webui.theme.ThemeManager;
import org.adempiere.webui.util.Icon;
import org.compiere.model.I_AD_SearchDefinition;
import org.compiere.model.MMenu;
import org.compiere.model.MMessage;
import org.compiere.model.MRole;
import org.compiere.model.MSearchDefinition;
import org.compiere.model.MStyle;
import org.compiere.model.MSysConfig;
import org.compiere.model.Query;
import org.compiere.util.CLogger;
import org.compiere.util.DefaultEvaluatee;
import org.compiere.util.Env;
import org.compiere.util.Msg;
import org.compiere.util.Util;
import org.idempiere.ui.command.CommandAction;
import org.idempiere.ui.command.CommandCategory;
import org.idempiere.ui.command.CommandContext;
import org.idempiere.ui.command.CommandFuzzyMatcher;
import org.idempiere.ui.command.CommandFuzzyMatcher.FindSplitResult;
import org.idempiere.ui.command.CommandFuzzyMatcher.MatchResult;
import org.idempiere.ui.command.CommandFuzzyMatcher.ParsedVerbQuery;
import org.idempiere.ui.command.CommandFuzzyMatcher.VerbType;
import org.idempiere.ui.command.CommandItem;
import org.idempiere.ui.command.CommandScope;
import org.idempiere.ui.command.ICommandProvider;

/**
 * Async Tier 1 provider executing {@code AD_SearchDefinition} / {@link ISearchProvider} lookups:
 * <ul>
 *   <li>{@code /} or {@code /<partial>} hints listing active transaction codes</li>
 *   <li>{@code /<txCode> <term>} targeted search</li>
 *   <li>Window-scoped inline search for {@code FIND} verb queries with a trailing term (e.g. {@code "find sales order 80000"})</li>
 *   <li>General record search automatically for queries {@code >= 2} chars without requiring {@code /}</li>
 * </ul>
 */
public class DocumentCommandProvider implements ICommandProvider {

	private static final CLogger log = CLogger.getCLogger(DocumentCommandProvider.class);

	@Override
	public String getId() {
		return "org.idempiere.ui.zk.command.document";
	}

	@Override
	public int getPriority() {
		return 40;
	}

	@Override
	public boolean isAsync() {
		return true;
	}

	@Override
	public boolean supportsScope(CommandScope scope) {
		return scope == CommandScope.ALL || scope == CommandScope.RECORDS;
	}

	@Override
	public List<CommandItem> search(CommandContext context) {
		Properties ctx = context.getCtx();
		String query = context.getQuery() != null ? context.getQuery().trim() : "";

		if (query.isEmpty()) {
			if (context.getScope() == CommandScope.RECORDS) {
				return listTransactionCodeHints(ctx, "");
			}
			return List.of();
		}

		// Explicit "/" scope or "/<txCode>" prefix without space -> show hints
		if (query.startsWith("/") && query.indexOf(' ') < 0) {
			return listTransactionCodeHints(ctx, query.substring(1).trim());
		}

		String txCode = null;
		String searchText = query;
		Set<Integer> scopedWindowIds = null;

		if (query.startsWith("/") && query.indexOf(' ') > 1) {
			int spaceIdx = query.indexOf(' ');
			txCode = query.substring(1, spaceIdx).trim();
			searchText = query.substring(spaceIdx + 1).trim();
		} else if (query.startsWith("/")) {
			searchText = query.substring(1).trim();
		} else {
			// Check for FIND verb with window + trailing term (e.g. "find sales order 80000")
			ParsedVerbQuery parsed = CommandFuzzyMatcher.parseVerbQuery(query, ctx);
			if (parsed.verbType() == VerbType.FIND) {
				String[] resolved = resolveFindVerbWindowScope(ctx, parsed.remainder());
				if (resolved != null) {
					scopedWindowIds = parseWindowIds(resolved[0]);
					searchText = resolved[1];
				} else {
					return List.of();
				}
			}
		}

		if (searchText.length() < 2) {
			return List.of();
		}

		return executeSearchDefinitions(ctx, context, txCode, searchText, scopedWindowIds);
	}

	private List<CommandItem> listTransactionCodeHints(Properties ctx, String partialCode) {
		List<CommandItem> hints = new ArrayList<>();
		Query query = new Query(ctx, I_AD_SearchDefinition.Table_Name, "TransactionCode IS NOT NULL", null)
				.setOnlyActiveRecords(true)
				.setOrderBy("TransactionCode");
		List<MSearchDefinition> definitions = query.list();
		String normPartial = partialCode.toLowerCase();
		int order = 0;
		for (MSearchDefinition def : definitions) {
			String code = def.getTransactionCode();
			if (Util.isEmpty(code, true)) {
				continue;
			}
			if (!normPartial.isEmpty()
					&& !code.toLowerCase().startsWith(normPartial)
					&& !def.getName().toLowerCase().contains(normPartial)) {
				continue;
			}
			String prefix = "/" + code + " ";
			hints.add(CommandItem.builder("doc:hint:" + code,
							prefix + "— " + def.getName(),
							CommandCategory.RECORD,
							new CommandAction.ApplyScopePrefix(prefix))
					.badge("Filter")
					.iconSclass(Icon.getIconSclass(Icon.SEARCH))
					.score(500 - (order++))
					.build());
		}

		if (!partialCode.isEmpty()) {
			hints.add(CommandItem.builder("doc:docno:" + partialCode,
							CommandPaletteMessages.get(ctx, "DocumentNo", "Document No") + ": " + partialCode,
							CommandCategory.RECORD,
							new CommandAction.DocumentNoSearch(partialCode))
					.badge("DocNo")
					.iconSclass(Icon.getIconSclass(Icon.FIND))
					.score(200)
					.build());
		}
		return hints;
	}

	private List<CommandItem> executeSearchDefinitions(Properties ctx, CommandContext context,
			String txCode, String searchText, Set<Integer> scopedWindowIds) {
		List<MSearchDefinition> definitions;
		if (txCode != null) {
			definitions = new Query(ctx, I_AD_SearchDefinition.Table_Name, "Upper(TransactionCode)=?", null)
					.setParameters(txCode.toUpperCase())
					.setOnlyActiveRecords(true)
					.list();
		} else if (scopedWindowIds != null && !scopedWindowIds.isEmpty()) {
			List<MSearchDefinition> all = new Query(ctx, I_AD_SearchDefinition.Table_Name, null, null)
					.setOnlyActiveRecords(true)
					.list();
			definitions = new ArrayList<>();
			for (MSearchDefinition def : all) {
				if (scopedWindowIds.contains(def.getAD_Window_ID())
						|| (def.getPO_Window_ID() > 0 && scopedWindowIds.contains(def.getPO_Window_ID()))) {
					definitions.add(def);
				}
			}
		} else {
			definitions = new Query(ctx, I_AD_SearchDefinition.Table_Name, "TransactionCode IS NULL", null)
					.setOnlyActiveRecords(true)
					.list();
		}

		List<ISearchProvider> providers = Core.getSearchProviders();
		int pageSize = MSysConfig.getIntValue(
				MSysConfig.MAX_RESULTS_PER_SEARCH_IN_DOCUMENT_CONTROLLER, 3, Env.getAD_Client_ID(ctx));
		List<CommandItem> items = new ArrayList<>();
		String normTerm = searchText.toLowerCase();

		for (MSearchDefinition msd : definitions) {
			if (context.isCancelled()) {
				return List.of();
			}
			for (ISearchProvider provider : providers) {
				if (!provider.accept(msd)) {
					continue;
				}
				List<SearchResult> results = provider.search(msd, searchText, pageSize, 0);
				if (results == null) {
					continue;
				}
				for (SearchResult sr : results) {
					if (sr == null || sr.getRecordId() < 0) {
						continue;
					}
					CommandItem item = toCommandItem(ctx, sr, normTerm);
					if (item != null) {
						items.add(item);
					}
				}
				break;
			}
		}
		return items;
	}

	private CommandItem toCommandItem(Properties ctx, SearchResult sr, String matchTerm) {
		String title = sr.getLabel() != null ? sr.getLabel() : "";
		MatchResult mr = CommandFuzzyMatcher.match(matchTerm, title, sr.getWindowName());
		int baseScore = sr.getRelevanceScore() > 0
				? (int) Math.min(900, 400 + sr.getRelevanceScore() * 100)
				: Math.max(200, mr.score());

		String richHtml = null;
		String scopedCss = null;
		if (sr.getAD_Message_ID() > 0) {
			richHtml = formatMessagePreview(ctx, sr);
		} else if (title.contains(MARKDOWN_OPENING_TAG) && title.contains(MARKDOWN_CLOSING_TAG)) {
			String md = title.replace(MARKDOWN_OPENING_TAG, "").replace(MARKDOWN_CLOSING_TAG, "").trim();
			richHtml = Core.getMarkdownRenderer().renderToHtml(md);
			title = sr.getName() != null ? sr.getName() : sr.getWindowName();
		}
		if (sr.getAD_Style_ID() > 0) {
			MStyle style = MStyle.get(sr.getAD_Style_ID());
			if (style != null) {
				scopedCss = style.buildStyle(ThemeManager.getTheme(), new DefaultEvaluatee(), false);
			}
		}

		CommandItem.Builder builder = CommandItem.builder(
						"doc:" + sr.getTableName() + ":" + sr.getRecordId(),
						title,
						CommandCategory.RECORD,
						new CommandAction.OpenWindowRecord(sr.getWindowId(), sr.getTableName(), sr.getRecordId(), null))
				.badge(sr.getWindowName())
				.iconSclass(Icon.getIconSclass(Icon.SEARCH))
				.highlightRanges(mr.highlights())
				.score(baseScore);
		if (!Util.isEmpty(richHtml, true)) {
			builder.richHtml(richHtml, scopedCss);
		}
		return builder.build();
	}

	private String formatMessagePreview(Properties ctx, SearchResult sr) {
		try {
			MMessage msg = MMessage.get(ctx, sr.getAD_Message_ID());
			if (msg == null) {
				return null;
			}
			String msgText = Msg.getMsg(Env.getAD_Language(ctx), msg.getValue());
			if (Util.isEmpty(msgText, true)) {
				return null;
			}
			boolean isMarkdown = msgText.trim().startsWith(MARKDOWN_OPENING_TAG)
					&& msgText.trim().endsWith(MARKDOWN_CLOSING_TAG);
			if (isMarkdown) {
				msgText = msgText.replace(MARKDOWN_OPENING_TAG, "").replace(MARKDOWN_CLOSING_TAG, "").trim();
			}
			// Strip optional header/footer markers for compact single-row preview
			msgText = stripTagBlock(msgText, "<#header>", "</#header>");
			msgText = stripTagBlock(msgText, "<#footer>", "</#footer>");

			MessageFormat mf = new MessageFormat(msgText, Env.getLanguage(ctx).getLocale());
			Format[] fmts = mf.getFormatsByArgumentIndex();
			Object[] args = new Object[fmts.length];
			if (sr.getValues() != null && sr.getValues().length >= args.length) {
				for (int i = 0; i < args.length; i++) {
					args[i] = sr.getValues()[i] != null ? sr.getValues()[i] : "";
				}
			}
			String formatted = mf.format(args);
			if (isMarkdown) {
				return Core.getMarkdownRenderer().renderToHtml(formatted);
			}
			return formatted;
		} catch (Exception e) {
			log.log(Level.FINE, "Failed to format search result preview", e);
			return null;
		}
	}

	private String stripTagBlock(String text, String openTag, String closeTag) {
		int start = text.indexOf(openTag);
		if (start < 0) {
			return text;
		}
		int end = text.indexOf(closeTag, start);
		if (end < 0) {
			return text;
		}
		return (text.substring(0, start) + text.substring(end + closeTag.length())).trim();
	}

	/**
	 * Resolve {@code "find sales order 80000"} against accessible window names from AD_Menu.
	 * Returns {@code [commaSeparatedWindowIds, trailingSearchTerm]} or null.
	 */
	private String[] resolveFindVerbWindowScope(Properties ctx, String remainder) {
		if (Util.isEmpty(remainder, true) || !remainder.contains(" ")) {
			return null;
		}
		MRole role = MRole.getDefault(ctx, false);
		if (role == null) {
			return null;
		}
		List<MMenu> windowMenus = new Query(ctx, MMenu.Table_Name, "Action=? AND AD_Window_ID IS NOT NULL", null)
				.setParameters(MMenu.ACTION_Window)
				.setOnlyActiveRecords(true)
				.list();

		int bestScore = 0;
		String bestTerm = null;
		Set<Integer> matchedIds = new HashSet<>();

		for (MMenu menu : windowMenus) {
			if (role.getWindowAccess(menu.getAD_Window_ID()) == null) {
				continue;
			}
			String label = menu.get_Translation(MMenu.COLUMNNAME_Name);
			FindSplitResult split = CommandFuzzyMatcher.matchWindowPrefixWithTrailingTerm(remainder, label);
			if (split == null) {
				continue;
			}
			int score = split.matchResult().score();
			if (score > bestScore) {
				bestScore = score;
				bestTerm = split.searchTerm();
				matchedIds.clear();
				matchedIds.add(menu.getAD_Window_ID());
			} else if (score == bestScore && split.searchTerm().equals(bestTerm)) {
				matchedIds.add(menu.getAD_Window_ID());
			}
		}

		if (matchedIds.isEmpty() || Util.isEmpty(bestTerm, true)) {
			return null;
		}
		StringBuilder ids = new StringBuilder();
		for (int id : matchedIds) {
			if (ids.length() > 0) ids.append(',');
			ids.append(id);
		}
		return new String[] { ids.toString(), bestTerm };
	}

	private Set<Integer> parseWindowIds(String csv) {
		Set<Integer> set = new HashSet<>();
		if (Util.isEmpty(csv, true)) {
			return set;
		}
		for (String part : csv.split(",")) {
			try {
				set.add(Integer.parseInt(part.trim()));
			} catch (NumberFormatException ignored) {
			}
		}
		return set;
	}
}
