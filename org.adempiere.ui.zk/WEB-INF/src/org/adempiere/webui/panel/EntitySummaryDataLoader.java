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
package org.adempiere.webui.panel;

import java.math.BigDecimal;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

import org.adempiere.model.ZoomInfoFactory;
import org.compiere.model.MAttachment;
import org.compiere.model.MAttachmentEntry;
import org.compiere.model.MChat;
import org.compiere.model.MChatEntry;
import org.compiere.model.MColumn;
import org.compiere.model.MQuery;
import org.compiere.model.MRequest;
import org.compiere.model.MRole;
import org.compiere.model.MTab;
import org.compiere.model.MTable;
import org.compiere.model.MUser;
import org.compiere.model.MWindow;
import org.compiere.model.PO;
import org.compiere.model.Query;
import org.compiere.model.SystemIDs;
import org.compiere.process.DocumentEngine;
import org.compiere.util.CLogger;
import org.compiere.util.DB;
import org.compiere.util.DisplayType;
import org.compiere.util.Env;
import org.compiere.util.Msg;
import org.compiere.util.Trx;
import org.compiere.util.Util;
import org.idempiere.db.util.SQLFragment;

import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;

/**
 * Headless data loader and bounded per-session TTL cache powering the
 * unified contextual right panel's Summary tab.
 * <p>
 * Kept free of ZK component dependencies so it can be extracted into
 * {@code org.adempiere.base} for REST/MCP reuse in Phase 3.
 */
public class EntitySummaryDataLoader {

	private static final CLogger log = CLogger.getCLogger(EntitySummaryDataLoader.class);

	public static final int MAX_RELATED_ROWS = 5;
	public static final int MAX_CHAT_ENTRIES = 10;
	public static final int MAX_CHANGELOG_ENTRIES = 10;
	public static final int MAX_OPEN_REQUESTS = 5;
	public static final int MAX_ACTIVITY_ITEMS = 15;
	private static final int CACHE_TTL_SECONDS = 45;
	private static final int CACHE_MAX_SIZE = 50;

	private final Cache<String, List<ZoomInfoFactory.ZoomInfo>> zoomTargetsCache = CacheBuilder.newBuilder()
			.expireAfterWrite(CACHE_TTL_SECONDS, TimeUnit.SECONDS)
			.maximumSize(CACHE_MAX_SIZE)
			.build();

	private final Cache<String, List<RelatedRowPreview>> relatedRowsCache = CacheBuilder.newBuilder()
			.expireAfterWrite(CACHE_TTL_SECONDS, TimeUnit.SECONDS)
			.maximumSize(CACHE_MAX_SIZE * 2L)
			.build();

	private final Cache<String, ActivityBundle> activityCache = CacheBuilder.newBuilder()
			.expireAfterWrite(CACHE_TTL_SECONDS, TimeUnit.SECONDS)
			.maximumSize(CACHE_MAX_SIZE)
			.build();

	/**
	 * Load non-empty zoom targets for the active record (cached per session with short TTL).
	 * @param ctx context
	 * @param context summary context
	 * @return list of zoom targets with count > 0
	 */
	public List<ZoomInfoFactory.ZoomInfo> loadZoomTargets(Properties ctx, EntitySummaryContext context) {
		if (context == null || !context.hasActiveRecord()) {
			return Collections.emptyList();
		}
		String key = context.getCacheKey(ctx);
		List<ZoomInfoFactory.ZoomInfo> cached = zoomTargetsCache.getIfPresent(key);
		if (cached != null) {
			return cached;
		}

		PO po = context.loadPO(ctx);
		if (po == null) {
			return Collections.emptyList();
		}

		MRole role = MRole.getDefault(ctx, false);
		List<ZoomInfoFactory.ZoomInfo> result = new ArrayList<>();
		try {
			List<ZoomInfoFactory.ZoomInfo> infos = ZoomInfoFactory.retrieveZoomInfos(po, context.getWindowId());
			for (ZoomInfoFactory.ZoomInfo zi : infos) {
				if (zi == null || zi.query == null || zi.getRecordCount() <= 0) {
					continue;
				}
				if (role != null) {
					Boolean winAccess = role.getWindowAccess(zi.windowId);
					if (winAccess == null) {
						continue;
					}
				}
				result.add(zi);
			}
		} catch (Exception e) {
			log.log(Level.WARNING, "Failed to retrieve zoom targets for " + context.getTableName() + "#" + context.getRecordId(), e);
		}

		List<ZoomInfoFactory.ZoomInfo> unmodifiable = Collections.unmodifiableList(result);
		zoomTargetsCache.put(key, unmodifiable);
		return unmodifiable;
	}

