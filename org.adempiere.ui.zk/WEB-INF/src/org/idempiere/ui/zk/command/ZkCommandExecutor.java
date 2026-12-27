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

import java.util.List;
import java.util.Map;
import java.util.logging.Level;

import org.adempiere.webui.ClientInfo;
import org.adempiere.webui.Extensions;
import org.adempiere.webui.LayoutUtils;
import org.adempiere.webui.adwindow.ADTabpanel;
import org.adempiere.webui.adwindow.ADWindow;
import org.adempiere.webui.adwindow.ADWindowContent;
import org.adempiere.webui.adwindow.ADWindowToolbar;
import org.adempiere.webui.adwindow.IADTabpanel;
import org.adempiere.webui.adwindow.ToolbarProcessButton;
import org.adempiere.webui.apps.ProcessDialog;
import org.adempiere.webui.apps.graph.IChartRendererService;
import org.adempiere.webui.apps.graph.model.ChartModel;
import org.adempiere.webui.component.ToolBarButton;
import org.adempiere.webui.component.Window;
import org.adempiere.webui.editor.WEditor;
import org.adempiere.webui.session.SessionManager;
import org.adempiere.webui.util.DocumentSearch;
import org.adempiere.webui.util.ZKUpdateUtil;
import org.compiere.model.GridField;
import org.compiere.model.GridTab;
import org.compiere.model.MChart;
import org.compiere.model.MQuery;
import org.compiere.model.MTable;
import org.compiere.model.MToolBarButtonRestrict;
import org.compiere.model.PO;
import org.compiere.util.CLogger;
import org.compiere.util.Env;
import org.compiere.util.Util;
import org.idempiere.ui.command.CommandAction;
import org.idempiere.ui.command.CommandContext;
import org.idempiere.ui.command.CommandFilterCompiler;
import org.idempiere.ui.command.CommandRegistry;
import org.idempiere.ui.command.IAIAssistantHandoffHandler;
import org.zkoss.zk.ui.Component;
import org.zkoss.zk.ui.Page;
import org.zkoss.zk.ui.event.AfterSizeEvent;
import org.zkoss.zk.ui.event.Event;
import org.zkoss.zk.ui.event.Events;
import org.zkoss.zk.ui.util.Clients;
import org.zkoss.zul.Div;

/**
 * Executes typed {@link CommandAction} outcomes on the ZK UI thread.
 */
public class ZkCommandExecutor {

	private static final CLogger log = CLogger.getCLogger(ZkCommandExecutor.class);

	private ZkCommandExecutor() {
	}

	/**
	 * Execute the given action on the ZK desktop thread.
	 *
	 * @param action  typed command action
	 * @param context command context snapshot
	 * @param page    active ZK page (used for modal chart preview)
	 */
	public static void execute(CommandAction action, CommandContext context, Page page) {
		if (action == null) {
			return;
		}
		if (action instanceof CommandAction.OpenMenu a) {
			SessionManager.getAppDesktop().onMenuSelected(a.menuId());
		} else if (action instanceof CommandAction.NewWindowRecord a) {
			if (MToolBarButtonRestrict.isNewButtonRestricted(a.windowId())) {
				SessionManager.getAppDesktop().openWindow(a.windowId(), null);
			} else if (a.menuId() > 0) {
				SessionManager.getAppDesktop().onNewRecord(a.menuId());
			} else {
				MQuery query = MQuery.getNoRecordQuery("", true);
				SessionManager.getAppDesktop().openWindow(a.windowId(), query, null);
			}
		} else if (action instanceof CommandAction.OpenWindowFind a) {
			executeOpenWindowFind(a);
		} else if (action instanceof CommandAction.OpenWindowSavedQuery a) {
			executeOpenWindowSavedQuery(a);
		} else if (action instanceof CommandAction.OpenWindowRecord a) {
			executeOpenWindowRecord(a);
		} else if (action instanceof CommandAction.OpenWindowWithFilter a) {
			executeOpenWindowWithFilter(a);
		} else if (action instanceof CommandAction.OpenInfoWindow a) {
			SessionManager.getAppDesktop().openInfo(a.infoWindowId());
		} else if (action instanceof CommandAction.OpenForm a) {
			SessionManager.getAppDesktop().openForm(a.formId());
		} else if (action instanceof CommandAction.OpenChart a) {
			executeOpenChart(a, page);
		} else if (action instanceof CommandAction.LaunchProcess a) {
			executeLaunchProcess(a);
		} else if (action instanceof CommandAction.LaunchWorkflowWithDefaults a) {
			executeLaunchWorkflowWithDefaults(a);
		} else if (action instanceof CommandAction.ContextualToolbarAction a) {
			executeContextualToolbarAction(a);
		} else if (action instanceof CommandAction.ContextualProcessAction a) {
			executeContextualProcessAction(a);
		} else if (action instanceof CommandAction.ContextualDocAction a) {
			executeContextualDocAction(a);
		} else if (action instanceof CommandAction.DocumentNoSearch a) {
			if (!Util.isEmpty(a.documentNo(), true)) {
				new DocumentSearch().openDocumentsByDocumentNo(a.documentNo().trim());
			}
		} else if (action instanceof CommandAction.InlineAnswer a) {
			if (a.zoomAction() != null) {
				execute(a.zoomAction(), context, page);
			}
		} else if (action instanceof CommandAction.AssistantHandoff a) {
			executeAssistantHandoff(a, context);
		} else if (action instanceof CommandAction.CustomAction a) {
			if (a.runnable() != null) {
				a.runnable().run();
			}
		}
		// ApplyScopePrefix is handled directly by CommandPaletteDialog
	}

