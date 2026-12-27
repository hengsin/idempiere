/******************************************************************************
 * Copyright (C) 2013 Elaine Tan                                              *
 * Copyright (C) 2013 Trek Global
 * This program is free software; you can redistribute it and/or modify it    *
 * under the terms version 2 of the GNU General Public License as published   *
 * by the Free Software Foundation. This program is distributed in the hope   *
 * that it will be useful, but WITHOUT ANY WARRANTY; without even the implied *
 * warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.           *
 * See the GNU General Public License for more details.                       *
 * You should have received a copy of the GNU General Public License along    *
 * with this program; if not, write to the Free Software Foundation, Inc.,    *
 * 59 Temple Place, Suite 330, Boston, MA 02111-1307 USA.                     *
 *****************************************************************************/

package org.adempiere.webui.panel;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.logging.Level;

import org.adempiere.base.Service;
import org.adempiere.webui.adwindow.AbstractADWindowContent;
import org.adempiere.webui.component.Menupopup;
import org.adempiere.webui.desktop.IDesktop;
import org.adempiere.webui.theme.ThemeManager;
import org.adempiere.webui.util.Icon;
import org.adempiere.webui.util.ZKUpdateUtil;
import org.adempiere.webui.window.WCtxHelpSuggestion;
import org.compiere.model.GridField;
import org.compiere.model.GridTab;
import org.compiere.model.I_AD_CtxHelpMsg;
import org.compiere.model.I_AD_InfoWindow;
import org.compiere.model.I_AD_WF_Node;
import org.compiere.model.I_AD_Workflow;
import org.compiere.model.MCtxHelpMsg;
import org.compiere.model.MCtxHelpSuggestion;
import org.compiere.model.MForm;
import org.compiere.model.MInfoWindow;
import org.compiere.model.MProcess;
import org.compiere.model.MRole;
import org.compiere.model.MTab;
import org.compiere.model.MTask;
import org.compiere.model.MUserDefForm;
import org.compiere.model.MUserDefInfo;
import org.compiere.model.PO;
import org.compiere.model.X_AD_CtxHelp;
import org.compiere.util.CLogger;
import org.compiere.util.Env;
import org.compiere.util.Language;
import org.compiere.util.Msg;
import org.compiere.util.Util;
import org.compiere.wf.MWFNode;
import org.compiere.wf.MWorkflow;
import org.zkoss.zk.au.out.AuScript;
import org.zkoss.zk.ui.Component;
import org.zkoss.zk.ui.Desktop;
import org.zkoss.zk.ui.event.Event;
import org.zkoss.zk.ui.event.EventListener;
import org.zkoss.zk.ui.event.Events;
import org.zkoss.zk.ui.util.Clients;
import org.zkoss.zul.Div;
import org.zkoss.zul.Html;
import org.zkoss.zul.Menuitem;
import org.zkoss.zul.Panel;
import org.zkoss.zul.Panelchildren;
import org.zkoss.zul.Popup;
import org.zkoss.zul.Tab;
import org.zkoss.zul.Tabbox;
import org.zkoss.zul.Tabpanel;
import org.zkoss.zul.Tabpanels;
import org.zkoss.zul.Tabs;
import org.zkoss.zul.Vlayout;

/**
 * Controller for the unified contextual right panel:
 * <ul>
 *   <li><b>Summary</b> tab: {@link EntitySummaryPanel} (Quick Info, status badges,
 *       Related Records, Activity &amp; Collaboration, plugin cards)</li>
 *   <li><b>Help</b> tab: field tooltip ({@code pnlToolTip}) and context help ({@code pnlContextHelp})</li>
 *   <li><b>Plugin tabs</b>: contributed via {@link IRightPanelTabProvider} OSGi services</li>
 * </ul>
 * @author Elaine
 */
public class HelpController
{	
	private static final CLogger log = CLogger.getCLogger(HelpController.class);
	private static final String TAB_ID_SUMMARY = "summary";
	private static final String TAB_ID_HELP = "help";

	private Div root;
	private Tabbox tabbox;
	private Tab summaryTab;
	private Tab helpTab;
	private EntitySummaryPanel summaryPanel;
	private Panel pnlToolTip, pnlContextHelp;
	private Html htmlToolTip, htmlContextHelp;
	private final Map<String, PluginTabEntry> pluginTabs = new LinkedHashMap<>();

	private String currentCtxType = X_AD_CtxHelp.CTXTYPE_Home;
	private int currentCtxRecordId = 0;
	private String userPinnedTabId;
	private boolean lastPrefersSummary;
	private boolean programmaticSelect;
	private Desktop desktop;
	
	/**
	 * Default constructor
	 */
	public HelpController()
    {
		root = new Div();
		root.setSclass("right-panel-root");
		root.setClientAttribute("role", "complementary");
		root.setClientAttribute("aria-label", Util.cleanAmp(Msg.getMsg(Env.getCtx(), "QuickInfo")));
		ZKUpdateUtil.setVflex(root, "1");
		ZKUpdateUtil.setHflex(root, "1");
    }

	/**
	 * @return root component of the unified contextual right panel
	 */
	public Component getComponent() {
		return root;
	}