	/**
	 * Return cached zoom targets if present without querying the database.
	 * @param ctx context
	 * @param context summary context
	 * @return cached targets or null
	 */
	public List<ZoomInfoFactory.ZoomInfo> getCachedZoomTargets(Properties ctx, EntitySummaryContext context) {
		if (context == null || !context.hasActiveRecord()) {
			return Collections.emptyList();
		}
		return zoomTargetsCache.getIfPresent(context.getCacheKey(ctx));
	}

	/**
	 * Lazily load up to {@link #MAX_RELATED_ROWS} preview rows for a specific zoom target.
	 * @param ctx context
	 * @param context summary context
	 * @param zoomInfo selected zoom target
	 * @return list of row previews
	 */
	public List<RelatedRowPreview> loadRelatedRows(Properties ctx, EntitySummaryContext context, ZoomInfoFactory.ZoomInfo zoomInfo) {
		if (context == null || zoomInfo == null || zoomInfo.query == null) {
			return Collections.emptyList();
		}
		String cacheKey = buildRelatedRowsCacheKey(ctx, context, zoomInfo);
		List<RelatedRowPreview> cached = relatedRowsCache.getIfPresent(cacheKey);
		if (cached != null) {
			return cached;
		}

		MRole role = MRole.getDefault(ctx, false);
		if (role != null && role.getWindowAccess(zoomInfo.windowId) == null) {
			return Collections.emptyList();
		}

		MTable table = resolveTargetTable(ctx, zoomInfo);
		if (table == null) {
			return Collections.emptyList();
		}
		if (role != null && !role.isTableAccess(table.getAD_Table_ID(), true)) {
			return Collections.emptyList();
		}

		String[] keyCols = table.getKeyColumns();
		if (keyCols == null || keyCols.length == 0) {
			return Collections.emptyList();
		}
		String keyCol = keyCols[0];
		boolean uuidKeyTable = table.isUUIDKeyTable();

		List<String> idCols = pickIdentifierColumns(table, keyCol);
		String docStatusCol = hasPhysicalColumn(table, "DocStatus") ? "DocStatus" : null;
		String dateCol = pickFirstPhysicalColumn(table, "DateOrdered", "DateInvoiced", "DateTrx", "MovementDate", "Created");
		String amtCol = hasPhysicalColumn(table, "GrandTotal") ? "GrandTotal" : (hasPhysicalColumn(table, "TotalLines") ? "TotalLines" : null);
		String orderCol = hasPhysicalColumn(table, "Updated") ? "Updated" : keyCol;

		Set<String> selectCols = new LinkedHashSet<>();
		selectCols.add(keyCol);
		selectCols.addAll(idCols);
		if (docStatusCol != null) {
			selectCols.add(docStatusCol);
		}
		if (dateCol != null) {
			selectCols.add(dateCol);
		}
		if (amtCol != null) {
			selectCols.add(amtCol);
		}

		String tableName = table.getTableName();
		StringBuilder sql = new StringBuilder("SELECT ");
		boolean first = true;
		for (String col : selectCols) {
			if (!first) {
				sql.append(", ");
			}
			sql.append(tableName).append(".").append(col);
			first = false;
		}
		sql.append(" FROM ").append(tableName);

		SQLFragment filter = zoomInfo.query.getSQLFilter(true);
		List<Object> params = new ArrayList<>();
		if (filter != null && !Util.isEmpty(filter.sqlClause(), true)) {
			sql.append(" WHERE (").append(filter.sqlClause()).append(")");
			if (filter.parameters() != null) {
				params.addAll(filter.parameters());
			}
		}

		String finalSql = role != null
				? role.addAccessSQL(sql.toString(), tableName, MRole.SQL_FULLYQUALIFIED, MRole.SQL_RO)
				: sql.toString();
		finalSql = finalSql + " ORDER BY " + tableName + "." + orderCol + " DESC";
		finalSql = DB.getDatabase().addPagingSQL(finalSql, 1, MAX_RELATED_ROWS);

		Map<String, String> docStatusMap = docStatusCol != null ? loadDocStatusLabels() : Collections.emptyMap();
		SimpleDateFormat dateFmt = DisplayType.getDateFormat(DisplayType.Date, Env.getLanguage(ctx));
		DecimalFormat amtFmt = DisplayType.getNumberFormat(DisplayType.Amount, Env.getLanguage(ctx));

		List<RelatedRowPreview> rows = new ArrayList<>();
		PreparedStatement pstmt = null;
		ResultSet rs = null;
		try {
			pstmt = DB.prepareStatement(finalSql, null);
			DB.setParameters(pstmt, params);
			rs = pstmt.executeQuery();
			while (rs.next()) {
				int recId = -1;
				String recUU = null;
				if (uuidKeyTable) {
					recUU = rs.getString(keyCol);
				} else {
					Object keyVal = rs.getObject(keyCol);
					if (keyVal instanceof Number) {
						recId = ((Number) keyVal).intValue();
					}
				}

				StringBuilder titleBuf = new StringBuilder();
				for (String col : idCols) {
					Object val = rs.getObject(col);
					if (val != null) {
						String s = val instanceof Timestamp ? dateFmt.format((Timestamp) val) : val.toString().trim();
						if (!s.isEmpty()) {
							if (titleBuf.length() > 0) {
								titleBuf.append(" — ");
							}
							titleBuf.append(s);
						}
					}
				}
				if (titleBuf.length() == 0) {
					titleBuf.append(recId > 0 ? "#" + recId : String.valueOf(recUU));
				}

				List<String> subParts = new ArrayList<>();
				if (docStatusCol != null) {
					String ds = rs.getString(docStatusCol);
					if (!Util.isEmpty(ds)) {
						subParts.add(docStatusMap.getOrDefault(ds, ds));
					}
				}
				if (dateCol != null) {
					Timestamp ts = rs.getTimestamp(dateCol);
					if (ts != null) {
						subParts.add(dateFmt.format(ts));
					}
				}
				if (amtCol != null) {
					BigDecimal amt = rs.getBigDecimal(amtCol);
					if (amt != null) {
						subParts.add(amtFmt.format(amt));
					}
				}
				String subtitle = String.join(" · ", subParts);
				rows.add(new RelatedRowPreview(tableName, keyCol, recId, recUU, titleBuf.toString(), subtitle));
			}
		} catch (SQLException e) {
			log.log(Level.WARNING, "Failed to load related rows for " + zoomInfo.destinationDisplay, e);
		} finally {
			DB.close(rs, pstmt);
		}

		List<RelatedRowPreview> unmodifiable = Collections.unmodifiableList(rows);
		relatedRowsCache.put(cacheKey, unmodifiable);
		return unmodifiable;
	}

