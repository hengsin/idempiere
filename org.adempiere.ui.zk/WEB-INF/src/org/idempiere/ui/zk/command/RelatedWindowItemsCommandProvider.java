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
package org.idempiere.ui.zk.command;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.logging.Level;

import org.adempiere.webui.util.Icon;
import org.compiere.model.MChart;
import org.compiere.model.MForm;
import org.compiere.model.MInfoWindow;
import org.compiere.model.MProcess;
import org.compiere.model.MRole;
import org.compiere.model.MTable;
import org.compiere.model.MWindow;
import org.compiere.util.CCache;
import org.compiere.util.CLogger;
import org.compiere.util.DB;
import org.compiere.util.Env;
import org.compiere.util.Util;
import org.compiere.wf.MWorkflow;
import org.idempiere.ui.command.CommandAction;
import org.idempiere.ui.command.CommandCategory;
import org.idempiere.ui.command.CommandContext;
import org.idempiere.ui.command.CommandFuzzyMatcher;
import org.idempiere.ui.command.CommandFuzzyMatcher.MatchResult;
import org.idempiere.ui.command.CommandItem;
import org.idempiere.ui.command.CommandScope;
import org.idempiere.ui.command.ICommandProvider;

/**
 * Tier 1 provider surfacing items related to the active AD_Window:
 * <ul>
 *   <li>Windows &amp; nodes linked via active {@code AD_Workflow} / {@code AD_WF_Node}</li>
 *   <li>Reports &amp; processes linked to the first tab's table</li>
 *   <li>Info windows linked to the first tab's table or window</li>
 *   <li>Charts with an active {@code AD_ChartDatasource} on the first tab's table</li>
 *   <li>Forms referenced by related workflow nodes, table processes, or {@code PA_DocumentStatus}</li>
 * </ul>
 * Cached per {@code (clientId, roleId, language, windowId, firstTabTableId)}.
 */
public class RelatedWindowItemsCommandProvider implements ICommandProvider {

	private static final CLogger log = CLogger.getCLogger(RelatedWindowItemsCommandProvider.class);

	private static final CCache<String, List<RelatedEntry>> s_cache =
			new CCache<>(null, "CommandPaletteRelatedItems", 100, 15, false);

	private record RelatedEntry(String id, String title, String subtitle, String badge,
			String iconSclass, CommandAction action, int baseScore) { }

	@Override
	public String getId() {
		return "org.idempiere.ui.zk.command.related";
	}

	@Override
	public int getPriority() {
		return 15;
	}

	@Override
	public boolean supportsScope(CommandScope scope) {
		return scope == CommandScope.ALL || scope == CommandScope.ACTIONS || scope == CommandScope.MENUS;
	}

	@Override
	public List<CommandItem> search(CommandContext context) {
		int windowId = context.getActiveWindowId();
		int firstTabTableId = context.getFirstTabTableId();
		if (windowId <= 0 || firstTabTableId <= 0) {
			return List.of();
		}

		Properties ctx = context.getCtx();
		String cacheKey = context.getClientId() + "|" + context.getRoleId() + "|"
				+ Env.getAD_Language(ctx) + "|" + windowId + "|" + firstTabTableId;

		List<RelatedEntry> entries = s_cache.get(cacheKey);
		if (entries == null) {
			entries = discoverRelatedEntries(ctx, windowId, firstTabTableId, context.getFirstTabTableName());
			s_cache.put(cacheKey, entries);
		}

		String query = context.getQuery();
		boolean zeroQuery = Util.isEmpty(query, true);
		List<CommandItem> results = new ArrayList<>();

		for (RelatedEntry entry : entries) {
			if (zeroQuery) {
				results.add(CommandItem.builder(entry.id(), entry.title(), CommandCategory.RELATED, entry.action())
						.subtitle(entry.subtitle())
						.badge(entry.badge())
						.iconSclass(entry.iconSclass())
						.score(entry.baseScore())
						.build());
			} else {
				MatchResult mr = CommandFuzzyMatcher.match(query, entry.title(), entry.subtitle());
				if (mr.isMatch()) {
					results.add(CommandItem.builder(entry.id(), entry.title(), CommandCategory.RELATED, entry.action())
							.subtitle(entry.subtitle())
							.badge(entry.badge())
							.iconSclass(entry.iconSclass())
							.highlightRanges(mr.highlights())
							.score(mr.score() + entry.baseScore())
							.build());
				}
			}
		}

		results.sort((a, b) -> Integer.compare(b.getScore(), a.getScore()));
		return results;
	}