	/**
	 * Render tabbed unified right panel (Summary, Help, and plugin tabs).
	 * @param parent
	 * @param desktopImpl
	 */
	public void render(Component parent, IDesktop desktopImpl)
    {
		this.desktop = parent != null ? parent.getDesktop() : null;
		parent.appendChild(root);

		tabbox = new Tabbox();
		tabbox.setSclass("right-panel-tabbox");
		ZKUpdateUtil.setVflex(tabbox, "1");
		ZKUpdateUtil.setHflex(tabbox, "1");
		root.appendChild(tabbox);

		Tabs tabs = new Tabs();
		tabbox.appendChild(tabs);
		Tabpanels tabpanels = new Tabpanels();
		tabbox.appendChild(tabpanels);

		Properties ctx = Env.getCtx();

		// Tab 1: Summary (Entity 360°)
		summaryTab = new Tab(Util.cleanAmp(Msg.getMsg(ctx, "Summary")));
		summaryTab.setIconSclass(Icon.getIconSclass(Icon.INFO));
		summaryTab.setAttribute("tabId", TAB_ID_SUMMARY);
		tabs.appendChild(summaryTab);

		Tabpanel summaryTabpanel = new Tabpanel();
		summaryTabpanel.setSclass("right-panel-tabpanel");
		summaryPanel = new EntitySummaryPanel();
		summaryTabpanel.appendChild(summaryPanel);
		tabpanels.appendChild(summaryTabpanel);

		// Tab 2: Help (ToolTip + Context Help)
		helpTab = new Tab(Util.cleanAmp(Msg.getMsg(ctx, "Help")));
		helpTab.setIconSclass(Icon.getIconSclass(Icon.HELP));
		helpTab.setAttribute("tabId", TAB_ID_HELP);
		tabs.appendChild(helpTab);

		Tabpanel helpTabpanel = new Tabpanel();
		helpTabpanel.setSclass("right-panel-tabpanel");
		Vlayout helpLayout = new Vlayout();
		helpLayout.setSclass("right-panel-help-layout");
		ZKUpdateUtil.setHflex(helpLayout, "1");
		helpTabpanel.appendChild(helpLayout);
		tabpanels.appendChild(helpTabpanel);

        pnlToolTip = new Panel();
        pnlToolTip.setSclass("dashboard-widget");
        pnlToolTip.setTitle(Msg.getMsg(ctx, "ToolTip"));
    	pnlToolTip.setMaximizable(false);
    	pnlToolTip.setCollapsible(true);
    	pnlToolTip.setOpen(true);
    	pnlToolTip.setBorder("normal");
    	helpLayout.appendChild(pnlToolTip);
    	Panelchildren content = new Panelchildren();
        pnlToolTip.appendChild(content);
        content.appendChild(htmlToolTip = new Html());
        htmlToolTip.setWidgetOverride("defaultMessage", "'"+Msg.getMsg(ctx, "PlaceCursorIntoField")+"'");
        htmlToolTip.setWidgetOverride("onFieldTooltip", "function(origin,opts,header,description,help,entityType)" +
        		"{let s='<html><body><div class=\"help-content\">';" +
        		"if (typeof header == 'undefined') {s=s+'<i>'+this.defaultMessage+'</i>';} " +
        		"else {s=s+'<p><strong>'+header+'</strong></p>';" +
        		"if (typeof description=='string' && description.length > 0) {s=s+'<p><em>'+description+'</em></p>';}" +
        		"if (typeof help=='string' && help.length > 0) {s=s+'<p>'+help+'</p>';}" +
        		"if (typeof entityType=='string' && entityType.length > 0) {s=s+'<p class=\"help-entitytype\">[ '+entityType+' ]</p>';}}" +
        		"s=s+'</div></body></html>';this.setContent(s);}");
        setupFieldTooltip();
        
        pnlContextHelp = new Panel();
        pnlContextHelp.setSclass("dashboard-widget");
        pnlContextHelp.setTitle(Msg.getMsg(ctx, "HowTo"));
        pnlContextHelp.setMaximizable(false);
        pnlContextHelp.setCollapsible(true);
    	pnlContextHelp.setOpen(true);
    	pnlContextHelp.setBorder("normal");
    	helpLayout.appendChild(pnlContextHelp);
    	content = new Panelchildren();
    	pnlContextHelp.appendChild(content);
        content.appendChild(htmlContextHelp = new Html());

		// Tab 3+: OSGi IRightPanelTabProvider tabs
		registerPluginTabs(ctx, tabs, tabpanels, desktopImpl);

		tabbox.addEventListener(Events.ON_SELECT, event -> {
			if (!programmaticSelect && tabbox.getSelectedTab() != null) {
				Object id = tabbox.getSelectedTab().getAttribute("tabId");
				userPinnedTabId = id != null ? id.toString() : null;
			}
		});
        
        renderToolTip(null);
        renderCtxHelp(X_AD_CtxHelp.CTXTYPE_Home, 0);
        renderQuickInfo(null);
    }

