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
package org.idempiere.test.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Properties;

import org.adempiere.model.ZoomInfoFactory;
import org.adempiere.webui.panel.EntitySummaryContext;
import org.adempiere.webui.panel.EntitySummaryDataLoader;
import org.adempiere.webui.panel.EntitySummaryDataLoader.ActivityBundle;
import org.adempiere.webui.panel.EntitySummaryDataLoader.ActivityItem;
import org.adempiere.webui.panel.EntitySummaryDataLoader.ActivityType;
import org.adempiere.webui.panel.EntitySummaryDataLoader.RelatedRowPreview;
import org.compiere.model.MBPartner;
import org.compiere.model.MChat;
import org.compiere.model.MChatEntry;
import org.compiere.model.MQuery;
import org.compiere.model.MTable;
import org.compiere.model.Query;
import org.compiere.model.X_AD_CtxHelp;
import org.compiere.util.Env;
import org.compiere.util.Trx;
import org.idempiere.test.AbstractTestCase;
import org.idempiere.test.DictionaryIDs;
import org.junit.jupiter.api.Test;

/**
 * Unit tests for {@link EntitySummaryDataLoader} and {@link EntitySummaryContext}.
 */
public class EntitySummaryDataLoaderTest extends AbstractTestCase {

	private EntitySummaryContext createJoeBlockContext(Properties ctx) {
		MTable table = MTable.get(ctx, MBPartner.Table_ID);
		MBPartner bp = MBPartner.get(ctx, DictionaryIDs.C_BPartner.JOE_BLOCK.id);
		assertNotNull(bp, "GardenWorld Joe Block BPartner should exist");
		return new EntitySummaryContext.Builder()
				.ctxType(X_AD_CtxHelp.CTXTYPE_Tab)
				.tableId(MBPartner.Table_ID)
				.tableName(MBPartner.Table_Name)
				.recordId(bp.getC_BPartner_ID())
				.recordUU(bp.getC_BPartner_UU())
				.windowId(table.getAD_Window_ID())
				.displayTitle(bp.getName())
				.build();
	}

	@Test
	public void testLoadZoomTargetsAndCache() {
		Properties ctx = Env.getCtx();
		EntitySummaryDataLoader loader = new EntitySummaryDataLoader();
		EntitySummaryContext context = createJoeBlockContext(ctx);

		assertTrue(context.hasActiveRecord());
		assertTrue(context.prefersSummaryTab());

		List<ZoomInfoFactory.ZoomInfo> targets = loader.loadZoomTargets(ctx, context);
		assertNotNull(targets);
		assertFalse(targets.isEmpty(), "Joe Block should have related zoom targets in GardenWorld");
		for (ZoomInfoFactory.ZoomInfo zi : targets) {
			assertTrue(zi.getRecordCount() > 0, "Returned zoom targets must have count > 0");
		}

		// Subsequent call hits per-session TTL cache
		List<ZoomInfoFactory.ZoomInfo> cached = loader.loadZoomTargets(ctx, context);
		assertSame(targets, cached, "Second call should return cached instance");

		loader.invalidate(ctx, context);
		assertNull(loader.getCachedZoomTargets(ctx, context), "Cache should be empty after invalidate()");
	}

