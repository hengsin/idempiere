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
package org.adempiere.webui.adwindow.view;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.adempiere.webui.adwindow.GridView;
import org.adempiere.webui.component.Button;
import org.adempiere.webui.component.Checkbox;
import org.adempiere.webui.component.Label;
import org.adempiere.webui.component.ListItem;
import org.adempiere.webui.component.Listbox;
import org.adempiere.webui.util.ZKUpdateUtil;
import org.compiere.model.GridField;
import org.compiere.util.DisplayType;
import org.compiere.util.Env;
import org.compiere.util.Msg;
import org.compiere.util.Util;
import org.idempiere.view.SavedViewConfig;
import org.idempiere.view.SavedViewDataService;
import org.idempiere.view.SavedViewDataService.GroupRowData;
import org.idempiere.view.SavedViewDataService.TableGroupSummary;
import org.zkoss.zk.ui.Component;
import org.zkoss.zk.ui.event.Events;
import org.zkoss.zul.Div;
import org.zkoss.zul.Hlayout;
import org.zkoss.zul.Span;
import org.zkoss.zul.Vlayout;

/**
 * Built-in Table layout renderer.
 * Hosts the existing {@link GridView} in standard mode and switches cleanly to
 * a server-side grouped accordion view when {@code config.getGroupByColumn()} is set.
 */
public class TableViewRenderer implements IViewLayoutRenderer {

	private final ViewRendererContext context;
	private final Div root;
	private final Div groupedContainer;
	private SavedViewConfig currentConfig;
	private final Set<String> expandedGroupKeys = new HashSet<>();
	private final Map<String, Integer> groupLoadedCounts = new HashMap<>();

	public TableViewRenderer(ViewRendererContext context) {
		this.context = context;
		this.root = new Div();
		this.root.setSclass("saved-view-table-root");
		ZKUpdateUtil.setHflex(this.root, "1");
		ZKUpdateUtil.setVflex(this.root, "1");

		this.groupedContainer = new Div();
		this.groupedContainer.setSclass("grouped-table-container");
		this.groupedContainer.setVisible(false);
		ZKUpdateUtil.setHflex(this.groupedContainer, "1");
		ZKUpdateUtil.setVflex(this.groupedContainer, "1");
		this.root.appendChild(this.groupedContainer);
	}

	@Override
	public String getId() {
		return TableViewRendererFactory.ID;
	}

	@Override
	public Component getComponent() {
		return root;
	}

	@Override
	public void activate(SavedViewConfig config) {
		this.currentConfig = config != null ? config : new SavedViewConfig();
		root.setVisible(true);
		renderContent();
	}

	@Override
	public void refresh(SavedViewConfig config) {
		this.currentConfig = config != null ? config : new SavedViewConfig();
		if (root.isVisible()) {
			renderContent();
		}
	}

	@Override
	public void deactivate() {
		if (context.gridView() != null) {
			context.gridView().deactivate();
			context.gridView().setVisible(false);
		} else {
			context.dataSource().setStandardTableVisible(false);
		}
		groupedContainer.setVisible(false);
		root.setVisible(false);
	}

	@Override
	public void onRecordUpdated(int recordId) {
		if (isGroupedMode()) {
			renderGroupedTable();
		} else if (context.gridView() != null && context.tabPanel() != null) {
			context.gridView().refresh(context.tabPanel().getGridTab());
		} else {
			context.dataSource().refreshStandardTable();
		}
	}

	@Override
	public void onSelectionChanged() {
		if (isGroupedMode()) {
			renderGroupedTable();
		}
	}

	@Override
	public Component createSettingsPanel(SavedViewConfig config, Runnable onConfigChanged) {
		Vlayout box = new Vlayout();
		box.setSpacing("6px");
		Label lbl = new Label(Msg.getMsg(Env.getCtx(), "SavedViewGroupBy"));
		lbl.setSclass("saved-view-settings-label");
		box.appendChild(lbl);

		Listbox groupList = new Listbox();
		groupList.setMold("select");
		groupList.setSclass("saved-view-select");
		ZKUpdateUtil.setHflex(groupList, "1");
		ListItem noneItem = groupList.appendItem("(" + Msg.getMsg(Env.getCtx(), "None") + ")", "");

		List<GridField> groupable = new ArrayList<>();
		Set<String> seenCols = new HashSet<>();
		Set<String> seenHeaders = new HashSet<>();
		for (GridField f : context.dataSource().getGroupableFields()) {
			if (f == null || f.isEncrypted() || f.isEncryptedColumn() || f.isKey() || f.isHeading())
				continue;
			if (!context.dataSource().isInfoWindow() && !f.isDisplayed() && !f.isDisplayedGrid())
				continue;
			if (Util.isEmpty(f.getHeader(), true) || Util.isEmpty(f.getColumnName(), true))
				continue;
			int dt = f.getDisplayType();
			if (dt == DisplayType.List || dt == DisplayType.YesNo || DisplayType.isID(dt)
					|| DisplayType.isLookup(dt) || dt == DisplayType.Date || dt == DisplayType.DateTime) {
				String colKey = f.getColumnName().toUpperCase();
				String hdrKey = f.getHeader().trim().toUpperCase();
				if (seenCols.add(colKey) && seenHeaders.add(hdrKey)) {
					groupable.add(f);
				}
			}
		}
		groupable.sort(java.util.Comparator.comparing(GridField::getHeader, String.CASE_INSENSITIVE_ORDER));

		String currentGroup = config != null ? config.getGroupByColumn() : null;
		ListItem selected = noneItem;
		for (GridField f : groupable) {
			ListItem li = groupList.appendItem(f.getHeader(), f.getColumnName());
			if (f.getColumnName().equalsIgnoreCase(currentGroup))
				selected = li;
		}
		groupList.setSelectedItem(selected);
		groupList.addEventListener(Events.ON_SELECT, e -> {
			ListItem si = groupList.getSelectedItem();
			String col = si != null && si.getValue() != null ? si.getValue().toString() : "";
			config.setGroupByColumn(Util.isEmpty(col, true) ? null : col);
			expandedGroupKeys.clear();
			groupLoadedCounts.clear();
			if (onConfigChanged != null)
				onConfigChanged.run();
		});
		box.appendChild(groupList);
		return box;
	}