	private void registerPluginTabs(Properties ctx, Tabs tabs, Tabpanels tabpanels, IDesktop desktopImpl) {
		try {
			List<IRightPanelTabProvider> providers = Service.locator()
					.list(IRightPanelTabProvider.class).getServices();
			if (providers == null || providers.isEmpty()) {
				return;
			}
			List<IRightPanelTabProvider> sorted = new ArrayList<>(providers);
			sorted.sort(Comparator.comparingInt(IRightPanelTabProvider::getPriority));
			for (IRightPanelTabProvider provider : sorted) {
				if (provider == null || Util.isEmpty(provider.getTabId())) {
					continue;
				}
				try {
					Tab tab = new Tab(Util.cleanAmp(provider.getLabel(ctx)));
					if (!Util.isEmpty(provider.getIconSclass())) {
						tab.setIconSclass(provider.getIconSclass());
					}
					tab.setAttribute("tabId", provider.getTabId());
					tabs.appendChild(tab);

					Tabpanel tp = new Tabpanel();
					tp.setSclass("right-panel-tabpanel");
					provider.createTabContent(tp, desktopImpl);
					tabpanels.appendChild(tp);

					pluginTabs.put(provider.getTabId(), new PluginTabEntry(provider, tab, tp));
				} catch (Exception e) {
					log.log(Level.WARNING, "Failed to initialize right panel tab provider: " + provider.getTabId(), e);
				}
			}
		} catch (Exception e) {
			log.log(Level.FINE, "No IRightPanelTabProvider services available", e);
		}
	}

	/**
	 * Setup client side script for field tooltip
	 */
	public void setupFieldTooltip() {
		if (htmlToolTip == null) {
			return;
		}
		Clients.response("helpControllerFieldTooltip", 
				new AuScript(htmlToolTip, "(function(){let w=zk.Widget.$('#"+htmlToolTip.getUuid()
				+"');zWatch.listen({onFieldTooltip: w});})()"));
		if (summaryPanel != null) {
			summaryPanel.registerQuickInfoComponentId();
		}
	}
    
	/**
	 * Render tooltip content for a field 
	 * @param field
	 */
    public void renderToolTip(GridField field)
    {    	
    	String hdr = null;
    	String desc = null;
    	String help = null;
    	String otherContent = null;
    	String entityType = null;
    	
    	if (field != null)
    	{
    		hdr = field.getHeader();
			if (hdr != null && hdr.length() > 0)
			{	
				if (field.getDescription().length() != 0)
					desc = field.getDescription();
				
				if (field.getHelp().length() != 0)
					help = field.getHelp();
				
				if (Env.IsShowTechnicalInfOnHelp(Env.getCtx())
						&& field.getEntityType().length() != 0)
					entityType = field.getEntityType();
			}
    	}
    	else
    	{
    		otherContent = Msg.getMsg(Env.getCtx(), "PlaceCursorIntoField");
    	}
    	
    	renderToolTip(hdr, desc, help, otherContent, entityType);
    }
    
    /**
     * Render tooltip content, when hdr == null, show otherContent
     * @param hdr
     * @param desc
     * @param help
     * @param otherContent
     */
    public void renderToolTip(String hdr, String  desc, String help, String otherContent,String entityType)
    {
    	if (Util.isEmpty(hdr) && Util.isEmpty(otherContent))
    		pnlToolTip.setVisible(false);
    	else if (!pnlToolTip.isVisible())
    		pnlToolTip.setVisible(true);

    	StringBuilder sb = new StringBuilder();
    	sb.append("<html>\n<body>\n<div class=\"help-content\">\n");
    	
    	if (hdr == null || hdr.trim().length() == 0){
    		if (otherContent == null){
    			otherContent = Msg.getMsg(Env.getCtx(), "PlaceCursorIntoField");
    		}
    		
			sb.append("<p><em>(");
			sb.append (otherContent);
			sb.append (")</em></p>");
    	}else{
    		sb.append("<p><strong>");
    		sb.append(hdr);
    		sb.append("</strong></p>");
    		
    		if (desc != null && desc.trim().length() > 0){
    			sb.append("<p><i>");
    			sb.append(desc);
    			sb.append("</i></p>");
    		}
    		
    		if (help != null && help.trim().length() > 0){
    			sb.append("<p>");
    			sb.append(help);
    			sb.append("</p>");   		}
    		
    		if (Env.IsShowTechnicalInfOnHelp(Env.getCtx()))
    		{
	    		if (entityType != null && entityType.trim().length() > 0){
	    			sb.append("<p class=\"help-entitytype\">[ ");
	    			sb.append(entityType);
	    			sb.append(" ]</p>");

	    		}
    		}
    		
    	}    	
    	
    	sb.append("</div>\n</body>\n</html>");
    	htmlToolTip.setContent(sb.toString());
    }
    