	private List<RelatedEntry> discoverRelatedEntries(Properties ctx, int windowId, int tableId, String tableName) {
		MRole role = MRole.getDefault(ctx, false);
		if (role == null) {
			return List.of();
		}
		if (Util.isEmpty(tableName, true)) {
			tableName = MTable.getTableName(ctx, tableId);
		}

		Map<String, RelatedEntry> dedup = new LinkedHashMap<>();
		Set<Integer> discoveredProcessIds = new HashSet<>();
		Set<Integer> discoveredFormIds = new HashSet<>();
		Set<Integer> discoveredInfoIds = new HashSet<>();

		// 1. Windows & nodes from active workflows linked to this window or table
		loadWorkflowRelated(ctx, role, windowId, tableId, dedup, discoveredProcessIds, discoveredFormIds, discoveredInfoIds);

		// 2. Info Windows linked to first tab's table or active window
		loadInfoWindows(ctx, role, windowId, tableId, tableName, dedup, discoveredInfoIds);

		// 3. Standalone Reports & Processes linked to first tab's table or discovered info windows
		loadTableProcesses(ctx, role, windowId, tableId, tableName, dedup, discoveredProcessIds, discoveredFormIds, discoveredInfoIds);

		// 4. Charts with an active datasource on first tab's table
		loadCharts(ctx, role, tableId, dedup);

		// 5. Forms from PA_DocumentStatus on table + previously discovered workflow/process form IDs
		loadForms(ctx, role, tableId, dedup, discoveredFormIds);

		return new ArrayList<>(dedup.values());
	}

	private void loadWorkflowRelated(Properties ctx, MRole role, int windowId, int tableId,
			Map<String, RelatedEntry> dedup, Set<Integer> processIds, Set<Integer> formIds, Set<Integer> infoIds) {
		String sql = "SELECT DISTINCT w.AD_Workflow_ID, n.AD_Window_ID, n.AD_Form_ID, n.AD_InfoWindow_ID, n.AD_Process_ID "
				+ "FROM AD_Workflow w "
				+ "JOIN AD_WF_Node n ON (n.AD_Workflow_ID = w.AD_Workflow_ID AND n.IsActive='Y') "
				+ "WHERE w.IsActive='Y' AND (w.AD_Table_ID=? OR EXISTS ("
				+ "  SELECT 1 FROM AD_WF_Node n0 WHERE n0.AD_Workflow_ID=w.AD_Workflow_ID AND n0.IsActive='Y' AND n0.AD_Window_ID=?))";
		PreparedStatement pstmt = null;
		ResultSet rs = null;
		try {
			pstmt = DB.prepareStatement(sql, null);
			pstmt.setInt(1, tableId);
			pstmt.setInt(2, windowId);
			rs = pstmt.executeQuery();
			while (rs.next()) {
				int wfId = rs.getInt(1);
				Boolean wfAccess = role.getWorkflowAccess(wfId);
				if (wfAccess == null || !wfAccess) {
					continue;
				}
				MWorkflow wf = MWorkflow.get(ctx, wfId);
				String wfName = wf != null ? wf.get_Translation(MWorkflow.COLUMNNAME_Name) : null;
				int relWinId = rs.getInt(2);
				int relFormId = rs.getInt(3);
				int relInfoId = rs.getInt(4);
				int relProcId = rs.getInt(5);

				if (relWinId > 0 && relWinId != windowId) {
					Boolean winAccess = role.getWindowAccess(relWinId);
					if (winAccess != null) {
						MWindow win = MWindow.get(ctx, relWinId);
						if (win != null && win.isActive()) {
							String title = win.get_Translation(MWindow.COLUMNNAME_Name);
							String key = "rel:win:" + relWinId;
							dedup.putIfAbsent(key, new RelatedEntry(
									key, title, wfName, "Workflow",
									Icon.getIconSclass(Icon.WINDOW),
									new CommandAction.OpenWindowFind(0, relWinId, null), 90));
						}
					}
				}
				if (relFormId > 0) {
					formIds.add(relFormId);
				}
				if (relInfoId > 0) {
					addInfoWindowIfAccessible(ctx, role, relInfoId, wfName, dedup, infoIds);
				}
				if (relProcId > 0) {
					processIds.add(relProcId);
				}
			}
		} catch (Exception e) {
			log.log(Level.WARNING, "Failed to load workflow-related items for AD_Window_ID=" + windowId, e);
		} finally {
			DB.close(rs, pstmt);
		}
	}

