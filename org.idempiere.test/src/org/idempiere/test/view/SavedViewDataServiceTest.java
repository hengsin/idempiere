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

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.compiere.model.GridField;
import org.compiere.model.GridFieldVO;
import org.compiere.model.GridTab;
import org.compiere.model.GridWindow;
import org.compiere.model.GridWindowVO;
import org.compiere.model.MInfoColumn;
import org.compiere.model.MInfoWindow;
import org.compiere.util.DisplayType;
import org.compiere.util.Env;
import org.idempiere.test.AbstractTestCase;
import org.idempiere.view.SavedViewDataService;
import org.idempiere.view.SavedViewDataService.GroupRowData;
import org.idempiere.view.SavedViewDataService.TableGroupSummary;
import org.junit.jupiter.api.Test;

/**
 * Integration tests for {@link SavedViewDataService} against GardenWorld data.
 */
public class SavedViewDataServiceTest extends AbstractTestCase {

	private static final int SALES_ORDER_WINDOW_ID = 143;

	private GridTab openSalesOrderTab() {
		GridWindowVO vo = GridWindowVO.create(Env.getCtx(), 1, SALES_ORDER_WINDOW_ID);
		assertNotNull(vo);
		GridWindow gw = new GridWindow(vo);
		gw.initTab(0);
		return gw.getTab(0);
	}

	@Test
	void testLoadTableGroupsAndRecords() {
		GridTab tab = openSalesOrderTab();
		GridField docStatus = tab.getField("DocStatus");
		GridField grandTotal = tab.getField("GrandTotal");

		List<TableGroupSummary> groups = SavedViewDataService.loadTableGroups(
				Env.getCtx(), "C_Order", docStatus, List.of(grandTotal), null, null);
		assertFalse(groups.isEmpty());

		TableGroupSummary first = groups.get(0);
		assertTrue(first.recordCount() > 0);
		assertTrue(first.sums().containsKey("GrandTotal"));

		List<Integer> ids = SavedViewDataService.loadGroupRecordIds(
				Env.getCtx(), "C_Order", "C_Order_ID", docStatus, first.groupValue(),
				null, null, "DateOrdered", false, 0, 5);
		assertFalse(ids.isEmpty());
		assertTrue(ids.size() <= 5);
	}

	@Test
	void testLoadTableGroupsByDateColumn() {
		GridTab tab = openSalesOrderTab();
		GridField dateOrdered = tab.getField("DateOrdered");
		GridField grandTotal = tab.getField("GrandTotal");

		List<TableGroupSummary> groups = SavedViewDataService.loadTableGroups(
				Env.getCtx(), "C_Order", dateOrdered, List.of(grandTotal), null, null);
		assertFalse(groups.isEmpty());

		TableGroupSummary first = groups.get(0);
		assertTrue(first.recordCount() > 0);
		assertNotNull(first.displayLabel());

		List<Integer> ids = SavedViewDataService.loadGroupRecordIds(
				Env.getCtx(), "C_Order", "C_Order_ID", dateOrdered, first.groupValue(),
				null, null, "DocumentNo", true, 0, 5);
		assertFalse(ids.isEmpty());
		assertTrue(ids.size() <= 5);
	}