    /**
     * Render context help (AD_CtxHelpMsg)
     * @param ctxType
     * @param recordId
     */
    public void renderCtxHelp(String ctxType, int recordId)
    {
    	if (ctxType != X_AD_CtxHelp.CTXTYPE_Home && ctxType != X_AD_CtxHelp.CTXTYPE_Tab && 
    			ctxType != X_AD_CtxHelp.CTXTYPE_Process && ctxType != X_AD_CtxHelp.CTXTYPE_Form && 
    			ctxType != X_AD_CtxHelp.CTXTYPE_Info && ctxType != X_AD_CtxHelp.CTXTYPE_Workflow && 
    			ctxType != X_AD_CtxHelp.CTXTYPE_Task && ctxType != X_AD_CtxHelp.CTXTYPE_Node)
    		ctxType = X_AD_CtxHelp.CTXTYPE_Home;
    			
    	if (recordId == 0)
    		ctxType = X_AD_CtxHelp.CTXTYPE_Home;

    	this.currentCtxType = ctxType;
    	this.currentCtxRecordId = recordId;
    	
    	pnlToolTip.setVisible(ctxType.equals(X_AD_CtxHelp.CTXTYPE_Tab) || 
    			ctxType.equals(X_AD_CtxHelp.CTXTYPE_Process) || 
    			ctxType.equals(X_AD_CtxHelp.CTXTYPE_Info));
    	pnlContextHelp.setTitle(ctxType.equals(X_AD_CtxHelp.CTXTYPE_Home) ? Msg.getMsg(Env.getCtx(), "GettingStarted") : Msg.getMsg(Env.getCtx(), "HowTo"));
    		
    	StringBuilder sb = new StringBuilder();
    	sb.append("<div class=\"help-content\">\n");
    	    	
    	MCtxHelpMsg ctxHelpMsg = getCtxHelpMsg(ctxType, recordId);
    	String helpMsg, nameMsg, descMsg;
    	Component previousPopup = (Component) pnlContextHelp.removeAttribute("contextMenu");
		if (previousPopup != null)
			previousPopup.detach();
		pnlContextHelp.setContext((Popup)null);
    	if (ctxHelpMsg != null)
    	{
	    	sb.append(stripHtml(ctxHelpMsg.get_Translation(I_AD_CtxHelpMsg.COLUMNNAME_MsgText), false) + "<br>\n");

	    	if (!MRole.getDefault().isTableAccessExcluded(MCtxHelpSuggestion.Table_ID)) {
	    		ContextHelpMenupopup popup = new ContextHelpMenupopup(ctxHelpMsg);
	    		pnlContextHelp.setAttribute("contextMenu", popup);
	    		pnlContextHelp.setContext(popup);
	    		popup.setPage(pnlContextHelp.getPage());
	    	}
    	}
    	else
    	{
    		StringBuilder baseContent = new StringBuilder();
    		StringBuilder translatedContent = new StringBuilder();

    		if (ctxType.equals(X_AD_CtxHelp.CTXTYPE_Tab))
        	{
        		MTab tab = MTab.get(recordId);
        		if (!Env.isBaseLanguage(Env.getCtx(), "AD_Tab")) {

					nameMsg = tab.get_Translation("Name", false);
					if (tab != null && nameMsg != null && nameMsg.length() != 0)
						translatedContent.append("<p><strong>" + nameMsg + "</strong></p>\n");

					descMsg = tab.get_Translation("Description", false);
					if (descMsg != null && descMsg.length() != 0)
						translatedContent.append("<p><em>" + descMsg + "</em></p>\n");

					helpMsg = tab.get_Translation("Help", false);
					if (helpMsg != null && helpMsg.length() != 0)
						translatedContent.append("<p>" + helpMsg + "</p>\n");
					
					if (translatedContent.length() > 0)
					{
						appendEntityType(translatedContent, tab.getEntityType());
					}

				}

				if (tab != null && tab.getName() != null
						&& tab.getName().length() != 0) 
					baseContent.append("<p><strong>" + tab.getName() + "</strong></p>\n");

				if (tab.getDescription() != null
						&& tab.getDescription().length() != 0)
					baseContent.append("<p><em>" + tab.getDescription() + "</em></p>\n");

				if (tab.getHelp() != null
						&& tab.getHelp().length() != 0)
					baseContent.append("<p>" + tab.getHelp() + "</p>\n");				
				
				if (baseContent.length() > 0)
				{
					appendEntityType(baseContent, tab.getEntityType());
				}
				
        		sb.append(Util.isEmpty(translatedContent.toString()) ? baseContent.toString() : translatedContent.toString());

        		addContextHelpMenupopup(tab, baseContent, translatedContent);
        	}
        	else if (ctxType.equals(X_AD_CtxHelp.CTXTYPE_Process))
        	{
        		MProcess process = MProcess.get(Env.getCtx(), recordId);
        		if (!Env.isBaseLanguage(Env.getCtx(), "AD_Process")) {

					nameMsg = process.get_Translation("Name", false);
					if (process != null && nameMsg != null
							&& nameMsg.length() != 0)
						translatedContent.append("<p><strong>" + nameMsg + "</strong></p>\n");

					descMsg = process.get_Translation("Description", false);
					if (descMsg != null && descMsg.length() != 0)
						translatedContent.append("<p><em>" + descMsg + "</em></p>\n");

					helpMsg = process.get_Translation("Help", false);
					if (helpMsg != null && helpMsg.length() != 0)
						translatedContent.append("<p>" + helpMsg + "</p>\n");
					
					if (translatedContent.length() > 0)
					{
						appendEntityType(translatedContent, process.getEntityType());
					}

				} 

				if (process != null && process.getName() != null
						&& process.getName().length() != 0)
					baseContent.append("<p><strong>" + process.getName() + "</strong></p>\n");

				if (process.getDescription() != null
						&& process.getDescription().length() != 0)
					baseContent.append("<p><em>" + process.getDescription() + "</em></p>\n");

				if (process.getHelp() != null
						&& process.getHelp().length() != 0)
					baseContent.append("<p>" + process.getHelp() + "</p>\n");
				
				if (baseContent.length() > 0)
				{
					appendEntityType(baseContent, process.getEntityType());
				}
				
        		sb.append(Util.isEmpty(translatedContent.toString()) ? baseContent.toString() : translatedContent.toString());

        		addContextHelpMenupopup(process, baseContent, translatedContent);
        	}
        	else if (ctxType.equals(X_AD_CtxHelp.CTXTYPE_Form))
        	{
        		MForm form = MForm.get(recordId);
        		MUserDefForm userDef = MUserDefForm.getBestMatch(Env.getCtx(), recordId);

        		if (!Env.isBaseLanguage(Env.getCtx(), "AD_Form")) {

					nameMsg = userDef != null && userDef.getName() != null ? userDef.getName() : form.get_Translation("Name",false);
					if (form != null && nameMsg != null
							&& nameMsg.length() != 0)
						translatedContent.append("<p><strong>" + nameMsg + "</strong></p>\n");

					descMsg = userDef != null && userDef.getDescription() != null ? userDef.getDescription() : form.get_Translation("Description",false);
					if (descMsg != null && descMsg.length() != 0)
						translatedContent.append("<p><em>" + descMsg + "</em></p>\n");

					helpMsg = userDef != null && userDef.getHelp() != null ? userDef.getHelp() : form.get_Translation("Help",false);
					if (helpMsg != null && helpMsg.length() != 0)
						translatedContent.append("<p>" + helpMsg + "</p>\n");

					if (translatedContent.length() > 0)
					{
						appendEntityType(translatedContent, form.getEntityType());
					}
				} 

        		if (form != null) {
        			nameMsg = userDef != null && userDef.getName() != null ? userDef.getName() : form.getName();
        			if (!Util.isEmpty(nameMsg))
        				baseContent.append("<p><strong>").append(nameMsg).append("</strong></p>\n");

        			descMsg = userDef != null && userDef.getDescription() != null ? userDef.getDescription() : form.getDescription();
        			if (!Util.isEmpty(descMsg))
        				baseContent.append("<p><em>").append(descMsg).append("</em></p>\n");

        			helpMsg = userDef != null && userDef.getHelp() != null ? userDef.getHelp() : form.getHelp();
        			if (!Util.isEmpty(helpMsg))
        				baseContent.append("<p>").append(helpMsg).append("</p>\n");
        		}

				if (baseContent.length() > 0)
				{
					appendEntityType(baseContent, form.getEntityType());
				}
				
        		sb.append(Util.isEmpty(translatedContent.toString()) ? baseContent.toString() : translatedContent.toString());

        		addContextHelpMenupopup(form, baseContent, translatedContent);
        	}
        	else if (ctxType.equals(X_AD_CtxHelp.CTXTYPE_Info))
        	{
        		MInfoWindow info = MInfoWindow.getInfoWindow(recordId);
        		// Load User Def
    			MUserDefInfo userDef = MUserDefInfo.getBestMatch(Env.getCtx(), info.getAD_InfoWindow_ID());

    			if (!Env.isBaseLanguage(Env.getCtx(), I_AD_InfoWindow.Table_Name)) {
					nameMsg = info.get_Translation("Name",false);
	    			if(userDef != null && !Util.isEmpty(userDef.getName())) {
	    				nameMsg = userDef.getName();
	    			} 
					if (nameMsg != null
							&& nameMsg.length() != 0) 
						translatedContent.append("<p><strong>" + nameMsg + "</strong></p>\n");

					descMsg = info.get_Translation("Description",false);
	    			if(userDef != null && !Util.isEmpty(userDef.getDescription())) {
	    				descMsg = userDef.getDescription();
	    			} 
					if (descMsg != null && descMsg.length() != 0)
						translatedContent.append("<p><em>" + descMsg + "</em></p>\n");

					helpMsg = info.get_Translation("Help",false);
	    			if(userDef != null && !Util.isEmpty(userDef.getHelp())) {
	    				helpMsg = userDef.getHelp();
	    			} 
					if (helpMsg != null && helpMsg.length() != 0)
						translatedContent.append("<p>" + helpMsg + "</p>\n");
					
					if (translatedContent.length() > 0)
					{
						appendEntityType(translatedContent, info.getEntityType());
					}
				}
        		
    			String name = info.getName();
    			if(userDef != null && !Util.isEmpty(userDef.getName())) {
    				name = userDef.getName();
    			} 
        		if ( name != null
						&& name.length() != 0)
					baseContent.append("<p><strong>" + name + "</strong></p>\n");

    			String description = info.getDescription();
    			if(userDef != null && !Util.isEmpty(userDef.getDescription())) {
    				description = userDef.getDescription();
    			} 
				if (description != null
						&& description.length() != 0)
					baseContent.append("<p><em>" + description + "</em></p>\n");

    			String help = info.getHelp();
    			if(userDef != null && !Util.isEmpty(userDef.getHelp())) {
    				help = userDef.getHelp();
    			} 
				if (help != null
						&& help.length() != 0)
					baseContent.append("<p>" + help + "</p>\n");
				
				if (baseContent.length() > 0)
				{
					appendEntityType(baseContent, info.getEntityType());
				}
				
				sb.append(Util.isEmpty(translatedContent.toString()) ? baseContent.toString() : translatedContent.toString());

				addContextHelpMenupopup(info, baseContent, translatedContent);
        	}
        	else if (ctxType.equals(X_AD_CtxHelp.CTXTYPE_Workflow)) 
        	{
        		MWorkflow workflow = MWorkflow.get(Env.getCtx(), recordId);
        		if (!Env.isBaseLanguage(Env.getCtx(), I_AD_Workflow.Table_Name)) {
					nameMsg = workflow.get_Translation("Name", false);
					if (workflow != null && nameMsg != null
							&& nameMsg.length() != 0) 
						translatedContent.append("<p><strong>" + nameMsg + "</strong></p>\n");

					descMsg = workflow.get_Translation("Description",false);
					if (descMsg != null && descMsg.length() != 0)
						translatedContent.append("<p><em>" + descMsg + "</em></p>\n");

					helpMsg = workflow.get_Translation("Help", false);
					if (helpMsg != null && helpMsg.length() != 0)
						translatedContent.append("<p>" + helpMsg + "</p>\n");
					
					if (translatedContent.length() > 0)
					{
						appendEntityType(translatedContent, workflow.getEntityType());
					}
				}
        		
        		if (workflow != null && workflow.getName() != null
						&& workflow.getName().length() != 0)
					baseContent.append("<p><strong>" + workflow.getName() + "</strong></p>\n");

				if (workflow.getDescription() != null
						&& workflow.getDescription().length() != 0)
					baseContent.append("<p><em>" + workflow.getDescription() + "</em></p>\n");

				if (workflow.getHelp() != null
						&& workflow.getHelp().length() != 0)
					baseContent.append("<p>" + workflow.getHelp() + "</p>\n");
				
				if (baseContent.length() > 0)
				{
					appendEntityType(baseContent, workflow.getEntityType());
				}
				
				sb.append(Util.isEmpty(translatedContent.toString()) ? baseContent.toString() : translatedContent.toString());

				addContextHelpMenupopup(workflow, baseContent, translatedContent);
        	} 
        	else if (ctxType.equals(X_AD_CtxHelp.CTXTYPE_Task)) 
        	{
				MTask task = new MTask(Env.getCtx(), recordId, null);
	
				if (!Env.getLoginLanguage(Env.getCtx()).isBaseLanguage()) {
	
					nameMsg = task.get_Translation("Name",false);
					if (task != null && nameMsg != null
							&& nameMsg.length() != 0) 
						translatedContent.append("<p><strong>" + nameMsg + "</strong></p>\n");
	
					descMsg = task.get_Translation("Description",false);
					if (descMsg != null && descMsg.length() != 0)
						translatedContent.append("<p><em>" + descMsg + "</em></p>\n");
	
					helpMsg = task.get_Translation("Help",false);
					if (helpMsg != null && helpMsg.length() != 0)
						translatedContent.append("<p>" + helpMsg + "</p>\n");
					
					if (translatedContent.length() > 0)
					{
						appendEntityType(translatedContent, task.getEntityType());
					}					
				} 
	
				if (task != null && task.getName() != null
						&& task.getName().length() != 0)
					baseContent.append("<p><strong>" + task.getName() + "</strong></p>\n");
	
				if (task.getDescription() != null
						&& task.getDescription().length() != 0)
					baseContent.append("<p><em>" + task.getDescription() + "</em></p>\n");
	
				if (task.getHelp() != null
						&& task.getHelp().length() != 0)
					baseContent.append("<p>" + task.getHelp() + "</p>\n");
				
				if (baseContent.length() > 0)
				{
					appendEntityType(baseContent, task.getEntityType());
				}
				
				sb.append(Util.isEmpty(translatedContent.toString()) ? baseContent.toString() : translatedContent.toString());

				addContextHelpMenupopup(task, baseContent, translatedContent);
			} 
        	else if (ctxType.equals(X_AD_CtxHelp.CTXTYPE_Node)) 
        	{
				MWFNode node = MWFNode.get(Env.getCtx(), recordId);
	
				if (!Env.isBaseLanguage(Env.getCtx(), I_AD_WF_Node.Table_Name)) {
					nameMsg = node.get_Translation("Name", false);
					if (node != null && nameMsg != null
							&& nameMsg.length() != 0) 
						translatedContent.append("<p><strong>" + nameMsg + "</strong></p>\n");
	
					descMsg = node.get_Translation("Description",false);
					if (descMsg != null && descMsg.length() != 0)
						translatedContent.append("<p><em>" + descMsg + "</em></p>\n");
	
					helpMsg = node.get_Translation("Help", false);
					if (helpMsg != null && helpMsg.length() != 0)
						translatedContent.append("<p>" + helpMsg + "</p>\n");
					
					if (translatedContent.length() > 0)
					{
						appendEntityType(translatedContent, node.getEntityType());
					}
				}
	    		
	    		if (node != null && node.getName() != null
						&& node.getName().length() != 0)
					baseContent.append("<p><strong>" + node.getName() + "</strong></p>\n");
	
				if (node.getDescription() != null
						&& node.getDescription().length() != 0)
					baseContent.append("<p><em>" + node.getDescription() + "</em></p>\n");
	
				if (node.getHelp() != null
						&& node.getHelp().length() != 0)
					baseContent.append("<p>" + node.getHelp() + "</p>\n");
				
				if (baseContent.length() > 0)
				{
					appendEntityType(baseContent, node.getEntityType());
				}
				
				sb.append(Util.isEmpty(translatedContent.toString()) ? baseContent.toString() : translatedContent.toString());

				addContextHelpMenupopup(node, baseContent, translatedContent);
			}
        	else
        	{
        		translatedContent.append("<p><em>(" + Msg.getMsg(Env.getCtx(), "NotAvailable") + ")</em></p>");
        		baseContent.append("<p><em>(" + Msg.getMsg(Language.getBaseAD_Language(), "NotAvailable") + ")</em></p>");
        		sb.append(translatedContent.toString());

        		addContextHelpMenupopup(null, baseContent, translatedContent);
        	}
    	}
	
    	sb.append("</div>");
    	
    	htmlContextHelp.setContent(sb.toString());
    }

