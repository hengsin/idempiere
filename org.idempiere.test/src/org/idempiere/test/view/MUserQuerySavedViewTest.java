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

import org.compiere.model.MUserQuery;
import org.compiere.model.MUserQuery.ShareScope;
import org.compiere.util.Env;
import org.idempiere.test.AbstractTestCase;
import org.idempiere.view.SavedViewConfig;
import org.junit.jupiter.api.Test;

/**
 * Integration tests for {@link MUserQuery} Saved View persistence, scopes, and fork behavior.
 */
public class MUserQuerySavedViewTest extends AbstractTestCase {

	private static final int SALES_ORDER_TAB_ID = 186;

	@Test
	void testSaveLoadAndForkSavedView() {
		MUserQuery uq = new MUserQuery(Env.getCtx(), 0, getTrxName());
		uq.setName("Test Grouped View");
		uq.setAD_Tab_ID(SALES_ORDER_TAB_ID);
		uq.setAD_User_ID(Env.getAD_User_ID(Env.getCtx()));
		uq.setViewLayout(SavedViewConfig.LAYOUT_TABLE);
		SavedViewConfig cfg = new SavedViewConfig();
		cfg.setGroupByColumn("DocStatus");
		uq.setSavedViewConfig(cfg);
		uq.setCode("DocStatus<^>=<^>CO<^><^><^><^>");
		uq.saveEx();

		MUserQuery loaded = new MUserQuery(Env.getCtx(), uq.getAD_UserQuery_ID(), getTrxName());
		assertEquals(SavedViewConfig.LAYOUT_TABLE, loaded.getEffectiveViewLayout());
		assertEquals("DocStatus", loaded.getSavedViewConfig().getGroupByColumn());
		assertEquals(ShareScope.PRIVATE, loaded.getShareScope());
		assertTrue(loaded.userCanEdit());

		MUserQuery forked = loaded.forkForCurrentUser("Forked View");
		assertEquals(0, forked.getAD_UserQuery_ID());
		assertEquals(ShareScope.PRIVATE, forked.getShareScope());
		assertEquals(SavedViewConfig.LAYOUT_TABLE, forked.getEffectiveViewLayout());
		assertEquals("DocStatus", forked.getSavedViewConfig().getGroupByColumn());
		assertFalse(forked.isDefault());
		assertNotNull(forked.getCode());
	}
}
