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

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.compiere.model.GridField;
import org.compiere.model.GridTab;
import org.compiere.model.GridWindow;
import org.compiere.model.GridWindowVO;
import org.compiere.util.Env;
import org.idempiere.test.AbstractTestCase;
import org.idempiere.view.SavedViewDataService;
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
}