	/**
	 * Load attachments, chat entries, status transitions, and open requests for the active record.
	 * @param ctx context
	 * @param context summary context
	 * @return aggregated {@link ActivityBundle}
	 */
	public ActivityBundle loadActivityBundle(Properties ctx, EntitySummaryContext context) {
		if (context == null || !context.hasActiveRecord()) {
			return ActivityBundle.EMPTY;
		}
		String key = context.getCacheKey(ctx);
		ActivityBundle cached = activityCache.getIfPresent(key);
		if (cached != null) {
			return cached;
		}

		int tableId = context.getTableId();
		int recordId = context.getRecordId();
		String recordUU = context.getRecordUU();
		MRole role = MRole.getDefault(ctx, false);

		// 1. Attachments
		List<AttachmentPreview> attachments = new ArrayList<>();
		int attachmentId = 0;
		try {
			MAttachment att = MAttachment.get(ctx, tableId, recordId, recordUU, null);
			if (att != null && att.getAD_Attachment_ID() > 0) {
				attachmentId = att.getAD_Attachment_ID();
				MAttachmentEntry[] entries = att.getEntries();
				if (entries != null) {
					for (int i = 0; i < entries.length; i++) {
						MAttachmentEntry entry = entries[i];
						if (entry != null) {
							attachments.add(new AttachmentPreview(i, entry.getName(), entry.getSize(), entry.getContentType()));
						}
					}
				}
			}
		} catch (Exception e) {
			log.log(Level.WARNING, "Failed to load attachments for " + tableId + "/" + recordId, e);
		}

		List<ActivityItem> feed = new ArrayList<>();

		// 2. Chat entries
		int chatId = 0;
		try {
			MChat chat = findChat(ctx, tableId, recordId, recordUU);
			if (chat != null) {
				chatId = chat.getCM_Chat_ID();
				List<MChatEntry> entries = new Query(ctx, MChatEntry.Table_Name, "CM_Chat_ID=?", null)
						.setParameters(chatId)
						.setOnlyActiveRecords(true)
						.setOrderBy(MChatEntry.COLUMNNAME_Created + " DESC")
						.setPageSize(MAX_CHAT_ENTRIES)
						.list();
				for (MChatEntry entry : entries) {
					String author = MUser.getNameOfUser(entry.getCreatedBy());
					String text = entry.getCharacterData();
					feed.add(new ActivityItem(ActivityType.CHAT, entry.getCreated(), author,
							text != null ? text : "", null, -1, null));
				}
			}
		} catch (Exception e) {
			log.log(Level.WARNING, "Failed to load chat entries for " + tableId + "/" + recordId, e);
		}

		// 3. ChangeLog DocStatus transitions + creation milestone
		if (role != null && role.isShowChangeLog()) {
			try {
				loadDocStatusChanges(ctx, tableId, recordId, recordUU, feed);
			} catch (Exception e) {
				log.log(Level.WARNING, "Failed to load change log for " + tableId + "/" + recordId, e);
			}
		}
		PO po = context.loadPO(ctx);
		if (po != null && po.getCreated() != null) {
			String creator = MUser.getNameOfUser(po.getCreatedBy());
			String createdMsg = Msg.getMsg(ctx, "Created");
			feed.add(new ActivityItem(ActivityType.STATUS, po.getCreated(), creator, createdMsg, null, -1, null));
		}

		// 4. Open Requests
		int openRequestCount = 0;
		int totalRequestCount = 0;
		if (role != null && role.isTableAccess(MRequest.Table_ID, true)
				&& role.getWindowAccess(SystemIDs.WINDOW_REQUESTS_ALL) != null) {
			try {
				StringBuilder whereBuf = new StringBuilder();
				List<Object> reqParams = new ArrayList<>();
				int[] counts = MRequest.getRequestCount(tableId, recordId, recordUU, whereBuf, reqParams, null);
				int inactiveCount = counts[0];
				openRequestCount = counts[1];
				totalRequestCount = openRequestCount + inactiveCount;

				if (openRequestCount > 0 && whereBuf.length() > 0) {
					String openWhere = "(" + whereBuf + ") AND Processed=?";
					List<Object> openParams = new ArrayList<>(reqParams);
					openParams.add("N");
					List<MRequest> requests = new Query(ctx, MRequest.Table_Name, openWhere, null)
							.setParameters(openParams)
							.setApplyAccessFilter(true, false)
							.setOrderBy(MRequest.COLUMNNAME_Updated + " DESC")
							.setPageSize(MAX_OPEN_REQUESTS)
							.list();
					for (MRequest req : requests) {
						String author = req.getSalesRep_ID() > 0
								? MUser.getNameOfUser(req.getSalesRep_ID())
								: MUser.getNameOfUser(req.getCreatedBy());
						String summary = req.getDocumentNo() + ": " + (req.getSummary() != null ? req.getSummary() : "");
						feed.add(new ActivityItem(ActivityType.REQUEST, req.getUpdated(), author, summary,
								MRequest.Table_Name, req.getR_Request_ID(), req.getR_Request_UU()));
					}
				}
			} catch (Exception e) {
				log.log(Level.WARNING, "Failed to load open requests for " + tableId + "/" + recordId, e);
			}
		}

		feed.sort(Comparator.comparing(ActivityItem::getTimestamp,
				Comparator.nullsLast(Comparator.reverseOrder())));
		if (feed.size() > MAX_ACTIVITY_ITEMS) {
			feed = new ArrayList<>(feed.subList(0, MAX_ACTIVITY_ITEMS));
		}

		ActivityBundle bundle = new ActivityBundle(
				attachmentId,
				chatId,
				openRequestCount,
				totalRequestCount,
				Collections.unmodifiableList(attachments),
				Collections.unmodifiableList(feed));
		activityCache.put(key, bundle);
		return bundle;
	}