	@Test
	void testLoadTableGroupsAndRowsFromMultiTableSql() {
		GridTab tab = openSalesOrderTab();
		GridField docStatus = tab.getField("DocStatus");
		GridField grandTotal = tab.getField("GrandTotal");
		GridField documentNo = tab.getField("DocumentNo");

		String fromClause = "C_Order o INNER JOIN C_BPartner bp ON (o.C_BPartner_ID=bp.C_BPartner_ID)";
		String whereClause = "o.IsActive=?";
		List<Object> params = List.of("Y");
		Map<String, String> colMap = Map.of(
				"DocStatus", "o.DocStatus",
				"GrandTotal", "o.GrandTotal",
				"DocumentNo", "o.DocumentNo");

		// Standard multi-table SQL (InfoWindow passes table alias "o" to MRole.addAccessSQL)
		List<TableGroupSummary> groups = SavedViewDataService.loadTableGroupsFromSql(
				Env.getCtx(), fromClause, whereClause, params, "o", null, false,
				"o.C_Order_ID", docStatus, "o.DocStatus", List.of(grandTotal), colMap);
		assertFalse(groups.isEmpty());
		TableGroupSummary first = groups.get(0);
		assertTrue(first.recordCount() > 0);
		assertTrue(first.sums().containsKey("GrandTotal"));

		List<GroupRowData> rows = SavedViewDataService.loadGroupRowsFromSql(
				Env.getCtx(), fromClause, whereClause, params, "o", null, false,
				"o.C_Order_ID", docStatus, "o.DocStatus", first.groupValue(),
				List.of(documentNo, grandTotal), colMap, "o.DocumentNo", true, 0, 5);
		assertFalse(rows.isEmpty());
		assertTrue(rows.size() <= 5);
		assertTrue(rows.get(0).recordId() > 0);
		assertNotNull(rows.get(0).values().get("DocumentNo"));

		// DISTINCT subquery path
		List<TableGroupSummary> distinctGroups = SavedViewDataService.loadTableGroupsFromSql(
				Env.getCtx(), fromClause, whereClause, params, "o", null, true,
				"o.C_Order_ID", docStatus, "o.DocStatus", List.of(grandTotal), colMap);
		assertEquals(groups.size(), distinctGroups.size());

		List<GroupRowData> distinctRows = SavedViewDataService.loadGroupRowsFromSql(
				Env.getCtx(), fromClause, whereClause, params, "o", null, true,
				"o.C_Order_ID", docStatus, "o.DocStatus", first.groupValue(),
				List.of(documentNo), colMap, null, true, 0, 5);
		assertFalse(distinctRows.isEmpty());
	}