	private void loadInfoWindows(Properties ctx, MRole role, int windowId, int tableId,
			String tableName, Map<String, RelatedEntry> dedup, Set<Integer> infoIds) {
		String keyColName = !Util.isEmpty(tableName, true) ? tableName + "_ID" : "";
		String sql = "SELECT DISTINCT iw.AD_InfoWindow_ID FROM AD_InfoWindow iw "
				+ "JOIN AD_Table t ON (t.AD_Table_ID=iw.AD_Table_ID AND t.IsActive='Y') "
				+ "WHERE iw.IsActive='Y' AND ("
				+ "  iw.AD_Table_ID=? OR iw.AD_Window_ID=? OR iw.PO_Window_ID=?"
				+ (!keyColName.isEmpty()
					? "  OR (t.IsView='Y' AND EXISTS ("
						+ "SELECT 1 FROM AD_Column c WHERE c.AD_Table_ID=t.AD_Table_ID AND c.ColumnName=? AND c.IsActive='Y') "
						+ "AND EXISTS (SELECT 1 FROM AD_Menu m WHERE m.AD_InfoWindow_ID=iw.AD_InfoWindow_ID AND m.IsActive='Y'))"
					: "")
				+ ")";
		PreparedStatement pstmt = null;
		ResultSet rs = null;
		try {
			pstmt = DB.prepareStatement(sql, null);
			pstmt.setInt(1, tableId);
			pstmt.setInt(2, windowId);
			pstmt.setInt(3, windowId);
			if (!keyColName.isEmpty()) {
				pstmt.setString(4, keyColName);
			}
			rs = pstmt.executeQuery();
			while (rs.next()) {
				addInfoWindowIfAccessible(ctx, role, rs.getInt(1), null, dedup, infoIds);
			}
		} catch (Exception e) {
			log.log(Level.WARNING, "Failed to load related info windows for AD_Table_ID=" + tableId, e);
		} finally {
			DB.close(rs, pstmt);
		}
	}

	private static final CCache<Integer, Boolean> s_infoProcessCache =
			new CCache<>(null, "CommandPaletteInfoHasProcess", 50, 15, false);

	/**
	 * @param infoWindowId AD_InfoWindow_ID
	 * @return true if the info window has at least one active {@code AD_InfoProcess}
	 *         (e.g. Generate Shipments (manual), Generate Invoices (manual))
	 */
	public static boolean hasInfoProcesses(int infoWindowId) {
		if (infoWindowId <= 0) {
			return false;
		}
		Boolean cached = s_infoProcessCache.get(infoWindowId);
		if (cached != null) {
			return cached;
		}
		boolean hasProcess = DB.getSQLValue(null,
				"SELECT 1 FROM AD_InfoProcess WHERE AD_InfoWindow_ID=? AND IsActive='Y'", infoWindowId) > 0;
		s_infoProcessCache.put(infoWindowId, hasProcess);
		return hasProcess;
	}

	private void addInfoWindowIfAccessible(Properties ctx, MRole role, int infoId, String subtitle,
			Map<String, RelatedEntry> dedup, Set<Integer> infoIds) {
		Boolean access = role.getInfoAccess(infoId);
		if (access == null || !access) {
			return;
		}
		MInfoWindow info = MInfoWindow.get(infoId, null);
		if (info == null || !info.isActive()) {
			return;
		}
		infoIds.add(infoId);
		String key = "rel:info:" + infoId;
		String title = info.get_Translation(MInfoWindow.COLUMNNAME_Name);
		String desc = !Util.isEmpty(subtitle, true) ? subtitle : info.get_Translation(MInfoWindow.COLUMNNAME_Description);
		boolean isAction = hasInfoProcesses(infoId);
		dedup.putIfAbsent(key, new RelatedEntry(
				key, title, desc,
				isAction ? "Form" : "Info",
				Icon.getIconSclass(isAction ? Icon.FORM : Icon.INFO),
				new CommandAction.OpenInfoWindow(infoId),
				isAction ? 78 : 84));
	}