    /**
     * Add context help suggestion popup menu
     * @param po
     * @param baseContent
     * @param translatedContent
     */
    private void addContextHelpMenupopup(PO po, StringBuilder baseContent, StringBuilder translatedContent) {
    	if (!MRole.getDefault().isTableAccessExcluded(MCtxHelpSuggestion.Table_ID)) {
    		ContextHelpMenupopup popup = new ContextHelpMenupopup(po, baseContent.toString(), translatedContent.toString());
    		pnlContextHelp.setAttribute("contextMenu", popup);
    		pnlContextHelp.setContext(popup);
    		popup.setPage(pnlContextHelp.getPage());
    	}
    }
    
    /**
	 * Append Entity Type information on a given string
	 *
	 * @param string
	 * @param entityType
	 */
	private void appendEntityType(StringBuilder string, String entityType) {

		if (!Env.IsShowTechnicalInfOnHelp(Env.getCtx()))
				return;

		if (string == null)
			string = new StringBuilder();

		string.append("<p class=\"help-entitytype\">[ ").append(entityType).append(" ]</p>");
	}

    /**
     * Render quick info / Entity 360° summary (backward-compatible entry point).
     * @param obj {@link GridTab}, {@link InfoPanel}, or null
     */
    public void renderQuickInfo(Object obj) {
    	if (obj instanceof GridTab) {
    		renderQuickInfo((GridTab) obj, null);
    	} else if (obj instanceof InfoPanel) {
    		renderQuickInfo((InfoPanel) obj);
    	} else {
    		updateSummaryContext(EntitySummaryContext.empty(currentCtxType, currentCtxRecordId, resolveDesktop()), null);
    	}
	}

