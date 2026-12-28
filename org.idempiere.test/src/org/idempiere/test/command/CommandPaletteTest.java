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
package org.idempiere.test.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.compiere.model.MBPartner;
import org.compiere.model.MOrder;
import org.compiere.model.MQuery;
import org.compiere.model.SystemIDs;
import org.compiere.util.Env;
import org.idempiere.db.util.SQLFragment;
import org.idempiere.test.AbstractTestCase;
import org.idempiere.ui.command.CommandAction;
import org.idempiere.ui.command.CommandCategory;
import org.idempiere.ui.command.CommandContext;
import org.idempiere.ui.command.CommandFilterCompiler;
import org.idempiere.ui.command.CommandFuzzyMatcher;
import org.idempiere.ui.command.CommandFuzzyMatcher.FindSplitResult;
import org.idempiere.ui.command.CommandFuzzyMatcher.MatchResult;
import org.idempiere.ui.command.CommandFuzzyMatcher.ParsedVerbQuery;
import org.idempiere.ui.command.CommandFuzzyMatcher.VerbType;
import org.idempiere.ui.command.CommandItem;
import org.idempiere.ui.command.CommandRegistry;
import org.idempiere.ui.command.CommandScope;
import org.idempiere.ui.command.FilterPredicate;
import org.idempiere.ui.command.FilterPredicate.Operator;
import org.idempiere.ui.command.IAICommandProvider;
import org.idempiere.ui.command.ICommandProvider;
import org.idempiere.ui.zk.command.DocumentCommandProvider;
import org.idempiere.ui.zk.command.RecentItemsCommandProvider;
import org.idempiere.ui.zk.command.RelatedWindowItemsCommandProvider;
import org.junit.jupiter.api.Test;
import org.osgi.framework.BundleContext;
import org.osgi.framework.FrameworkUtil;
import org.osgi.framework.ServiceRegistration;

/**
 * JUnit 5 tests for the Unified Command Palette SPI, fuzzy matcher, filter compiler,
 * OSGi registry, and built-in Tier 1 providers.
 */
public class CommandPaletteTest extends AbstractTestCase {

	@Test
	public void testFuzzyMatcherRankingAndAccents() {
		MatchResult exact = CommandFuzzyMatcher.match("Sales Order", "Sales Order", null);
		MatchResult prefix = CommandFuzzyMatcher.match("Sales", "Sales Order", null);
		MatchResult wordPrefix = CommandFuzzyMatcher.match("Order", "Sales Order", null);
		MatchResult substring = CommandFuzzyMatcher.match("les O", "Sales Order", null);
		MatchResult multiToken = CommandFuzzyMatcher.match("order sales", "Sales Order", null);
		MatchResult fuzzy = CommandFuzzyMatcher.match("slord", "Sales Order", null);
		MatchResult accent = CommandFuzzyMatcher.match("cafe", "Café Setup", null);
		MatchResult noMatch = CommandFuzzyMatcher.match("zzzzzz", "Sales Order", null);

		assertTrue(exact.score() > prefix.score(), "Exact match should outrank prefix");
		assertTrue(prefix.score() > wordPrefix.score(), "Prefix match should outrank word boundary");
		assertTrue(wordPrefix.score() > substring.score(), "Word boundary should outrank substring");
		assertTrue(substring.score() > multiToken.score(), "Substring should outrank multi-token");
		assertTrue(multiToken.score() > fuzzy.score(), "Multi-token should outrank subsequence fuzzy");
		assertTrue(fuzzy.isMatch(), "Subsequence fuzzy match should succeed");
		assertFalse(fuzzy.highlights().isEmpty(), "Fuzzy match should include highlight ranges");
		assertTrue(accent.isMatch(), "Accent-folded query should match accented title");
		assertFalse(noMatch.isMatch(), "Non-matching query should return NO_MATCH");
	}

	@Test
	public void testVerbParsingAndFindSplit() {
		ParsedVerbQuery create = CommandFuzzyMatcher.parseVerbQuery("new sales order", Env.getCtx());
		assertEquals(VerbType.CREATE, create.verbType());
		assertEquals("sales order", create.remainder());

		ParsedVerbQuery find = CommandFuzzyMatcher.parseVerbQuery("find sales order 80000", Env.getCtx());
		assertEquals(VerbType.FIND, find.verbType());
		assertEquals("sales order 80000", find.remainder());

		FindSplitResult split = CommandFuzzyMatcher.matchWindowPrefixWithTrailingTerm(find.remainder(), "Sales Order");
		assertNotNull(split, "Expected find remainder to split into window + trailing term");
		assertEquals("sales order", split.windowQuery().toLowerCase());
		assertEquals("80000", split.searchTerm());
		assertTrue(split.matchResult().isMatch());
	}