	private void loadTableProcesses(Properties ctx, MRole role, int windowId, int tableId, String tableName,
			Map<String, RelatedEntry> dedup, Set<Integer> wfProcessIds, Set<Integer> formIds, Set<Integer> infoIds) {
		String keyColName = !Util.isEmpty(tableName, true) ? tableName + "_ID" : "";
		// Only include standalone processes/reports exposed on AD_Menu and exclude record-bound
		// tab print/button processes (e.g. "Order Print") which require Record_ID > 0.
		String sql = "SELECT DISTINCT p.AD_Process_ID FROM AD_Process p "
				+ "WHERE p.IsActive='Y' AND p.IsDirectPrint='N' "
				+ "AND EXISTS (SELECT 1 FROM AD_Menu m WHERE m.AD_Process_ID=p.AD_Process_ID AND m.IsActive='Y') "
				+ "AND NOT EXISTS (SELECT 1 FROM AD_Tab t WHERE t.AD_Process_ID=p.AD_Process_ID AND t.IsActive='Y') "
				+ "AND ("
				+ "  EXISTS (SELECT 1 FROM AD_ReportView rv WHERE rv.AD_ReportView_ID=p.AD_ReportView_ID AND rv.AD_Table_ID=? AND rv.IsActive='Y') "
				+ "  OR EXISTS (SELECT 1 FROM AD_PrintFormat pf WHERE pf.AD_PrintFormat_ID=p.AD_PrintFormat_ID AND pf.AD_Table_ID=? AND pf.IsActive='Y') "
				+ (!keyColName.isEmpty()
					? "  OR EXISTS (SELECT 1 FROM AD_Process_Para pp WHERE pp.AD_Process_ID=p.AD_Process_ID AND pp.IsActive='Y' "
						+ "AND (pp.ColumnName=? OR EXISTS (SELECT 1 FROM AD_Ref_Table rt "
						+ "WHERE rt.AD_Reference_ID=pp.AD_Reference_Value_ID AND rt.AD_Table_ID=?)))"
					: "  OR EXISTS (SELECT 1 FROM AD_Process_Para pp JOIN AD_Ref_Table rt ON (rt.AD_Reference_ID=pp.AD_Reference_Value_ID) "
						+ "WHERE pp.AD_Process_ID=p.AD_Process_ID AND pp.IsActive='Y' AND rt.AD_Table_ID=?)")
				+ ")";

		PreparedStatement pstmt = null;
		ResultSet rs = null;
		try {
			pstmt = DB.prepareStatement(sql, null);
			pstmt.setInt(1, tableId);
			pstmt.setInt(2, tableId);
			if (!keyColName.isEmpty()) {
				pstmt.setString(3, keyColName);
				pstmt.setInt(4, tableId);
			} else {
				pstmt.setInt(3, tableId);
			}
			rs = pstmt.executeQuery();
			while (rs.next()) {
				wfProcessIds.add(rs.getInt(1));
			}
		} catch (Exception e) {
			log.log(Level.WARNING, "Failed to load related processes for AD_Table_ID=" + tableId, e);
		} finally {
			DB.close(rs, pstmt);
		}

		// Also discover standalone menu-exposed processes wired via AD_InfoProcess on related info windows
		// (or sharing the same Classname as a selection-only AD_InfoProcess, e.g. "Generate Shipments"
		// AD_Process_ID=118 shares InOutGenerate with selection process AD_Process_ID=199 on info window 200008).
		if (!infoIds.isEmpty()) {
			String infoProcSql = "SELECT DISTINCT p.AD_Process_ID FROM AD_InfoProcess ip "
					+ "JOIN AD_Process src ON (src.AD_Process_ID=ip.AD_Process_ID AND src.IsActive='Y') "
					+ "JOIN AD_Process p ON ((p.AD_Process_ID=src.AD_Process_ID "
					+ "  OR (src.Classname IS NOT NULL AND LENGTH(TRIM(src.Classname))>0 AND p.Classname=src.Classname)) "
					+ "  AND p.IsActive='Y' AND p.IsDirectPrint='N') "
					+ "WHERE ip.AD_InfoWindow_ID=? AND ip.IsActive='Y' "
					+ "AND EXISTS (SELECT 1 FROM AD_Menu m WHERE m.AD_Process_ID=p.AD_Process_ID AND m.IsActive='Y') "
					+ "AND NOT EXISTS (SELECT 1 FROM AD_Tab t WHERE t.AD_Process_ID=p.AD_Process_ID AND t.IsActive='Y')";
			for (int infoId : infoIds) {
				PreparedStatement ipStmt = null;
				ResultSet ipRs = null;
				try {
					ipStmt = DB.prepareStatement(infoProcSql, null);
					ipStmt.setInt(1, infoId);
					ipRs = ipStmt.executeQuery();
					while (ipRs.next()) {
						wfProcessIds.add(ipRs.getInt(1));
					}
				} catch (Exception e) {
					log.log(Level.WARNING, "Failed to load AD_InfoProcess items for AD_InfoWindow_ID=" + infoId, e);
				} finally {
					DB.close(ipRs, ipStmt);
				}
			}
		}

		for (int procId : wfProcessIds) {
			Boolean access = role.getProcessAccess(procId);
			if (access == null || !access) {
				continue;
			}
			MProcess proc = MProcess.get(ctx, procId);
			if (proc == null || !proc.isActive() || proc.isDirectPrint()) {
				continue;
			}
			// Skip record-bound tab print processes (e.g. Rpt_C_Order) referenced via AD_Tab.AD_Process_ID
			int tabPrintRef = DB.getSQLValue(null,
					"SELECT 1 FROM AD_Tab WHERE AD_Process_ID=? AND IsActive='Y'", procId);
			if (tabPrintRef > 0) {
				continue;
			}
			if (proc.getAD_Form_ID() > 0) {
				formIds.add(proc.getAD_Form_ID());
			}
			String key = "rel:proc:" + procId;
			boolean isReport = proc.isReport();
			String title = proc.get_Translation(MProcess.COLUMNNAME_Name);
			String desc = proc.get_Translation(MProcess.COLUMNNAME_Description);
			dedup.putIfAbsent(key, new RelatedEntry(
					key, title, desc, isReport ? "Report" : "Process",
					Icon.getIconSclass(isReport ? Icon.REPORT : Icon.PROCESS),
					new CommandAction.LaunchProcess(procId, false, Map.of()),
					isReport ? 82 : 81));
		}
	}