	private boolean isGroupedMode() {
		return currentConfig != null
				&& !Util.isEmpty(currentConfig.getGroupByColumn(), true)
				&& context.dataSource().getGroupField(currentConfig.getGroupByColumn()) != null;
	}

	private void renderContent() {
		GridView gridView = context.gridView();
		if (isGroupedMode()) {
			if (gridView != null) {
				gridView.deactivate();
				gridView.setVisible(false);
			} else {
				context.dataSource().setStandardTableVisible(false);
			}
			groupedContainer.setVisible(true);
			renderGroupedTable();
			groupedContainer.invalidate();
			root.invalidate();
		} else {
			groupedContainer.setVisible(false);
			if (gridView != null && context.tabPanel() != null) {
				if (gridView.getParent() != root) {
					root.appendChild(gridView);
				}
				gridView.setVisible(true);
				gridView.refresh(context.tabPanel().getGridTab());
				gridView.scrollToCurrentRow();
				gridView.invalidate();
			} else {
				context.dataSource().setStandardTableVisible(true);
			}
		}
	}

	private void renderGroupedTable() {
		groupedContainer.getChildren().clear();
		IViewDataSource ds = context.dataSource();
		GridField groupField = ds.getGroupField(currentConfig.getGroupByColumn());
		if (groupField == null)
			return;

		// Collect up to 3 visible numeric columns for server-side SUM subtotals
		List<GridField> sumFields = new ArrayList<>();
		for (GridField f : ds.getFields()) {
			boolean visibleCol = f != null && (f.isDisplayedGrid() || (ds.isInfoWindow() && f.isDisplayed()));
			if (visibleCol && DisplayType.isNumeric(f.getDisplayType())
					&& !f.isKey() && !f.getColumnName().endsWith("_ID") && !f.isEncrypted()) {
				sumFields.add(f);
				if (sumFields.size() >= 3)
					break;
			}
		}

		List<TableGroupSummary> groups = ds.loadTableGroups(groupField, sumFields);

		if (groups.isEmpty()) {
			Div empty = new Div();
			empty.setSclass("saved-view-empty-state");
			empty.appendChild(new Label(Msg.getMsg(Env.getCtx(), "NoRecords")));
			groupedContainer.appendChild(empty);
			return;
		}

		Set<Integer> selectedIds = new HashSet<>();
		for (int id : ds.getSelectedRecordIds()) {
			selectedIds.add(id);
		}

		List<GridField> displayFields = pickSummaryDisplayFields(ds, groupField);

		for (TableGroupSummary group : groups) {
			String groupKey = group.groupValue() == null ? "__NULL__" : String.valueOf(group.groupValue());
			boolean expanded = expandedGroupKeys.contains(groupKey);

			Div section = new Div();
			section.setSclass("grouped-table-section");

			// Header row
			Hlayout header = new Hlayout();
			header.setSclass("grouped-table-header");
			header.setValign("middle");
			ZKUpdateUtil.setHflex(header, "1");

			Span caret = new Span();
			caret.setSclass(expanded ? "z-icon-chevron-down grouped-table-caret" : "z-icon-chevron-right grouped-table-caret");
			header.appendChild(caret);

			Label titleLbl = new Label(group.displayLabel());
			titleLbl.setSclass("grouped-table-title");
			header.appendChild(titleLbl);

			Span countBadge = new Span();
			countBadge.setSclass("saved-view-badge");
			countBadge.appendChild(new Label(String.valueOf(group.recordCount())));
			header.appendChild(countBadge);

			if (!group.sums().isEmpty()) {
				Div sumsDiv = new Div();
				sumsDiv.setSclass("grouped-table-sums");
				for (Map.Entry<String, BigDecimal> se : group.sums().entrySet()) {
					GridField sf = ds.getField(se.getKey());
					String colLbl = sf != null ? sf.getHeader() : se.getKey();
					String fmt = sf != null ? DisplayType.getNumberFormat(sf.getDisplayType()).format(se.getValue())
							: se.getValue().toPlainString();
					Span sumChip = new Span();
					sumChip.setSclass("grouped-table-sum-item");
					sumChip.appendChild(new Label(colLbl + ": " + fmt));
					sumsDiv.appendChild(sumChip);
				}
				header.appendChild(sumsDiv);
			}

			header.addEventListener(Events.ON_CLICK, e -> {
				if (expandedGroupKeys.contains(groupKey)) {
					expandedGroupKeys.remove(groupKey);
				} else {
					expandedGroupKeys.add(groupKey);
					groupLoadedCounts.putIfAbsent(groupKey, SavedViewDataService.DEFAULT_PAGE_SIZE);
				}
				renderGroupedTable();
			});
			section.appendChild(header);

			// Expanded body (lazy paginated)
			if (expanded) {
				Div body = new Div();
				body.setSclass("grouped-table-body");
				int limit = groupLoadedCounts.getOrDefault(groupKey, SavedViewDataService.DEFAULT_PAGE_SIZE);
				List<GroupRowData> groupRows = ds.loadGroupRows(
						groupField, group.groupValue(), displayFields,
						currentConfig.getSortColumn(), currentConfig.isSortAscending(), 0, limit);

				boolean allowSelection = ds.supportsRowSelection();
				boolean allowOpen = ds.supportsRowOpenAction() && context.onOpenDetailDrawer() != null;

				for (GroupRowData rowData : groupRows) {
					int recId = rowData.recordId();
					Hlayout row = new Hlayout();
					row.setSclass("grouped-table-row");
					row.setValign("middle");
					ZKUpdateUtil.setHflex(row, "1");

					if (allowSelection) {
						Checkbox cb = new Checkbox();
						cb.setChecked(selectedIds.contains(recId));
						cb.addEventListener(Events.ON_CHECK, e -> {
							ds.setRecordSelected(recId, cb.isChecked());
							if (context.onSelectionChanged() != null)
								context.onSelectionChanged().run();
						});
						row.appendChild(cb);
					}

					for (GridField df : displayFields) {
						Object val = rowData.values().get(df.getColumnName());
						String txt = SavedViewDataService.resolveDisplayLabel(Env.getCtx(), df, val);
						Label cell = new Label(txt);
						cell.setSclass("grouped-table-cell");
						ZKUpdateUtil.setHflex(cell, "1");
						cell.addEventListener(Events.ON_CLICK, e -> {
							ds.onGroupedRowSelected(recId);
							if (!ds.isInfoWindow() && context.onOpenDetailDrawer() != null)
								context.onOpenDetailDrawer().accept(recId);
						});
						row.appendChild(cell);
					}

					if (allowOpen) {
						Button openBtn = new Button();
						openBtn.setIconSclass("z-icon-external-link");
						openBtn.setSclass("btn-small grouped-table-open-btn");
						openBtn.setTooltiptext(Msg.getMsg(Env.getCtx(), ds.isInfoWindow() ? "Zoom" : "OpenFullForm"));
						openBtn.addEventListener(Events.ON_CLICK, e -> {
							context.onOpenDetailDrawer().accept(recId);
						});
						row.appendChild(openBtn);
					}
					body.appendChild(row);
				}

				if (groupRows.size() < group.recordCount()) {
					Button loadMore = new Button(Msg.getMsg(Env.getCtx(), "LoadMore")
							+ " (" + (group.recordCount() - groupRows.size()) + ")");
					loadMore.setSclass("saved-view-load-more-btn");
					loadMore.addEventListener(Events.ON_CLICK, e -> {
						groupLoadedCounts.put(groupKey, limit + SavedViewDataService.DEFAULT_PAGE_SIZE);
						renderGroupedTable();
					});
					body.appendChild(loadMore);
				}
				section.appendChild(body);
			}
			groupedContainer.appendChild(section);
		}
	}

	private List<GridField> pickSummaryDisplayFields(IViewDataSource ds, GridField groupField) {
		List<GridField> cols = new ArrayList<>();
		for (GridField f : ds.getFields()) {
			boolean visibleCol = f != null && (f.isDisplayedGrid() || (ds.isInfoWindow() && f.isDisplayed()));
			if (!visibleCol || f.isEncrypted())
				continue;
			if (f.getColumnName().equalsIgnoreCase(groupField.getColumnName()))
				continue;
			if (org.idempiere.view.SavedViewQueryCompiler.isIdentifier(f) || f.isSelectionColumn() || cols.size() < 4) {
				cols.add(f);
			}
			if (cols.size() >= 5)
				break;
		}
		return cols;
	}
}