	private static void executeOpenWindowFind(CommandAction.OpenWindowFind action) {
		if (Util.isEmpty(action.searchText(), true)) {
			var primaryTab = CommandFilterCompiler.findPrimaryTab(Env.getCtx(), action.windowId());
			String tableName = primaryTab != null ? MTable.getTableName(Env.getCtx(), primaryTab.getAD_Table_ID()) : "";
			MQuery emptyQuery = MQuery.getNoRecordQuery(tableName, false);
			SessionManager.getAppDesktop().openWindow(action.windowId(), emptyQuery, adWindow -> {
				if (adWindow != null && adWindow.getADWindowContent() != null) {
					adWindow.getADWindowContent().onFind();
				}
			});
		} else {
			MQuery query = CommandFilterCompiler.compileQuickTextFind(Env.getCtx(), action.windowId(), action.searchText());
			SessionManager.getAppDesktop().openWindow(action.windowId(), query, null);
		}
	}

	private static void executeOpenWindowSavedQuery(CommandAction.OpenWindowSavedQuery action) {
		var primaryTab = CommandFilterCompiler.findPrimaryTab(Env.getCtx(), action.windowId());
		String tableName = primaryTab != null ? MTable.getTableName(Env.getCtx(), primaryTab.getAD_Table_ID()) : "";
		MQuery emptyQuery = MQuery.getNoRecordQuery(tableName, false);
		SessionManager.getAppDesktop().openWindow(action.windowId(), emptyQuery, adWindow -> {
			if (adWindow != null && adWindow.getADWindowContent() != null) {
				adWindow.getADWindowContent().applyUserQuery(action.userQueryId());
			}
		});
	}

	private static void executeOpenWindowRecord(CommandAction.OpenWindowRecord action) {
		if (action.windowId() <= 0 || Util.isEmpty(action.tableName(), true)) {
			return;
		}
		MQuery query;
		if (!Util.isEmpty(action.recordUU(), true)) {
			query = MQuery.getEqualQuery(PO.getUUIDColumnName(action.tableName()), action.recordUU());
		} else {
			MTable table = MTable.get(Env.getCtx(), action.tableName());
			String keyCol = (table != null && table.getKeyColumns().length > 0)
					? table.getKeyColumns()[0]
					: action.tableName() + "_ID";
			query = MQuery.getEqualQuery(keyCol, action.recordId());
		}
		query.setRecordCount(1);
		SessionManager.getAppDesktop().openWindow(action.windowId(), query, null);
	}

	private static void executeOpenWindowWithFilter(CommandAction.OpenWindowWithFilter action) {
		try {
			MQuery query = CommandFilterCompiler.compile(Env.getCtx(), action);
			SessionManager.getAppDesktop().openWindow(action.windowId(), query, null);
		} catch (SecurityException | IllegalArgumentException e) {
			log.log(Level.WARNING, "Blocked invalid filter query for AD_Window_ID=" + action.windowId(), e);
			Clients.showNotification(e.getMessage(), Clients.NOTIFICATION_TYPE_WARNING, null, "top_center", 4000);
		}
	}

	private static void executeOpenChart(CommandAction.OpenChart action, Page page) {
		if (action.chartId() <= 0 || page == null) {
			return;
		}
		final MChart chartModel = new MChart(Env.getCtx(), action.chartId(), null);
		if (chartModel.getAD_Chart_ID() != action.chartId()) {
			return;
		}
		final Window win = new Window();
		win.setTitle(!Util.isEmpty(action.title(), true) ? action.title() : chartModel.getName());
		win.setClosable(true);
		win.setSizable(true);
		win.setMaximizable(true);
		win.setBorder("normal");
		win.setSclass("command-palette-chart-dialog");
		int w = Math.min(820, Math.max(360, ClientInfo.get().desktopWidth - 60));
		int h = Math.min(540, Math.max(300, ClientInfo.get().desktopHeight - 100));
		ZKUpdateUtil.setWidth(win, w + "px");
		ZKUpdateUtil.setHeight(win, h + "px");
		win.setPage(page);

		final Div chartPanel = new Div();
		ZKUpdateUtil.setHflex(chartPanel, "1");
		ZKUpdateUtil.setVflex(chartPanel, "1");
		chartPanel.setSclass("chart-gadget");
		win.appendChild(chartPanel);

		final ChartModel model = new ChartModel();
		model.chart = chartModel;

		chartPanel.addEventListener(Events.ON_AFTER_SIZE, (AfterSizeEvent evt) -> {
			int cw = Math.max(200, evt.getWidth() - 16);
			int ch = Math.max(200, evt.getHeight() - 16);
			chartPanel.getChildren().clear();
			List<IChartRendererService> renderers = Extensions.getChartRendererServices();
			for (IChartRendererService renderer : renderers) {
				if (renderer.renderChart(chartPanel, cw, ch, model, false)) {
					break;
				}
			}
		});

		LayoutUtils.openOverlappedWindow(page.getFirstRoot(), win, "middle_center");
	}