	private void loadCharts(Properties ctx, MRole role, int tableId, Map<String, RelatedEntry> dedup) {
		if (!role.isTableAccess(tableId, true)) {
			return;
		}
		String sql = "SELECT DISTINCT c.AD_Chart_ID FROM AD_Chart c "
				+ "JOIN AD_ChartDatasource ds ON (ds.AD_Chart_ID=c.AD_Chart_ID AND ds.IsActive='Y') "
				+ "WHERE c.IsActive='Y' AND ds.AD_Table_ID=?";
		PreparedStatement pstmt = null;
		ResultSet rs = null;
		try {
			pstmt = DB.prepareStatement(sql, null);
			pstmt.setInt(1, tableId);
			rs = pstmt.executeQuery();
			while (rs.next()) {
				int chartId = rs.getInt(1);
				MChart chart = new MChart(ctx, chartId, null);
				if (chart.getAD_Chart_ID() != chartId || !chart.isActive()) {
					continue;
				}
				String key = "rel:chart:" + chartId;
				String title = chart.get_Translation(MChart.COLUMNNAME_Name);
				dedup.putIfAbsent(key, new RelatedEntry(
						key, title, chart.get_Translation(MChart.COLUMNNAME_Description), "Chart",
						"z-icon-bar-chart",
						new CommandAction.OpenChart(chartId, title), 80));
			}
		} catch (Exception e) {
			log.log(Level.WARNING, "Failed to load related charts for AD_Table_ID=" + tableId, e);
		} finally {
			DB.close(rs, pstmt);
		}
	}

	private void loadForms(Properties ctx, MRole role, int tableId,
			Map<String, RelatedEntry> dedup, Set<Integer> formIds) {
		String sql = "SELECT DISTINCT AD_Form_ID FROM PA_DocumentStatus "
				+ "WHERE IsActive='Y' AND AD_Table_ID=? AND AD_Form_ID IS NOT NULL AND AD_Form_ID>0";
		PreparedStatement pstmt = null;
		ResultSet rs = null;
		try {
			pstmt = DB.prepareStatement(sql, null);
			pstmt.setInt(1, tableId);
			rs = pstmt.executeQuery();
			while (rs.next()) {
				formIds.add(rs.getInt(1));
			}
		} catch (Exception e) {
			log.log(Level.WARNING, "Failed to load related forms for AD_Table_ID=" + tableId, e);
		} finally {
			DB.close(rs, pstmt);
		}

		for (int formId : formIds) {
			Boolean access = role.getFormAccess(formId);
			if (access == null || !access) {
				continue;
			}
			MForm form = MForm.get(ctx, formId);
			if (form == null || !form.isActive()) {
				continue;
			}
			String key = "rel:form:" + formId;
			String title = form.get_Translation(MForm.COLUMNNAME_Name);
			dedup.putIfAbsent(key, new RelatedEntry(
					key, title, form.get_Translation(MForm.COLUMNNAME_Description), "Form",
					Icon.getIconSclass(Icon.FORM),
					new CommandAction.OpenForm(formId), 78));
		}
	}
}
