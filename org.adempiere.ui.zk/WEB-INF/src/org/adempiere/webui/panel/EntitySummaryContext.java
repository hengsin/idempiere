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

import java.util.Properties;

import org.adempiere.webui.adwindow.AbstractADWindowContent;
import org.compiere.model.GridField;
import org.compiere.model.GridTab;
import org.compiere.model.MTable;
import org.compiere.model.PO;
import org.compiere.model.X_AD_CtxHelp;
import org.compiere.util.Env;
import org.compiere.util.Util;
import org.zkoss.zk.ui.Desktop;

/**
 * Immutable context snapshot representing the active desktop, window, tab,
 * InfoWindow, or record displayed in the unified contextual right panel.
 */
public final class EntitySummaryContext {

	private final String ctxType;
	private final int ctxRecordId;
	private final GridTab gridTab;
	private final InfoPanel infoPanel;
	private final AbstractADWindowContent windowContent;
	private final int tableId;
	private final String tableName;
	private final int recordId;
	private final String recordUU;
	private final int windowId;
	private final int tabId;
	private final int windowNo;
	private final boolean newRecord;
	private final String displayTitle;
	private final String displaySubtitle;
	private final String docStatus;
	private final Boolean active;
	private final boolean hasQuickInfo;
	private final Desktop desktop;

	private EntitySummaryContext(Builder builder) {
		this.ctxType = builder.ctxType != null ? builder.ctxType : X_AD_CtxHelp.CTXTYPE_Home;
		this.ctxRecordId = builder.ctxRecordId;
		this.gridTab = builder.gridTab;
		this.infoPanel = builder.infoPanel;
		this.windowContent = builder.windowContent;
		this.tableId = builder.tableId;
		this.tableName = builder.tableName;
		this.recordId = builder.recordId;
		this.recordUU = builder.recordUU;
		this.windowId = builder.windowId;
		this.tabId = builder.tabId;
		this.windowNo = builder.windowNo;
		this.newRecord = builder.newRecord;
		this.displayTitle = builder.displayTitle;
		this.displaySubtitle = builder.displaySubtitle;
		this.docStatus = builder.docStatus;
		this.active = builder.active;
		this.hasQuickInfo = builder.hasQuickInfo;
		this.desktop = builder.desktop;
	}

	/**
	 * Build a context snapshot from a {@link GridTab}.
	 * @param ctxType current context help type
	 * @param ctxRecordId current context help record ID
	 * @param gridTab active tab
	 * @param windowContent active window content (may be null)
	 * @param hasQuickInfo true if status line quick info widget is non-null
	 * @param desktop current ZK desktop (may be null)
	 * @return snapshot
	 */
	public static EntitySummaryContext fromGridTab(String ctxType, int ctxRecordId, GridTab gridTab,
			AbstractADWindowContent windowContent, boolean hasQuickInfo, Desktop desktop) {
		Builder b = new Builder()
				.ctxType(ctxType)
				.ctxRecordId(ctxRecordId)
				.gridTab(gridTab)
				.windowContent(windowContent)
				.hasQuickInfo(hasQuickInfo)
				.desktop(desktop);

		if (gridTab != null) {
			b.tableId(gridTab.getAD_Table_ID())
			 .tableName(gridTab.getTableName())
			 .windowId(gridTab.getAD_Window_ID())
			 .tabId(gridTab.getAD_Tab_ID())
			 .windowNo(gridTab.getWindowNo())
			 .newRecord(gridTab.isNew())
			 .displaySubtitle(gridTab.getName());

			if (gridTab.getRowCount() > 0 && !gridTab.isNew()) {
				b.recordId(gridTab.getRecord_ID())
				 .recordUU(gridTab.getRecord_UU())
				 .displayTitle(extractDisplayTitle(gridTab));

				Object ds = gridTab.getValue("DocStatus");
				if (ds instanceof String && !Util.isEmpty((String) ds)) {
					b.docStatus((String) ds);
				}

				Object act = gridTab.getValue("IsActive");
				if (act instanceof Boolean) {
					b.active((Boolean) act);
				} else if (act instanceof String) {
					b.active("Y".equalsIgnoreCase((String) act) || "true".equalsIgnoreCase((String) act));
				}
			} else {
				b.displayTitle(gridTab.getName());
			}
		}

		return b.build();
	}