    /**
     * Render quick info / Entity 360° summary for an active AD Window tab.
     * @param gridTab active tab (may be null)
     * @param windowContent active window content (may be null)
     */
    public void renderQuickInfo(GridTab gridTab, AbstractADWindowContent windowContent) {
    	if (gridTab == null) {
    		updateSummaryContext(EntitySummaryContext.empty(currentCtxType, currentCtxRecordId, resolveDesktop()), null);
    		return;
    	}
    	String widget = gridTab.getStatusLinesWidget();
    	EntitySummaryContext ctxSnapshot = EntitySummaryContext.fromGridTab(
    			currentCtxType, currentCtxRecordId, gridTab, windowContent, !Util.isEmpty(widget), resolveDesktop());
    	updateSummaryContext(ctxSnapshot, widget);
    }

    /**
     * Render quick info / Entity 360° summary for an active Info Window.
     * @param infoPanel active info panel (may be null)
     */
    public void renderQuickInfo(InfoPanel infoPanel) {
    	if (infoPanel == null) {
    		updateSummaryContext(EntitySummaryContext.empty(currentCtxType, currentCtxRecordId, resolveDesktop()), null);
    		return;
    	}
    	String widget = infoPanel.getStatusLinesWidget();
    	EntitySummaryContext ctxSnapshot = EntitySummaryContext.fromInfoPanel(
    			currentCtxType, currentCtxRecordId, infoPanel, !Util.isEmpty(widget), resolveDesktop());
    	updateSummaryContext(ctxSnapshot, widget);
    }

