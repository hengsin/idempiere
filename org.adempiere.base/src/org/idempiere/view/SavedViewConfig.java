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
package org.idempiere.view;

import java.io.Serializable;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;

import org.compiere.util.CLogger;
import org.compiere.util.Util;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

/**
 * JSON-serializable configuration stored in {@code AD_UserQuery.ViewConfig}.
 * Holds layout-specific options (sort, group-by, columns,
 * nested filter AST, and extensible plugin renderer properties).
 */
public class SavedViewConfig implements Serializable {

	private static final long serialVersionUID = 1L;

	public static final String LAYOUT_TABLE = "table";

	private static final CLogger log = CLogger.getCLogger(SavedViewConfig.class);
	private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

	private int version = 1;
	private String sortColumn;
	private boolean sortAscending = true;
	private String groupByColumn;
	private List<ColumnConfig> columns;
	private FilterGroup filterTree;
	private Map<String, Object> rendererProps;

	public static SavedViewConfig fromJson(String json) {
		if (Util.isEmpty(json, true))
			return new SavedViewConfig();
		try {
			SavedViewConfig cfg = GSON.fromJson(json, SavedViewConfig.class);
			return cfg != null ? cfg : new SavedViewConfig();
		} catch (Exception e) {
			log.log(Level.WARNING, "Failed to parse ViewConfig JSON: " + e.getMessage(), e);
			return new SavedViewConfig();
		}
	}

	public String toJson() {
		return GSON.toJson(this);
	}

	public SavedViewConfig copy() {
		return fromJson(toJson());
	}

	public int getVersion() {
		return version;
	}

	public void setVersion(int version) {
		this.version = version;
	}

	public String getSortColumn() {
		return sortColumn;
	}

	public void setSortColumn(String sortColumn) {
		this.sortColumn = sortColumn;
	}

	public boolean isSortAscending() {
		return sortAscending;
	}

	public void setSortAscending(boolean sortAscending) {
		this.sortAscending = sortAscending;
	}

	public String getGroupByColumn() {
		return groupByColumn;
	}

	public void setGroupByColumn(String groupByColumn) {
		this.groupByColumn = groupByColumn;
	}

	public List<ColumnConfig> getColumns() {
		return columns;
	}

	public void setColumns(List<ColumnConfig> columns) {
		this.columns = columns;
	}

	public FilterGroup getFilterTree() {
		return filterTree;
	}

	public void setFilterTree(FilterGroup filterTree) {
		this.filterTree = filterTree;
	}

	public Map<String, Object> getRendererProps() {
		if (rendererProps == null)
			rendererProps = new HashMap<>();
		return rendererProps;
	}

	public void setRendererProps(Map<String, Object> rendererProps) {
		this.rendererProps = rendererProps;
	}

	/**
	 * Per-column visibility, order, and width override for a saved view.
	 */
	public static class ColumnConfig implements Serializable {
		private static final long serialVersionUID = 1L;
		private int adFieldId;
		private String columnName;
		private boolean visible = true;
		private String width;

		public ColumnConfig() {
		}

		public ColumnConfig(int adFieldId, String columnName, boolean visible, String width) {
			this.adFieldId = adFieldId;
			this.columnName = columnName;
			this.visible = visible;
			this.width = width;
		}

		public int getAdFieldId() {
			return adFieldId;
		}

		public void setAdFieldId(int adFieldId) {
			this.adFieldId = adFieldId;
		}

		public String getColumnName() {
			return columnName;
		}

		public void setColumnName(String columnName) {
			this.columnName = columnName;
		}

		public boolean isVisible() {
			return visible;
		}

		public void setVisible(boolean visible) {
			this.visible = visible;
		}

		public String getWidth() {
			return width;
		}

		public void setWidth(String width) {
			this.width = width;
		}
	}
}