	/**
	 * Build a context snapshot from an {@link InfoPanel}.
	 * @param ctxType current context help type
	 * @param ctxRecordId current context help record ID
	 * @param infoPanel active info panel
	 * @param hasQuickInfo true if status line quick info widget is non-null
	 * @param desktop current ZK desktop (may be null)
	 * @return snapshot
	 */
	public static EntitySummaryContext fromInfoPanel(String ctxType, int ctxRecordId, InfoPanel infoPanel,
			boolean hasQuickInfo, Desktop desktop) {
		Builder b = new Builder()
				.ctxType(ctxType)
				.ctxRecordId(ctxRecordId)
				.infoPanel(infoPanel)
				.hasQuickInfo(hasQuickInfo)
				.desktop(desktop);

		if (infoPanel != null && infoPanel.infoWindow != null) {
			b.displayTitle(infoPanel.infoWindow.get_Translation("Name"));
			b.displaySubtitle(infoPanel.infoWindow.get_Translation("Description"));
		}

		return b.build();
	}

	/**
	 * Build a lightweight context snapshot for Home, Form, Process, Workflow, or Task views.
	 * @param ctxType context help type
	 * @param ctxRecordId context record ID
	 * @param desktop current ZK desktop (may be null)
	 * @return snapshot
	 */
	public static EntitySummaryContext empty(String ctxType, int ctxRecordId, Desktop desktop) {
		return new Builder()
				.ctxType(ctxType)
				.ctxRecordId(ctxRecordId)
				.desktop(desktop)
				.build();
	}

	private static String extractDisplayTitle(GridTab gridTab) {
		String[] preferred = { "DocumentNo", "Name", "Value" };
		for (String col : preferred) {
			GridField field = gridTab.getField(col);
			if (field != null && field.getValue() != null) {
				String val = field.getValue().toString().trim();
				if (!val.isEmpty()) {
					if ("DocumentNo".equals(col)) {
						GridField nameField = gridTab.getField("Name");
						if (nameField != null && nameField.getValue() != null) {
							String nameVal = nameField.getValue().toString().trim();
							if (!nameVal.isEmpty() && !nameVal.equals(val)) {
								return val + " — " + nameVal;
							}
						}
					}
					return val;
				}
			}
		}
		if (gridTab.getRecord_ID() > 0) {
			return gridTab.getName() + " #" + gridTab.getRecord_ID();
		}
		if (!Util.isEmpty(gridTab.getRecord_UU())) {
			return gridTab.getName() + " (" + gridTab.getRecord_UU().substring(0, Math.min(8, gridTab.getRecord_UU().length())) + ")";
		}
		return gridTab.getName();
	}

	/**
	 * @return context help type ({@link X_AD_CtxHelp} CTXTYPE_*)
	 */
	public String getCtxType() {
		return ctxType;
	}

	/**
	 * @return context help record ID (tab/info/process/form/workflow/task ID)
	 */
	public int getCtxRecordId() {
		return ctxRecordId;
	}

	/**
	 * @return active {@link GridTab}, or null if not in an AD Window
	 */
	public GridTab getGridTab() {
		return gridTab;
	}

	/**
	 * @return active {@link InfoPanel}, or null if not in an Info Window
	 */
	public InfoPanel getInfoPanel() {
		return infoPanel;
	}

	/**
	 * @return active {@link AbstractADWindowContent}, or null
	 */
	public AbstractADWindowContent getWindowContent() {
		return windowContent;
	}

	/**
	 * @return AD_Table_ID of the active record, or 0
	 */
	public int getTableId() {
		return tableId;
	}

	/**
	 * @return table name of the active record, or null
	 */
	public String getTableName() {
		return tableName;
	}

	/**
	 * @return Record_ID of the active record, or 0 / -1
	 */
	public int getRecordId() {
		return recordId;
	}

	/**
	 * @return Record_UU of the active record, or null
	 */
	public String getRecordUU() {
		return recordUU;
	}

	/**
	 * @return AD_Window_ID of the active tab, or 0
	 */
	public int getWindowId() {
		return windowId;
	}

	/**
	 * @return AD_Tab_ID of the active tab, or 0
	 */
	public int getTabId() {
		return tabId;
	}

	/**
	 * @return window number of the active tab, or 0
	 */
	public int getWindowNo() {
		return windowNo;
	}

	/**
	 * @return true if the active tab is on an unsaved new record
	 */
	public boolean isNewRecord() {
		return newRecord;
	}

	/**
	 * @return concise record or view title
	 */
	public String getDisplayTitle() {
		return displayTitle;
	}

	/**
	 * @return subtitle (e.g. tab name or info window description)
	 */
	public String getDisplaySubtitle() {
		return displaySubtitle;
	}

	/**
	 * @return DocStatus value (e.g. "CO", "DR"), or null if table has no DocStatus
	 */
	public String getDocStatus() {
		return docStatus;
	}