	/**
	 * Append a new {@link MChatEntry} to the active record inside a transaction,
	 * creating the parent {@link MChat} if needed, and invalidate cached activity data.
	 * @param ctx context
	 * @param context summary context
	 * @param message chat entry text
	 * @return true if saved successfully
	 */
	public boolean addChatEntry(Properties ctx, EntitySummaryContext context, String message) {
		if (context == null || !context.hasActiveRecord() || Util.isEmpty(message, true)) {
			return false;
		}
		final String trimmed = message.trim();
		final int tableId = context.getTableId();
		final int recordId = context.getRecordId();
		final String recordUU = context.getRecordUU();
		final String description = context.getDisplayTitle() != null ? context.getDisplayTitle() : "";

		Trx.run(trxName -> {
			MChat chat = findChat(ctx, tableId, recordId, recordUU, trxName);
			if (chat == null) {
				chat = new MChat(ctx, tableId, Math.max(recordId, 0), recordUU, description, trxName);
				chat.saveEx();
			}
			MChatEntry entry = new MChatEntry(chat, trimmed);
			entry.set_TrxName(trxName);
			entry.saveEx();
		});

		invalidateActivity(ctx, context);
		return true;
	}

	/**
	 * Invalidate all caches for a specific context.
	 * @param ctx context
	 * @param context summary context
	 */
	public void invalidate(Properties ctx, EntitySummaryContext context) {
		if (context == null) {
			return;
		}
		String key = context.getCacheKey(ctx);
		zoomTargetsCache.invalidate(key);
		activityCache.invalidate(key);
		String prefix = key + "|";
		relatedRowsCache.asMap().keySet().removeIf(k -> k.startsWith(prefix));
	}

