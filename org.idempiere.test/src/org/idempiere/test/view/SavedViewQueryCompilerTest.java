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
 * - hengsin                                                           *
 **********************************************************************/
package org.idempiere.test.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import org.compiere.model.MQuery;
import org.compiere.util.Env;
import org.idempiere.db.util.SQLFragment;
import org.idempiere.view.FilterGroup;
import org.idempiere.view.FilterGroup.MatchMode;
import org.idempiere.view.FilterPredicate;
import org.idempiere.view.SavedViewQueryCompiler;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link SavedViewQueryCompiler}.
 */
public class SavedViewQueryCompilerTest {

	@Test
	void testParseLegacyFlatCodeAndHistory() {
		String code = "DocStatus<^>!=<^>DR<^><^><^><^><~>IsActive<^>=<^>Y<^><^>AND<^><^><~><#>Month";
		FilterGroup group = SavedViewQueryCompiler.parseLegacyCode(code, null);
		assertEquals(3, group.getPredicates().size());
		assertEquals("DocStatus", group.getPredicates().get(0).getColumnName());
		assertEquals("!=", group.getPredicates().get(0).getOperator());
		assertEquals("DR", group.getPredicates().get(0).getValue());
		assertEquals(FilterPredicate.OP_HISTORY, group.getPredicates().get(2).getOperator());

		MQuery q = SavedViewQueryCompiler.compileToMQuery(Env.getCtx(), "C_Order", group, null, null, null);
		SQLFragment frag = q.getSQLFilter();
		assertTrue(frag.sqlClause().contains("?"));
		assertEquals(3, frag.parameters().size());
	}

	@Test
	void testParseLegacySqlPrefix() {
		FilterGroup group = SavedViewQueryCompiler.parseLegacyCode("@SQL=C_Order.GrandTotal > 1000", null);
		assertEquals(1, group.getPredicates().size());
		assertEquals(FilterPredicate.OP_RAW_SQL, group.getPredicates().get(0).getOperator());

		String back = SavedViewQueryCompiler.toLegacyCode(group);
		assertEquals("@SQL=C_Order.GrandTotal > 1000", back);
	}

	@Test
	void testHiddenTabRejected() {
		String code = "Name<^>=<^>Foo<^><^><^><^><^>hidden-tab-uu";
		assertThrows(IllegalArgumentException.class,
				() -> SavedViewQueryCompiler.parseLegacyCode(code, Set.of("hidden-tab-uu")));
	}

	@Test
	void testNestedAndOrCompilationUsesBoundParameters() {
		FilterGroup root = new FilterGroup(MatchMode.ALL);
		root.addPredicate(new FilterPredicate("IsSOTrx", FilterPredicate.OP_EQUAL, "Y"));
		FilterGroup any = new FilterGroup(MatchMode.ANY);
		any.addPredicate(new FilterPredicate("DocStatus", FilterPredicate.OP_EQUAL, "CO"));
		any.addPredicate(new FilterPredicate("DocStatus", FilterPredicate.OP_EQUAL, "IP"));
		root.addGroup(any);

		MQuery q = SavedViewQueryCompiler.compileToMQuery(Env.getCtx(), "C_Order", root, null, null, null);
		SQLFragment frag = q.getSQLFilter();
		assertTrue(frag.sqlClause().contains(" OR "));
		assertTrue(frag.sqlClause().contains(" AND "));
		assertEquals(3, frag.parameters().size());
	}

	@Test
	void testMultiSelectInCompilation() {
		FilterPredicate inPred = new FilterPredicate();
		inPred.setColumnName("DocStatus");
		inPred.setOperator(FilterPredicate.OP_IN);
		inPred.setValues(List.of("DR", "IP", "CO"));
		FilterGroup root = new FilterGroup(MatchMode.ALL);
		root.addPredicate(inPred);

		MQuery q = SavedViewQueryCompiler.compileToMQuery(Env.getCtx(), "C_Order", root, null, null, null);
		SQLFragment frag = q.getSQLFilter();
		assertTrue(frag.sqlClause().contains("IN (?,?,?)"));
		assertEquals(List.of("DR", "IP", "CO"), frag.parameters());
	}

	@Test
	void testDatePresetBounds() {
		Timestamp[] today = SavedViewQueryCompiler.resolveDatePresetBounds(
				FilterPredicate.PRESET_TODAY, LocalDate.of(2026, 12, 28));
		assertNotNull(today);
		assertEquals(LocalDate.of(2026, 12, 28), today[0].toLocalDateTime().toLocalDate());
		assertEquals(LocalDate.of(2026, 12, 28), today[1].toLocalDateTime().toLocalDate());

		Timestamp[] month = SavedViewQueryCompiler.resolveDatePresetBounds(
				FilterPredicate.PRESET_THIS_MONTH, LocalDate.of(2026, 2, 14));
		assertEquals(LocalDate.of(2026, 2, 1), month[0].toLocalDateTime().toLocalDate());
		assertEquals(LocalDate.of(2026, 2, 28), month[1].toLocalDateTime().toLocalDate());
	}

	@Test
	void testParseIncomingMQueryToChips() {
		MQuery incoming = new MQuery("C_Order");
		incoming.addRestriction("C_BPartner_ID", MQuery.EQUAL, 118, "Business Partner", "Joe Block");
		FilterGroup fg = SavedViewQueryCompiler.parseMQuery(incoming, null);
		assertEquals(1, fg.getPredicates().size());
		assertEquals("C_BPartner_ID", fg.getPredicates().get(0).getColumnName());
		assertEquals("Joe Block", fg.getPredicates().get(0).getDisplayValue());
	}

	@Test
	void testLikeUsesPrefixWildcardByDefault() {
		FilterGroup prefix = new FilterGroup(MatchMode.ALL);
		prefix.addPredicate(new FilterPredicate("Name", FilterPredicate.OP_LIKE, "C"));
		MQuery q1 = SavedViewQueryCompiler.compileToMQuery(Env.getCtx(), "C_BPartner", prefix, null, null, null);
		SQLFragment f1 = q1.getSQLFilter();
		assertEquals("(UPPER(C_BPartner.Name) LIKE ?)", f1.sqlClause());
		assertEquals(List.of("C%"), f1.parameters());

		FilterGroup explicit = new FilterGroup(MatchMode.ALL);
		explicit.addPredicate(new FilterPredicate("Name", FilterPredicate.OP_LIKE, "%c%"));
		MQuery q2 = SavedViewQueryCompiler.compileToMQuery(Env.getCtx(), "C_BPartner", explicit, null, null, null);
		SQLFragment f2 = q2.getSQLFilter();
		assertEquals("(UPPER(C_BPartner.Name) LIKE ?)", f2.sqlClause());
		assertEquals(List.of("%C%"), f2.parameters());
	}
}