	/**
	 * @return IsActive flag, or null if not applicable
	 */
	public Boolean getActive() {
		return active;
	}

	/**
	 * @return ZK desktop associated with the current session, or null
	 */
	public Desktop getDesktop() {
		return desktop;
	}

	/**
	 * @return true if there is an existing saved record currently selected
	 */
	public boolean hasActiveRecord() {
		return tableId > 0 && !newRecord && (recordId > 0 || !Util.isEmpty(recordUU));
	}

	/**
	 * @return true if a Quick Info (AD_StatusLine) widget is available for this context
	 */
	public boolean hasQuickInfoWidget() {
		return hasQuickInfo;
	}

	/**
	 * @return true if the Summary tab should be auto-selected for this context
	 */
	public boolean prefersSummaryTab() {
		return hasActiveRecord() || hasQuickInfo;
	}

	/**
	 * Build a stable session cache key scoped by client, role, table, record, and window.
	 * @param ctx context
	 * @return cache key string
	 */
	public String getCacheKey(Properties ctx) {
		int clientId = Env.getAD_Client_ID(ctx);
		int roleId = Env.getAD_Role_ID(ctx);
		String uu = recordUU != null ? recordUU.trim() : "";
		return clientId + "|" + roleId + "|" + tableId + "|" + recordId + "|" + uu + "|" + windowId;
	}

	/**
	 * Load a read-only {@link PO} for background queries without touching UI-thread {@link GridTab}.
	 * @param ctx context (typically worker thread ServerContext)
	 * @return loaded PO, or null if unavailable
	 */
	public PO loadPO(Properties ctx) {
		if (!hasActiveRecord()) {
			return null;
		}
		MTable table = MTable.get(ctx, tableId);
		if (table == null) {
			return null;
		}
		if (table.isUUIDKeyTable() && !Util.isEmpty(recordUU)) {
			return table.getPOByUU(recordUU, null);
		}
		if (recordId > 0) {
			return table.getPO(recordId, null);
		}
		if (!Util.isEmpty(recordUU)) {
			return table.getPOByUU(recordUU, null);
		}
		return null;
	}

	/**
	 * Builder for {@link EntitySummaryContext}.
	 */
	public static final class Builder {
		private String ctxType;
		private int ctxRecordId;
		private GridTab gridTab;
		private InfoPanel infoPanel;
		private AbstractADWindowContent windowContent;
		private int tableId;
		private String tableName;
		private int recordId;
		private String recordUU;
		private int windowId;
		private int tabId;
		private int windowNo;
		private boolean newRecord;
		private String displayTitle;
		private String displaySubtitle;
		private String docStatus;
		private Boolean active;
		private boolean hasQuickInfo;
		private Desktop desktop;

		public Builder ctxType(String ctxType) { this.ctxType = ctxType; return this; }
		public Builder ctxRecordId(int ctxRecordId) { this.ctxRecordId = ctxRecordId; return this; }
		public Builder gridTab(GridTab gridTab) { this.gridTab = gridTab; return this; }
		public Builder infoPanel(InfoPanel infoPanel) { this.infoPanel = infoPanel; return this; }
		public Builder windowContent(AbstractADWindowContent windowContent) { this.windowContent = windowContent; return this; }
		public Builder tableId(int tableId) { this.tableId = tableId; return this; }
		public Builder tableName(String tableName) { this.tableName = tableName; return this; }
		public Builder recordId(int recordId) { this.recordId = recordId; return this; }
		public Builder recordUU(String recordUU) { this.recordUU = recordUU; return this; }
		public Builder windowId(int windowId) { this.windowId = windowId; return this; }
		public Builder tabId(int tabId) { this.tabId = tabId; return this; }
		public Builder windowNo(int windowNo) { this.windowNo = windowNo; return this; }
		public Builder newRecord(boolean newRecord) { this.newRecord = newRecord; return this; }
		public Builder displayTitle(String displayTitle) { this.displayTitle = displayTitle; return this; }
		public Builder displaySubtitle(String displaySubtitle) { this.displaySubtitle = displaySubtitle; return this; }
		public Builder docStatus(String docStatus) { this.docStatus = docStatus; return this; }
		public Builder active(Boolean active) { this.active = active; return this; }
		public Builder hasQuickInfo(boolean hasQuickInfo) { this.hasQuickInfo = hasQuickInfo; return this; }
		public Builder desktop(Desktop desktop) { this.desktop = desktop; return this; }

		public EntitySummaryContext build() {
			return new EntitySummaryContext(this);
		}
	}
}