	@Test
	public void testLoadRelatedRowsRespectsLimit() {
		Properties ctx = Env.getCtx();
		EntitySummaryDataLoader loader = new EntitySummaryDataLoader();
		EntitySummaryContext context = createJoeBlockContext(ctx);

		List<ZoomInfoFactory.ZoomInfo> targets = loader.loadZoomTargets(ctx, context);
		assertFalse(targets.isEmpty());

		for (ZoomInfoFactory.ZoomInfo target : targets) {
			List<RelatedRowPreview> rows = loader.loadRelatedRows(ctx, context, target);
			assertNotNull(rows);
			assertFalse(rows.isEmpty(), "Preview rows should be loaded for non-empty zoom target");
			assertTrue(rows.size() <= EntitySummaryDataLoader.MAX_RELATED_ROWS,
					"Preview rows must not exceed MAX_RELATED_ROWS");
			for (RelatedRowPreview row : rows) {
				assertNotNull(row.getTitle());
				assertFalse(row.getTitle().isEmpty());
				assertFalse(row.getTitle().matches(".*\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}.*"),
						"Preview row title should not contain raw SQL timestamp: " + row.getTitle());
			}
		}

		RelatedRowPreview firstRow = loader.loadRelatedRows(ctx, context, targets.get(0)).get(0);
		MQuery zoomQuery = EntitySummaryDataLoader.buildSingleRecordQuery(firstRow);
		assertNotNull(zoomQuery);
		assertEquals(firstRow.getTableName(), zoomQuery.getTableName());
	}

	@Test
	public void testActivityBundleAndInlineChatEntry() {
		Properties ctx = Env.getCtx();
		EntitySummaryDataLoader loader = new EntitySummaryDataLoader();
		EntitySummaryContext context = createJoeBlockContext(ctx);

		ActivityBundle initial = loader.loadActivityBundle(ctx, context);
		assertNotNull(initial);
		assertFalse(initial.getFeed().isEmpty(), "Activity feed should contain at least the creation milestone");

		// Verify descending chronological order
		for (int i = 1; i < initial.getFeed().size(); i++) {
			ActivityItem prev = initial.getFeed().get(i - 1);
			ActivityItem curr = initial.getFeed().get(i);
			if (prev.getTimestamp() != null && curr.getTimestamp() != null) {
				assertTrue(!prev.getTimestamp().before(curr.getTimestamp()),
						"Activity feed must be sorted newest first");
			}
		}

		// Capture pre-existing chat so we clean up cleanly
		MChat existingChat = new Query(ctx, MChat.Table_Name, "AD_Table_ID=? AND Record_ID=?", null)
				.setClient_ID()
				.setParameters(context.getTableId(), context.getRecordId())
				.first();
		String marker = "EntitySummaryTest-" + System.nanoTime();
		try {
			boolean saved = loader.addChatEntry(ctx, context, marker);
			assertTrue(saved, "addChatEntry should succeed");

			ActivityBundle updated = loader.loadActivityBundle(ctx, context);
			boolean found = updated.getFeed().stream()
					.anyMatch(item -> item.getType() == ActivityType.CHAT && marker.equals(item.getText()));
			assertTrue(found, "Newly added chat note should appear in refreshed activity feed");
		} finally {
			final boolean chatExisted = existingChat != null;
			Trx.run(trxName -> {
				MChat chat = new Query(ctx, MChat.Table_Name, "AD_Table_ID=? AND Record_ID=?", trxName)
						.setClient_ID()
						.setParameters(context.getTableId(), context.getRecordId())
						.first();
				if (chat != null) {
					List<MChatEntry> testEntries = new Query(ctx, MChatEntry.Table_Name, "CM_Chat_ID=? AND CharacterData=?", trxName)
							.setParameters(chat.getCM_Chat_ID(), marker)
							.list();
					for (MChatEntry e : testEntries) {
						e.deleteEx(true);
					}
					if (!chatExisted && chat.getEntries(true).length == 0) {
						chat.deleteEx(true);
					}
				}
			});
			loader.clearAll();
		}
	}

	@Test
	public void testEmptyContext() {
		Properties ctx = Env.getCtx();
		EntitySummaryDataLoader loader = new EntitySummaryDataLoader();
		EntitySummaryContext empty = EntitySummaryContext.empty(X_AD_CtxHelp.CTXTYPE_Home, 0, null);

		assertFalse(empty.hasActiveRecord());
		assertFalse(empty.prefersSummaryTab());
		assertTrue(loader.loadZoomTargets(ctx, empty).isEmpty());
		assertSame(ActivityBundle.EMPTY, loader.loadActivityBundle(ctx, empty));
	}
}