	private static void executeLaunchProcess(CommandAction.LaunchProcess action) {
		ProcessDialog pd = SessionManager.getAppDesktop().openProcessDialog(action.processId(), action.soTrx());
		if (pd != null && !action.defaultParameters().isEmpty() && pd.getParameterPanel() != null) {
			for (Map.Entry<String, Object> entry : action.defaultParameters().entrySet()) {
				WEditor editor = pd.getParameterPanel().getEditor(entry.getKey());
				if (editor != null && !editor.isReadWrite()) {
					continue;
				}
				if (editor != null) {
					editor.setValue(entry.getValue());
				}
			}
		}
	}

	private static void executeLaunchWorkflowWithDefaults(CommandAction.LaunchWorkflowWithDefaults action) {
		if (action.windowId() > 0 && !action.defaultFieldValues().isEmpty()) {
			MQuery query = MQuery.getNoRecordQuery("", true);
			SessionManager.getAppDesktop().openWindow(action.windowId(), query, adWindow -> {
				if (adWindow == null || adWindow.getADWindowContent() == null) {
					return;
				}
				GridTab tab = adWindow.getADWindowContent().getActiveGridTab();
				if (tab == null) {
					return;
				}
				for (Map.Entry<String, Object> entry : action.defaultFieldValues().entrySet()) {
					GridField field = tab.getField(entry.getKey());
					if (field != null && field.isDisplayed() && !field.isReadOnly()) {
						tab.setValue(field, entry.getValue());
					}
				}
			});
		} else if (action.workflowId() > 0) {
			SessionManager.getAppDesktop().openWorkflow(action.workflowId());
		} else if (action.windowId() > 0) {
			SessionManager.getAppDesktop().openWindow(action.windowId(), null);
		}
	}

	private static void executeContextualToolbarAction(CommandAction.ContextualToolbarAction action) {
		ADWindow adWindow = ADWindow.get(action.windowNo());
		if (adWindow == null || adWindow.getADWindowContent() == null) {
			return;
		}
		ADWindowToolbar toolbar = adWindow.getADWindowContent().getToolbar();
		if (toolbar == null) {
			return;
		}
		ToolBarButton btn = toolbar.getButton(action.buttonName());
		if (btn != null && btn.isVisible() && !btn.isDisabled()) {
			Events.sendEvent(new Event(Events.ON_CLICK, btn));
		}
	}

	private static void executeContextualProcessAction(CommandAction.ContextualProcessAction action) {
		ADWindow adWindow = ADWindow.get(action.windowNo());
		if (adWindow == null || adWindow.getADWindowContent() == null) {
			return;
		}
		IADTabpanel tabpanel = adWindow.getADWindowContent().getActiveTabpanel();
		if (tabpanel instanceof ADTabpanel adTabpanel) {
			for (ToolbarProcessButton tpb : adTabpanel.getToolbarProcessButtons()) {
				if (tpb.getProcess_ID() == action.processId()
						&& tpb.getButton().isVisible() && !tpb.getButton().isDisabled()) {
					Events.sendEvent(new Event(Events.ON_CLICK, tpb.getButton()));
					return;
				}
			}
		}
	}

	private static void executeContextualDocAction(CommandAction.ContextualDocAction action) {
		ADWindow adWindow = ADWindow.get(action.windowNo());
		if (adWindow == null || adWindow.getADWindowContent() == null) {
			return;
		}
		ADWindowContent content = adWindow.getADWindowContent();
		content.openDocActionDialog(action.docActionCode());
	}

	private static void executeAssistantHandoff(CommandAction.AssistantHandoff action, CommandContext context) {
		for (IAIAssistantHandoffHandler handler : CommandRegistry.getHandoffHandlers()) {
			if (handler.handleHandoff(context, action.prompt(), action.contextData())) {
				return;
			}
		}
		Clients.showNotification(
				CommandPaletteMessages.get("CommandPaletteNoAssistant", "No AI Assistant panel is installed."),
				Clients.NOTIFICATION_TYPE_INFO, null, "top_center", 3500);
	}
}