	/**
	 * Invalidate only the activity cache for a specific context.
	 * @param ctx context
	 * @param context summary context
	 */
	public void invalidateActivity(Properties ctx, EntitySummaryContext context) {
		if (context == null) {
			return;
		}
		activityCache.invalidate(context.getCacheKey(ctx));
	}

	/**
	 * Clear all session caches (called on logout or desktop cleanup).
	 */
	public void clearAll() {
		zoomTargetsCache.invalidateAll();
		relatedRowsCache.invalidateAll();
		activityCache.invalidateAll();
	}

	private String buildRelatedRowsCacheKey(Properties ctx, EntitySummaryContext context, ZoomInfoFactory.ZoomInfo zoomInfo) {
		return context.getCacheKey(ctx) + "|" + zoomInfo.windowId + "|" + zoomInfo.destinationDisplay;
	}

	private MTable resolveTargetTable(Properties ctx, ZoomInfoFactory.ZoomInfo zoomInfo) {
		String tableName = zoomInfo.query.getTableName();
		if (!Util.isEmpty(tableName, true)) {
			MTable table = MTable.get(ctx, tableName);
			if (table != null) {
				return table;
			}
		}
		MWindow window = MWindow.get(ctx, zoomInfo.windowId);
		if (window != null) {
			MTab[] tabs = window.getTabs(false, null);
			if (tabs != null && tabs.length > 0) {
				return MTable.get(ctx, tabs[0].getAD_Table_ID());
			}
		}
		return null;
	}

	private List<String> pickIdentifierColumns(MTable table, String keyCol) {
		List<String> cols = new ArrayList<>();
		String[] identifiers = table.getIdentifierColumns();
		if (identifiers != null) {
			for (String col : identifiers) {
				MColumn mCol = table.getColumn(col);
				if (mCol != null && Util.isEmpty(mCol.getColumnSQL(), true)
						&& !DisplayType.isDate(mCol.getAD_Reference_ID())) {
					cols.add(col);
					if (cols.size() >= 2) {
						return cols;
					}
				}
			}
		}
		String[] fallback = { "DocumentNo", "Name", "Value" };
		for (String col : fallback) {
			if (!cols.contains(col) && hasPhysicalColumn(table, col)) {
				cols.add(col);
				if (cols.size() >= 2) {
					return cols;
				}
			}
		}
		if (cols.isEmpty()) {
			cols.add(keyCol);
		}
		return cols;
	}

	private String pickFirstPhysicalColumn(MTable table, String... candidates) {
		for (String col : candidates) {
			if (hasPhysicalColumn(table, col)) {
				return col;
			}
		}
		return null;
	}

	private boolean hasPhysicalColumn(MTable table, String columnName) {
		MColumn col = table.getColumn(columnName);
		return col != null && Util.isEmpty(col.getColumnSQL(), true);
	}