	@Test
	public void testFilterCompilerParameterizedAndSecurityChecks() {
		CommandAction.OpenWindowWithFilter salesOrderFilter = new CommandAction.OpenWindowWithFilter(
				SystemIDs.WINDOW_SALES_ORDER,
				MOrder.Table_Name,
				List.of(
						new FilterPredicate("DocumentNo", Operator.STARTS_WITH, "8000"),
						new FilterPredicate("DocStatus", Operator.IN, List.of("CO", "IP")),
						new FilterPredicate("IsSOTrx", Operator.EQUALS, "Y"),
						new FilterPredicate("Description", Operator.IS_NOT_NULL, null)
				),
				"Test filter");

		MQuery query = CommandFilterCompiler.compile(Env.getCtx(), salesOrderFilter);
		assertNotNull(query);
		assertEquals(MOrder.Table_Name, query.getTableName());
		SQLFragment filter = query.getSQLFilter();
		assertTrue(filter.sqlClause().contains("?"), "Compiled MQuery must use parameterized bind variables: " + filter.sqlClause());
		assertFalse(filter.sqlClause().contains("8000"), "User filter value must not be interpolated into SQL: " + filter.sqlClause());
		assertTrue(filter.parameters().contains("8000%"), "Parameters must include bind value: " + filter.parameters());
		assertTrue(filter.parameters().contains("CO") && filter.parameters().contains("IP"));
		assertTrue(filter.parameters().contains("Y"));

		// Quick text find on Sales Order
		MQuery quick = CommandFilterCompiler.compileQuickTextFind(Env.getCtx(), SystemIDs.WINDOW_SALES_ORDER, "80000");
		assertNotNull(quick);
		SQLFragment quickFilter = quick.getSQLFilter();
		assertTrue(quickFilter.sqlClause().contains("UPPER("), "Quick find should use case-insensitive UPPER(...)");
		assertTrue(quickFilter.sqlClause().contains("LIKE ?"), "Quick find must bind LIKE parameter");
		assertFalse(quickFilter.sqlClause().contains("80000"), "Quick find value must not be interpolated");
		assertTrue(quickFilter.parameters().contains("%80000%"));

		// Reject SQL injection column name
		CommandAction.OpenWindowWithFilter badCol = new CommandAction.OpenWindowWithFilter(
				SystemIDs.WINDOW_BUSINESS_PARTNER,
				MBPartner.Table_Name,
				List.of(new FilterPredicate("1=1 OR Name", Operator.EQUALS, "x")),
				"bad");
		assertThrows(IllegalArgumentException.class, () -> CommandFilterCompiler.compile(Env.getCtx(), badCol));
	}

	@Test
	public void testOSGiRegistryAndAIProviderDiscovery() {
		BundleContext bundleContext = FrameworkUtil.getBundle(CommandPaletteTest.class).getBundleContext();
		boolean initialAI = CommandRegistry.hasAIProviders();

		ICommandProvider testProvider = new ICommandProvider() {
			@Override
			public String getId() {
				return "test.provider.high";
			}

			@Override
			public int getPriority() {
				return 1;
			}

			@Override
			public List<CommandItem> search(CommandContext context) {
				return List.of(CommandItem.builder("t:1", "Test Command", CommandCategory.NAVIGATION,
						new CommandAction.CustomAction(() -> { })).score(999).build());
			}
		};
		IAICommandProvider testAI = new IAICommandProvider() {
			@Override
			public String getId() {
				return "test.ai.provider";
			}

			@Override
			public String getDisplayName() {
				return "Test AI";
			}

			@Override
			public List<CommandItem> resolve(CommandContext context) {
				return List.of(CommandItem.builder("ai:1", "AI Suggestion", CommandCategory.AI,
						new CommandAction.InlineAnswer("Summary", "Read-only test answer", null)).build());
			}
		};

		ServiceRegistration<ICommandProvider> reg1 = bundleContext.registerService(ICommandProvider.class, testProvider, null);
		ServiceRegistration<IAICommandProvider> reg2 = bundleContext.registerService(IAICommandProvider.class, testAI, null);
		try {
			List<ICommandProvider> providers = CommandRegistry.getProviders();
			assertFalse(providers.isEmpty());
			assertEquals("test.provider.high", providers.get(0).getId(), "Lowest priority value should sort first");
			assertTrue(CommandRegistry.hasAIProviders(), "AI provider should be detected when registered");
		} finally {
			reg2.unregister();
			reg1.unregister();
		}
		assertEquals(initialAI, CommandRegistry.hasAIProviders(), "AI availability should return to prior state");
	}