    /**
     * Cancel pending background timers, clear session caches, and notify plugin tabs.
     */
    public void cleanup() {
    	if (summaryPanel != null) {
    		summaryPanel.cleanup();
    	}
    	for (PluginTabEntry entry : pluginTabs.values()) {
    		try {
    			entry.provider.onCleanup();
    		} catch (Exception e) {
    			log.log(Level.WARNING, "Error cleaning up right panel tab provider: " + entry.provider.getTabId(), e);
    		}
    	}
    }

    private void updateSummaryContext(EntitySummaryContext context, String quickInfoWidgetHtml) {
    	if (summaryPanel != null) {
    		summaryPanel.render(context, quickInfoWidgetHtml);
    	}
    	for (PluginTabEntry entry : pluginTabs.values()) {
    		try {
    			boolean visible = entry.provider.isVisible(context);
    			entry.tab.setVisible(visible);
    			entry.tabpanel.setVisible(visible);
    			entry.provider.onContextChanged(context);
    		} catch (Exception e) {
    			log.log(Level.WARNING, "Error updating right panel tab provider: " + entry.provider.getTabId(), e);
    		}
    	}
    	applySmartTabSelection(context);
    }

    private void applySmartTabSelection(EntitySummaryContext context) {
    	if (tabbox == null || summaryTab == null || helpTab == null) {
    		return;
    	}
    	boolean prefersSummary = context != null && context.prefersSummaryTab();

    	// Keep pinned plugin tab while it remains visible
    	if (userPinnedTabId != null && pluginTabs.containsKey(userPinnedTabId)) {
    		PluginTabEntry entry = pluginTabs.get(userPinnedTabId);
    		if (entry.tab.isVisible()) {
    			selectTabProgrammatically(entry.tab);
    			lastPrefersSummary = prefersSummary;
    			return;
    		}
    		userPinnedTabId = null;
    	}

    	// Reset Help/Summary pin only when transitioning between record and non-record contexts
    	if (userPinnedTabId != null && prefersSummary != lastPrefersSummary) {
    		userPinnedTabId = null;
    	}
    	lastPrefersSummary = prefersSummary;

    	if (userPinnedTabId != null) {
    		if (TAB_ID_SUMMARY.equals(userPinnedTabId)) {
    			selectTabProgrammatically(summaryTab);
    		} else if (TAB_ID_HELP.equals(userPinnedTabId)) {
    			selectTabProgrammatically(helpTab);
    		}
    		return;
    	}

    	selectTabProgrammatically(prefersSummary ? summaryTab : helpTab);
    }