	private MChat findChat(Properties ctx, int tableId, int recordId, String recordUU) {
		return findChat(ctx, tableId, recordId, recordUU, null);
	}

	private MChat findChat(Properties ctx, int tableId, int recordId, String recordUU, String trxName) {
		StringBuilder where = new StringBuilder("AD_Table_ID=? AND ");
		List<Object> params = new ArrayList<>();
		params.add(tableId);
		if (!appendRecordKeyPredicate(where, params, "", recordId, recordUU)) {
			return null;
		}
		return new Query(ctx, MChat.Table_Name, where.toString(), trxName)
				.setClient_ID()
				.setParameters(params)
				.setOrderBy(MChat.COLUMNNAME_CM_Chat_ID + " DESC")
				.first();
	}

	private void loadDocStatusChanges(Properties ctx, int tableId, int recordId, String recordUU, List<ActivityItem> feed) {
		StringBuilder sql = new StringBuilder(
				"SELECT l.Created, l.CreatedBy, l.OldValue, l.NewValue "
				+ "FROM AD_ChangeLog l "
				+ "JOIN AD_Column c ON l.AD_Column_ID=c.AD_Column_ID "
				+ "WHERE l.AD_Table_ID=? AND c.ColumnName='DocStatus' AND ");
		List<Object> params = new ArrayList<>();
		params.add(tableId);
		if (!appendRecordKeyPredicate(sql, params, "l.", recordId, recordUU)) {
			return;
		}
		sql.append(" ORDER BY l.Created DESC");
		String pagedSql = DB.getDatabase().addPagingSQL(sql.toString(), 1, MAX_CHANGELOG_ENTRIES);

		Map<String, String> statusLabels = loadDocStatusLabels();
		PreparedStatement pstmt = null;
		ResultSet rs = null;
		try {
			pstmt = DB.prepareStatement(pagedSql, null);
			DB.setParameters(pstmt, params);
			rs = pstmt.executeQuery();
			while (rs.next()) {
				Timestamp created = rs.getTimestamp(1);
				int createdBy = rs.getInt(2);
				String oldVal = rs.getString(3);
				String newVal = rs.getString(4);
				String oldLabel = !Util.isEmpty(oldVal) ? statusLabels.getOrDefault(oldVal, oldVal) : "";
				String newLabel = !Util.isEmpty(newVal) ? statusLabels.getOrDefault(newVal, newVal) : "";
				String text = oldLabel.isEmpty() ? newLabel : oldLabel + " → " + newLabel;
				String author = MUser.getNameOfUser(createdBy);
				feed.add(new ActivityItem(ActivityType.STATUS, created, author, text, null, -1, null));
			}
		} catch (SQLException e) {
			log.log(Level.WARNING, "Failed to query AD_ChangeLog DocStatus for " + tableId + "/" + recordId, e);
		} finally {
			DB.close(rs, pstmt);
		}
	}

	private boolean appendRecordKeyPredicate(StringBuilder sql, List<Object> params, String alias, int recordId, String recordUU) {
		boolean hasId = recordId > 0;
		boolean hasUU = !Util.isEmpty(recordUU);
		if (hasId && hasUU) {
			sql.append("(").append(alias).append("Record_ID=? OR ").append(alias).append("Record_UU=?)");
			params.add(recordId);
			params.add(recordUU);
			return true;
		} else if (hasId) {
			sql.append(alias).append("Record_ID=?");
			params.add(recordId);
			return true;
		} else if (hasUU) {
			sql.append(alias).append("Record_UU=?");
			params.add(recordUU);
			return true;
		}
		return false;
	}

	/**
	 * Load translated DocStatus code-to-name map.
	 * @return map of status code to localized label
	 */
	public static Map<String, String> loadDocStatusLabels() {
		ArrayList<String> values = new ArrayList<>();
		ArrayList<String> names = new ArrayList<>();
		DocumentEngine.readStatusReferenceList(values, names, new ArrayList<>());
		Map<String, String> map = new HashMap<>();
		for (int i = 0; i < values.size() && i < names.size(); i++) {
			map.put(values.get(i), names.get(i));
		}
		return map;
	}