	@Test
	void testRealOrderAndProductInfoWindowGrouping() {
		// 1. Order Info (C_Order): group by C_BPartner_ID (ref 200163 ChosenMultipleSelectionSearch)
		MInfoWindow orderIw = MInfoWindow.get("C_Order", getTrxName());
		assertNotNull(orderIw);
		MInfoColumn bpCol = null;
		MInfoColumn totalCol = null;
		MInfoColumn docNoCol = null;
		for (MInfoColumn c : orderIw.getInfoColumns()) {
			if ("C_BPartner_ID".equals(c.getColumnName()) && bpCol == null)
				bpCol = c;
			else if ("GrandTotal".equals(c.getColumnName()) && c.isDisplayed() && totalCol == null)
				totalCol = c;
			else if ("DocumentNo".equals(c.getColumnName()) && docNoCol == null)
				docNoCol = c;
		}
		assertNotNull(bpCol);
		assertNotNull(totalCol);
		assertNotNull(docNoCol);

		GridField bpField = new GridField(GridFieldVO.createParameter(Env.getCtx(), 1, 0, orderIw.getAD_InfoWindow_ID(),
				0, bpCol.getColumnName(), bpCol.getName(), bpCol.getAD_Reference_ID(),
				bpCol.getAD_Reference_Value_ID(), false, false, null));
		GridField totalField = new GridField(GridFieldVO.createParameter(Env.getCtx(), 1, 0, orderIw.getAD_InfoWindow_ID(),
				0, totalCol.getColumnName(), totalCol.getName(), totalCol.getAD_Reference_ID(),
				totalCol.getAD_Reference_Value_ID(), false, false, null));
		GridField docNoField = new GridField(GridFieldVO.createParameter(Env.getCtx(), 1, 0, orderIw.getAD_InfoWindow_ID(),
				0, docNoCol.getColumnName(), docNoCol.getName(), docNoCol.getAD_Reference_ID(),
				docNoCol.getAD_Reference_Value_ID(), false, false, null));

		Map<String, String> orderColMap = Map.of(
				"C_BPartner_ID", "o.C_BPartner_ID",
				"GrandTotal", "o.GrandTotal",
				"DocumentNo", "o.DocumentNo");
		List<TableGroupSummary> orderGroups = SavedViewDataService.loadTableGroupsFromSql(
				Env.getCtx(), orderIw.getFromClause(), "o.IsActive='Y'", List.of(), "o",
				orderIw.getOtherClause(), orderIw.isDistinct(), "o.C_Order_ID",
				bpField, "o.C_BPartner_ID", List.of(totalField), orderColMap);
		assertFalse(orderGroups.isEmpty());
		TableGroupSummary firstBp = orderGroups.get(0);
		assertTrue(firstBp.recordCount() > 0);
		// Ensure ChosenMultipleSelectionSearch (200163) resolves display label instead of raw numeric ID
		assertFalse(firstBp.displayLabel().matches("\\d+"),
				"Expected Business Partner name, got raw ID: " + firstBp.displayLabel());

		List<GroupRowData> bpRows = SavedViewDataService.loadGroupRowsFromSql(
				Env.getCtx(), orderIw.getFromClause(), "o.IsActive='Y'", List.of(), "o",
				orderIw.getOtherClause(), orderIw.isDistinct(), "o.C_Order_ID",
				bpField, "o.C_BPartner_ID", firstBp.groupValue(),
				List.of(docNoField, totalField), orderColMap, "o.DocumentNo", true, 0, 5);
		assertFalse(bpRows.isEmpty());

		// Ensure real Order Info C_BPartner_ID (ChosenMultipleSelectionSearch) compiles multi-select CSV to Integer IN
		assertEquals(DisplayType.ChosenMultipleSelectionSearch, bpField.getDisplayType());
		org.idempiere.view.FilterGroup multiBpGroup = new org.idempiere.view.FilterGroup(
				org.idempiere.view.FilterGroup.MatchMode.ALL);
		multiBpGroup.addPredicate(new org.idempiere.view.FilterPredicate(
				"C_BPartner_ID", org.idempiere.view.FilterPredicate.OP_EQUAL, "118,112"));
		org.idempiere.db.util.SQLFragment multiBpFrag = org.idempiere.view.SavedViewQueryCompiler.compileToSQLFragment(
				Env.getCtx(), "o", multiBpGroup, new GridField[] { bpField }, orderColMap);
		assertEquals("o.C_BPartner_ID IN (?,?)", multiBpFrag.sqlClause());
		assertEquals(List.of(118, 112), multiBpFrag.parameters());
		List<TableGroupSummary> filteredGroups = SavedViewDataService.loadTableGroupsFromSql(
				Env.getCtx(), orderIw.getFromClause(), "o.IsActive='Y' AND (" + multiBpFrag.sqlClause() + ")",
				multiBpFrag.parameters(), "o", orderIw.getOtherClause(), orderIw.isDistinct(), "o.C_Order_ID",
				bpField, "o.C_BPartner_ID", List.of(totalField), orderColMap);
		assertFalse(filteredGroups.isEmpty());

		// 2. Product Info (M_Product): group by M_Product_Category_ID with subquery sum column safely skipped
		MInfoWindow prodIw = MInfoWindow.get("M_Product", getTrxName());
		assertNotNull(prodIw);
		GridField catField = new GridField(GridFieldVO.createParameter(Env.getCtx(), 1, 0, prodIw.getAD_InfoWindow_ID(),
				0, "M_Product_Category_ID", "Product Category", DisplayType.TableDir, 0, false, false, null));
		GridField unconfirmedField = new GridField(GridFieldVO.createParameter(Env.getCtx(), 1, 0, prodIw.getAD_InfoWindow_ID(),
				0, "QtyUnconfirmed", "Unconfirmed Qty", DisplayType.Quantity, 0, false, false, null));
		Map<String, String> prodColMap = new HashMap<>();
		prodColMap.put("M_Product_Category_ID", "p.M_Product_Category_ID");
		prodColMap.put("QtyUnconfirmed", "(SELECT SUM(c.TargetQty) FROM M_InOutLineConfirm c)");

		List<TableGroupSummary> prodGroups = SavedViewDataService.loadTableGroupsFromSql(
				Env.getCtx(), "M_Product p", "p.IsActive='Y'", List.of(), "p",
				null, false, "p.M_Product_ID",
				catField, "p.M_Product_Category_ID", List.of(unconfirmedField), prodColMap);
		assertFalse(prodGroups.isEmpty());
		assertTrue(prodGroups.get(0).sums().isEmpty());
	}
}
