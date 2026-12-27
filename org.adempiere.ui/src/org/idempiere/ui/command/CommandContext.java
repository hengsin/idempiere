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
package org.idempiere.ui.command;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import org.compiere.util.Env;

/**
 * Immutable request context passed to {@link ICommandProvider} and {@link IAICommandProvider}.
 */
public final class CommandContext {

	private final Properties ctx;
	private final String rawQuery;
	private final String query;
	private final CommandScope scope;
	private final int clientId;
	private final int orgId;
	private final int roleId;
	private final int userId;

	private final int activeWindowNo;
	private final int activeWindowId;
	private final int activeTabId;
	private final int activeTableId;
	private final int activeRecordId;
	private final int firstTabTableId;
	private final String firstTabTableName;
	private final String activeWindowName;
	private final String activeRecordSummary;

	private final Supplier<List<CatalogEntry>> catalogSupplier;
	private final BooleanSupplier cancelled;
	private final Map<String, Object> attributes;

	private CommandContext(Builder builder) {
		this.ctx = builder.ctx != null ? builder.ctx : Env.getCtx();
		this.rawQuery = builder.rawQuery != null ? builder.rawQuery : "";
		this.query = builder.query != null ? builder.query : "";
		this.scope = builder.scope != null ? builder.scope : CommandScope.ALL;
		this.clientId = builder.clientId;
		this.orgId = builder.orgId;
		this.roleId = builder.roleId;
		this.userId = builder.userId;

		this.activeWindowNo = builder.activeWindowNo;
		this.activeWindowId = builder.activeWindowId;
		this.activeTabId = builder.activeTabId;
		this.activeTableId = builder.activeTableId;
		this.activeRecordId = builder.activeRecordId;
		this.firstTabTableId = builder.firstTabTableId;
		this.firstTabTableName = builder.firstTabTableName;
		this.activeWindowName = builder.activeWindowName;
		this.activeRecordSummary = builder.activeRecordSummary;

		this.catalogSupplier = builder.catalogSupplier != null ? builder.catalogSupplier : List::of;
		this.cancelled = builder.cancelled != null ? builder.cancelled : () -> false;
		this.attributes = builder.attributes.isEmpty() ? Map.of() : Collections.unmodifiableMap(new HashMap<>(builder.attributes));
	}

	public static Builder builder(Properties ctx) {
		return new Builder(ctx);
	}

	public Properties getCtx() {
		return ctx;
	}

	public String getRawQuery() {
		return rawQuery;
	}

	public String getQuery() {
		return query;
	}

	public CommandScope getScope() {
		return scope;
	}

	public int getClientId() {
		return clientId;
	}

	public int getOrgId() {
		return orgId;
	}

	public int getRoleId() {
		return roleId;
	}

	public int getUserId() {
		return userId;
	}

	public int getActiveWindowNo() {
		return activeWindowNo;
	}

	public int getActiveWindowId() {
		return activeWindowId;
	}

	public int getActiveTabId() {
		return activeTabId;
	}

	public int getActiveTableId() {
		return activeTableId;
	}

	public int getActiveRecordId() {
		return activeRecordId;
	}

	public int getFirstTabTableId() {
		return firstTabTableId;
	}

	public String getFirstTabTableName() {
		return firstTabTableName;
	}

	public String getActiveWindowName() {
		return activeWindowName;
	}

	public String getActiveRecordSummary() {
		return activeRecordSummary;
	}

	/**
	 * @return lazily resolved, role-filtered catalog of accessible menus/processes/windows/workflows
	 */
	public List<CatalogEntry> getCatalog() {
		return catalogSupplier.get();
	}

	/**
	 * @return true if this search generation has been superseded or closed
	 */
	public boolean isCancelled() {
		return cancelled.getAsBoolean();
	}

	@SuppressWarnings("unchecked")
	public <T> T getAttribute(String key) {
		return (T) attributes.get(key);
	}

	public Map<String, Object> getAttributes() {
		return attributes;
	}

	public static final class Builder {
		private final Properties ctx;
		private String rawQuery = "";
		private String query = "";
		private CommandScope scope = CommandScope.ALL;
		private int clientId;
		private int orgId;
		private int roleId;
		private int userId;
		private int activeWindowNo = -1;
		private int activeWindowId;
		private int activeTabId;
		private int activeTableId;
		private int activeRecordId;
		private int firstTabTableId;
		private String firstTabTableName;
		private String activeWindowName;
		private String activeRecordSummary;
		private Supplier<List<CatalogEntry>> catalogSupplier;
		private BooleanSupplier cancelled;
		private final Map<String, Object> attributes = new HashMap<>();

		private Builder(Properties ctx) {
			this.ctx = ctx != null ? ctx : Env.getCtx();
			this.clientId = Env.getAD_Client_ID(this.ctx);
			this.orgId = Env.getAD_Org_ID(this.ctx);
			this.roleId = Env.getAD_Role_ID(this.ctx);
			this.userId = Env.getAD_User_ID(this.ctx);
		}

		public Builder rawQuery(String rawQuery) {
			this.rawQuery = rawQuery;
			return this;
		}

		public Builder query(String query) {
			this.query = query;
			return this;
		}

		public Builder scope(CommandScope scope) {
			this.scope = scope;
			return this;
		}

		public Builder activeWindow(int windowNo, int windowId, String windowName, int tabId, int tableId,
				int recordId, String recordSummary, int firstTabTableId, String firstTabTableName) {
			this.activeWindowNo = windowNo;
			this.activeWindowId = windowId;
			this.activeWindowName = windowName;
			this.activeTabId = tabId;
			this.activeTableId = tableId;
			this.activeRecordId = recordId;
			this.activeRecordSummary = recordSummary;
			this.firstTabTableId = firstTabTableId;
			this.firstTabTableName = firstTabTableName;
			return this;
		}

		public Builder catalogSupplier(Supplier<List<CatalogEntry>> catalogSupplier) {
			this.catalogSupplier = catalogSupplier;
			return this;
		}

		public Builder cancelled(BooleanSupplier cancelled) {
			this.cancelled = cancelled;
			return this;
		}

		public Builder attribute(String key, Object value) {
			if (value != null) {
				this.attributes.put(key, value);
			}
			return this;
		}

		public CommandContext build() {
			return new CommandContext(this);
		}
	}
}