	/**
	 * Build a single-record {@link MQuery} for zooming into a {@link RelatedRowPreview}.
	 * @param row preview row
	 * @return zoom query
	 */
	public static MQuery buildSingleRecordQuery(RelatedRowPreview row) {
		MQuery query = new MQuery(row.getTableName());
		if (row.getRecordId() > 0 && row.getKeyColumn().endsWith("_ID")) {
			query.addRestriction(row.getKeyColumn(), MQuery.EQUAL, Integer.valueOf(row.getRecordId()));
		} else if (!Util.isEmpty(row.getRecordUU())) {
			query.addRestriction(row.getKeyColumn(), MQuery.EQUAL, row.getRecordUU());
		}
		return query;
	}

	/** Preview DTO for a related record row. */
	public static final class RelatedRowPreview {
		private final String tableName;
		private final String keyColumn;
		private final int recordId;
		private final String recordUU;
		private final String title;
		private final String subtitle;

		public RelatedRowPreview(String tableName, String keyColumn, int recordId, String recordUU,
				String title, String subtitle) {
			this.tableName = tableName;
			this.keyColumn = keyColumn;
			this.recordId = recordId;
			this.recordUU = recordUU;
			this.title = title;
			this.subtitle = subtitle;
		}

		public String getTableName() { return tableName; }
		public String getKeyColumn() { return keyColumn; }
		public int getRecordId() { return recordId; }
		public String getRecordUU() { return recordUU; }
		public String getTitle() { return title; }
		public String getSubtitle() { return subtitle; }
	}

	/** Preview DTO for an attachment entry. */
	public static final class AttachmentPreview {
		private final int index;
		private final String name;
		private final long size;
		private final String contentType;

		public AttachmentPreview(int index, String name, long size, String contentType) {
			this.index = index;
			this.name = name;
			this.size = size;
			this.contentType = contentType;
		}

		public int getIndex() { return index; }
		public String getName() { return name; }
		public long getSize() { return size; }
		public String getContentType() { return contentType; }
	}

	/** Activity feed entry type. */
	public enum ActivityType {
		CHAT,
		STATUS,
		REQUEST
	}

	/** Preview DTO for a unified timeline item. */
	public static final class ActivityItem {
		private final ActivityType type;
		private final Timestamp timestamp;
		private final String author;
		private final String text;
		private final String zoomTableName;
		private final int zoomRecordId;
		private final String zoomRecordUU;

		public ActivityItem(ActivityType type, Timestamp timestamp, String author, String text,
				String zoomTableName, int zoomRecordId, String zoomRecordUU) {
			this.type = type;
			this.timestamp = timestamp;
			this.author = author;
			this.text = text;
			this.zoomTableName = zoomTableName;
			this.zoomRecordId = zoomRecordId;
			this.zoomRecordUU = zoomRecordUU;
		}

		public ActivityType getType() { return type; }
		public Timestamp getTimestamp() { return timestamp; }
		public String getAuthor() { return author; }
		public String getText() { return text; }
		public String getZoomTableName() { return zoomTableName; }
		public int getZoomRecordId() { return zoomRecordId; }
		public String getZoomRecordUU() { return zoomRecordUU; }
		public boolean isZoomable() { return !Util.isEmpty(zoomTableName) && (zoomRecordId > 0 || !Util.isEmpty(zoomRecordUU)); }
	}

	/** Aggregated attachments, counts, and chronological activity feed for a record. */
	public static final class ActivityBundle {
		public static final ActivityBundle EMPTY = new ActivityBundle(0, 0, 0, 0,
				Collections.emptyList(), Collections.emptyList());

		private final int attachmentId;
		private final int chatId;
		private final int openRequestCount;
		private final int totalRequestCount;
		private final List<AttachmentPreview> attachments;
		private final List<ActivityItem> feed;

		public ActivityBundle(int attachmentId, int chatId, int openRequestCount, int totalRequestCount,
				List<AttachmentPreview> attachments, List<ActivityItem> feed) {
			this.attachmentId = attachmentId;
			this.chatId = chatId;
			this.openRequestCount = openRequestCount;
			this.totalRequestCount = totalRequestCount;
			this.attachments = attachments;
			this.feed = feed;
		}

		public int getAttachmentId() { return attachmentId; }
		public int getChatId() { return chatId; }
		public int getOpenRequestCount() { return openRequestCount; }
		public int getTotalRequestCount() { return totalRequestCount; }
		public List<AttachmentPreview> getAttachments() { return attachments; }
		public List<ActivityItem> getFeed() { return feed; }
	}
}