	@Test
	public void testRelatedWindowItemsAndDocumentProviders() {
		// RelatedWindowItemsCommandProvider on Sales Order (C_Order)
		RelatedWindowItemsCommandProvider relatedProvider = new RelatedWindowItemsCommandProvider();
		CommandContext salesCtx = CommandContext.builder(Env.getCtx())
				.scope(CommandScope.ACTIONS)
				.query("Order")
				.activeWindow(1, SystemIDs.WINDOW_SALES_ORDER, "Sales Order", 0, MOrder.Table_ID, 0, null,
						MOrder.Table_ID, MOrder.Table_Name)
				.build();
		List<CommandItem> related = relatedProvider.search(salesCtx);
		assertNotNull(related);
		assertFalse(related.isEmpty(), "Sales Order should surface related AD metadata items (reports/processes/info/workflows)");
		assertFalse(related.stream().anyMatch(i -> "Order Print".equalsIgnoreCase(i.getTitle())),
				"Record-bound tab print process 'Order Print' must not appear in Related items");
		// Verify zero-query Sales Order related items
		CommandContext salesZeroCtx = CommandContext.builder(Env.getCtx())
				.scope(CommandScope.ACTIONS)
				.activeWindow(1, SystemIDs.WINDOW_SALES_ORDER, "Sales Order", 0, MOrder.Table_ID, 0, null,
						MOrder.Table_ID, MOrder.Table_Name)
				.build();
		List<CommandItem> relatedZero = relatedProvider.search(salesZeroCtx);
		assertFalse(relatedZero.isEmpty());
		assertFalse(relatedZero.stream().anyMatch(i -> "Order Print".equalsIgnoreCase(i.getTitle())));
		System.out.println("SalesOrder related (query='Order'): "
				+ related.stream().map(i -> i.getTitle() + " [" + i.getBadge() + "]").toList());

		CommandContext genCtx = CommandContext.builder(Env.getCtx())
				.scope(CommandScope.ACTIONS)
				.query("Generate")
				.activeWindow(1, SystemIDs.WINDOW_SALES_ORDER, "Sales Order", 0, MOrder.Table_ID, 0, null,
						MOrder.Table_ID, MOrder.Table_Name)
				.build();
		List<CommandItem> genItems = relatedProvider.search(genCtx);
		System.out.println("SalesOrder related (query='Generate'): "
				+ genItems.stream().map(i -> i.getTitle() + " [" + i.getBadge() + "]").toList());
		assertTrue(genItems.stream().anyMatch(i -> "Generate Shipments".equals(i.getTitle())
				&& "Process".equals(i.getBadge())),
				"Generate Shipments process should be discovered for Sales Order via AD_InfoProcess");
		for (CommandItem item : genItems) {
			if (item.getTitle() != null && (item.getTitle().startsWith("Generate Shipments (manual)")
					|| item.getTitle().startsWith("Generate Invoices (manual)"))) {
				assertEquals("Form", item.getBadge(), item.getTitle() + " should be badged Form, not Process or Info");
			}
		}

		// DocumentCommandProvider "/" hints & cancellation
		DocumentCommandProvider docProvider = new DocumentCommandProvider();
		CommandContext hintCtx = CommandContext.builder(Env.getCtx())
				.rawQuery("/")
				.query("/")
				.scope(CommandScope.RECORDS)
				.build();
		List<CommandItem> hints = docProvider.search(hintCtx);
		assertNotNull(hints);

		CommandContext cancelledCtx = CommandContext.builder(Env.getCtx())
				.rawQuery("Joe")
				.query("Joe")
				.scope(CommandScope.ALL)
				.cancelled(() -> true)
				.build();
		assertTrue(docProvider.search(cancelledCtx).isEmpty(), "Cancelled search should short-circuit with no results");

		// RecentItemsCommandProvider smoke check
		RecentItemsCommandProvider recentProvider = new RecentItemsCommandProvider();
		CommandContext zeroCtx = CommandContext.builder(Env.getCtx()).scope(CommandScope.ALL).build();
		assertNotNull(recentProvider.search(zeroCtx));
	}
}