    private void selectTabProgrammatically(Tab tab) {
    	if (tab == null || tabbox.getSelectedTab() == tab) {
    		return;
    	}
    	programmaticSelect = true;
    	try {
    		tabbox.setSelectedTab(tab);
    	} finally {
    		programmaticSelect = false;
    	}
    }

    private Desktop resolveDesktop() {
    	if (desktop != null && desktop.isAlive()) {
    		return desktop;
    	}
    	return root != null ? root.getDesktop() : null;
    }

    private static final class PluginTabEntry {
    	final IRightPanelTabProvider provider;
    	final Tab tab;
    	final Tabpanel tabpanel;

    	PluginTabEntry(IRightPanelTabProvider provider, Tab tab, Tabpanel tabpanel) {
    		this.provider = provider;
    		this.tab = tab;
    		this.tabpanel = tabpanel;
    	}
    }

    /**
     * @param htmlString
     * @param all
     * @return text after strip of html tag
     */
    private String stripHtml(String htmlString, boolean all) 
    {
		htmlString = htmlString
		.replace("<html>", "")
		.replace("</html>", "")
		.replace("<body>", "")
		.replace("</body>", "")
		.replace("<head>", "")
		.replace("</head>", "");
		
		if (all)
			htmlString = htmlString
			.replace(">", "&gt;")
			.replace("<", "&lt;");
		return htmlString;
	}

    /**
     * @param ctxType
     * @param recordId
     * @return MCtxHelpMsg
     */
    private MCtxHelpMsg getCtxHelpMsg(String ctxType, int recordId)
    {
    	MCtxHelpMsg retValue = MCtxHelpMsg.get(ctxType, recordId);
    	return retValue;
    }

    /**
	 * @param content content
	 * @return masked content or empty string if <code>content</code> is null
	 */
	public static String escapeJavascriptContent(String content)
	{
		// If the content is null, then return ''
		if (content == null)
			return "function(){return '';}";
		//
		StringBuilder out = new StringBuilder("function(){return '");
		char[] chars = content.toCharArray();
		for (int i = 0; i < chars.length; i++)
		{
			char c = chars[i];
			switch (c)
			{
				case '\r':
					out.append ("");
					break;
				case '\'':
					out.append ("\\'");
					break;
				case '\n':
					out.append ("<br>");
					break;
				//
				default:
					out.append(c);
					break;
			}
		}
		out.append("';}");
		return out.toString();
	}	//	maskHTML
	
	private class ContextHelpMenupopup extends Menupopup implements EventListener<Event> {
		/**
		 * generated serial id
		 */
		private static final long serialVersionUID = 5430991475805225567L;

		private MCtxHelpMsg ctxHelpMsg;
		private PO po;
		private String baseContent, translatedContent;
		
		private ContextHelpMenupopup(MCtxHelpMsg ctxHelpMsg) {
			super();
			this.ctxHelpMsg = ctxHelpMsg;
			init();
		}

		private ContextHelpMenupopup(PO po, String baseContent, String translatedContent) {
			this.po = po;
			this.baseContent = baseContent;
			this.translatedContent = translatedContent;
			init();
		}
		
		private void init() {
			Menuitem item = new Menuitem();
			if (ctxHelpMsg != null && ctxHelpMsg.getAD_Client_ID() == Env.getAD_Client_ID(Env.getCtx())) {
				item.setLabel(Msg.getMsg(Env.getCtx(), "edit"));
			} else {
				item.setLabel(Msg.getElement(Env.getCtx(), "AD_CtxHelpSuggestion_ID"));
			}
			if (ThemeManager.isUseFontIconForImage())
				item.setIconSclass(Icon.getIconSclass(Icon.FIELD_SUGGESTION));
			else
				item.setImage(ThemeManager.getThemeResource("images/FieldSuggestion16.png"));
			appendChild(item);
			item.addEventListener(Events.ON_CLICK, this);
		}
		
		@Override
		public void onEvent(Event event) throws Exception {
			WCtxHelpSuggestion suggestion = null;
			if (ctxHelpMsg != null)
				suggestion = new WCtxHelpSuggestion(ctxHelpMsg);
			else
				suggestion = new WCtxHelpSuggestion(po, baseContent, translatedContent);
			suggestion.setPage(this.getPage());
			suggestion.doHighlighted();
		}
	}
}
