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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.idempiere.view.FilterGroup;
import org.idempiere.view.FilterGroup.MatchMode;
import org.idempiere.view.FilterPredicate;
import org.idempiere.view.SavedViewConfig;
import org.idempiere.view.SavedViewConfig.ColumnConfig;
import org.idempiere.view.SavedViewConfig.ParameterValue;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link SavedViewConfig} JSON serialization and defaults.
 */
public class SavedViewConfigTest {

	@Test
	void testRoundTripJson() {
		SavedViewConfig cfg = new SavedViewConfig();
		cfg.setSortColumn("DateOrdered");
		cfg.setSortAscending(false);
		cfg.setGroupByColumn("DocStatus");
		cfg.setColumns(List.of(
				new ColumnConfig(100, "DocumentNo", true, "140px"),
				new ColumnConfig(101, "GrandTotal", true, "120px"),
				new ColumnConfig(102, "Description", false, null)));

		FilterGroup root = new FilterGroup(MatchMode.ALL);
		root.addPredicate(new FilterPredicate("DocStatus", FilterPredicate.OP_EQUAL, "CO", "Completed"));
		FilterGroup orChild = new FilterGroup(MatchMode.ANY);
		orChild.addPredicate(new FilterPredicate("GrandTotal", FilterPredicate.OP_GREATER, 100));
		orChild.addPredicate(FilterPredicate.datePreset("DateOrdered", FilterPredicate.PRESET_THIS_MONTH));
		root.addGroup(orChild);
		cfg.setFilterTree(root);

		cfg.getRendererProps().put("customPluginKey", "abc");

		String json = cfg.toJson();
		SavedViewConfig restored = SavedViewConfig.fromJson(json);

		assertEquals("DateOrdered", restored.getSortColumn());
		assertFalse(restored.isSortAscending());
		assertEquals("DocStatus", restored.getGroupByColumn());
		assertEquals(3, restored.getColumns().size());
		assertEquals("140px", restored.getColumns().get(0).getWidth());
		assertFalse(restored.getColumns().get(2).isVisible());
		assertNotNull(restored.getFilterTree());
		assertEquals(3, restored.getFilterTree().countPredicates());
		assertEquals("abc", restored.getRendererProps().get("customPluginKey"));
	}

	@Test
	void testNullAndMalformedJsonReturnDefaults() {
		SavedViewConfig empty = SavedViewConfig.fromJson(null);
		assertNotNull(empty);
		assertTrue(empty.isSortAscending());
		assertEquals(1, empty.getVersion());

		SavedViewConfig malformed = SavedViewConfig.fromJson("{not-valid-json");
		assertNotNull(malformed);
		assertEquals(1, malformed.getVersion());
	}

	@Test
	void testParameterValuesAndMatchAllRoundTrip() {
		SavedViewConfig cfg = new SavedViewConfig();
		Map<String, ParameterValue> params = new LinkedHashMap<>();
		params.put("Value", new ParameterValue("Standard", null));
		params.put("DateOrdered", new ParameterValue("2026-01-01 00:00:00.0", "2026-12-31 00:00:00.0"));
		cfg.setParameterValues(params);
		cfg.setMatchAllCriteria(Boolean.FALSE);

		SavedViewConfig restored = SavedViewConfig.fromJson(cfg.toJson());
		assertEquals(Boolean.FALSE, restored.getMatchAllCriteria());
		assertNotNull(restored.getParameterValues());
		assertEquals(2, restored.getParameterValues().size());
		assertEquals("Standard", restored.getParameterValues().get("Value").getValue());
		assertEquals("2026-12-31 00:00:00.0", restored.getParameterValues().get("DateOrdered").getValueTo());
	}
}
