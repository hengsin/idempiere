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

import java.util.List;
import java.util.function.Consumer;

import org.adempiere.webui.component.Button;
import org.adempiere.webui.component.Checkbox;
import org.adempiere.webui.component.Label;
import org.adempiere.webui.component.Menupopup;
import org.adempiere.webui.component.Textbox;
import org.adempiere.webui.util.ZKUpdateUtil;
import org.adempiere.webui.window.CustomizeGridViewDialog;
import org.compiere.model.MUserQuery;
import org.compiere.model.MUserQuery.ShareScope;
import org.compiere.util.Env;
import org.compiere.util.Msg;
import org.compiere.util.Util;
import org.idempiere.view.SavedViewConfig;
import org.zkoss.zk.ui.Component;
import org.zkoss.zk.ui.event.Events;
import org.zkoss.zk.ui.util.Clients;
import org.zkoss.zul.Div;
import org.zkoss.zul.Hlayout;
import org.zkoss.zul.Menuitem;
import org.zkoss.zul.Menuseparator;
import org.zkoss.zul.Popup;
import org.zkoss.zul.Radio;
import org.zkoss.zul.Radiogroup;
import org.zkoss.zul.Separator;
import org.zkoss.zul.Span;
import org.zkoss.zul.Vlayout;

/**
 * Top Saved View switcher bar docked above the header tab.
 * Supports switching views, switching layout renderers (Table or plugin),
 * layout settings, and saving/forking/sharing views via {@link MUserQuery}.
 */
public class SavedViewBar extends Div {

	private static final long serialVersionUID = 1L;

	private final IViewDataSource dataSource;
	private final Div pillsContainer;
	private final Div inlineFilterSlot;
	private final Hlayout layoutSwitcher;
	private final Button btnSettings;
	private final Button btnSave;
	private final Button btnCloseDrawer;
	private final Popup settingsPopup;
	private final Popup savePopup;

	private Consumer<MUserQuery> onSelectView;
	private Consumer<String> onSelectLayout;
	private Runnable onCustomizeColumns;
	private SaveHandler onSaveView;
	private Runnable onDeleteView;
	private Runnable onCloseDrawer;
	private boolean showAllRecordsPill = true;
	private SettingsProvider settingsProvider;

	private MUserQuery[] views = new MUserQuery[0];
	private MUserQuery activeView;
	private String activeLayout = SavedViewConfig.LAYOUT_TABLE;
	private boolean dirty;
	private boolean hasAdHocFilter;
	private SavedViewConfig currentConfig = new SavedViewConfig();

	@FunctionalInterface
	public interface SaveHandler {
		void save(String name, ShareScope scope, boolean isDefault, boolean saveAsNew);
	}

	@FunctionalInterface
	public interface SettingsProvider {
		Component createSettings(SavedViewConfig config, Runnable onChanged);
	}

	public SavedViewBar(IViewDataSource dataSource) {
		this.dataSource = dataSource;
		setSclass("saved-view-bar");

		Div row = new Div();
		row.setSclass("saved-view-bar-inner");
		appendChild(row);

		pillsContainer = new Div();
		pillsContainer.setSclass("saved-view-pills");
		row.appendChild(pillsContainer);

		inlineFilterSlot = new Div();
		inlineFilterSlot.setSclass("saved-view-inline-slot");
		row.appendChild(inlineFilterSlot);

		layoutSwitcher = new Hlayout();
		layoutSwitcher.setSclass("layout-switcher");
		layoutSwitcher.setSpacing("2px");
		row.appendChild(layoutSwitcher);

		btnSettings = new Button();
		btnSettings.setIconSclass("z-icon-cog");
		btnSettings.setSclass("saved-view-action-btn");
		btnSettings.setTooltiptext(Msg.getMsg(Env.getCtx(), "ViewSettings"));
		btnSettings.addEventListener(Events.ON_CLICK, e -> openSettingsPopup());
		row.appendChild(btnSettings);

		btnSave = new Button(Msg.getMsg(Env.getCtx(), "SaveView"));
		btnSave.setIconSclass("z-icon-bookmark-o");
		btnSave.setSclass("saved-view-action-btn saved-view-save-btn");
		btnSave.addEventListener(Events.ON_CLICK, e -> openSavePopup());
		row.appendChild(btnSave);

		btnCloseDrawer = new Button();
		btnCloseDrawer.setIconSclass("z-icon-times");
		btnCloseDrawer.setSclass("saved-view-close-btn");
		btnCloseDrawer.setTooltiptext(Msg.getMsg(Env.getCtx(), "Close"));
		btnCloseDrawer.addEventListener(Events.ON_CLICK, e -> {
			if (onCloseDrawer != null)
				onCloseDrawer.run();
		});
		row.appendChild(btnCloseDrawer);

		settingsPopup = new Popup();
		settingsPopup.setSclass("saved-view-popover");
		settingsPopup.addEventListener(Events.ON_CANCEL, e -> settingsPopup.close());
		appendChild(settingsPopup);

		savePopup = new Popup();
		savePopup.setSclass("saved-view-popover");
		savePopup.addEventListener(Events.ON_CANCEL, e -> savePopup.close());
		appendChild(savePopup);

		renderLayoutSwitcher();
	}

	public void setOnSelectView(Consumer<MUserQuery> onSelectView) {
		this.onSelectView = onSelectView;
	}

	public void setOnSelectLayout(Consumer<String> onSelectLayout) {
		this.onSelectLayout = onSelectLayout;
	}

	public void setOnCustomizeColumns(Runnable onCustomizeColumns) {
		this.onCustomizeColumns = onCustomizeColumns;
	}

	public void setOnSaveView(SaveHandler onSaveView) {
		this.onSaveView = onSaveView;
	}

	public void setOnDeleteView(Runnable onDeleteView) {
		this.onDeleteView = onDeleteView;
	}

	public void setInlineFilterComponent(Component comp) {
		inlineFilterSlot.getChildren().clear();
		if (comp != null)
			inlineFilterSlot.appendChild(comp);
	}

	public void setOnCloseDrawer(Runnable onCloseDrawer) {
		this.onCloseDrawer = onCloseDrawer;
	}

	public void setCloseButtonVisible(boolean visible) {
		btnCloseDrawer.setVisible(visible);
	}

	/**
	 * Show or hide the built-in "All records" pill (hidden on Info Windows which already
	 * have their own parameter panel and Reset button).
	 * @param show true to show the All records pill
	 */
	public void setShowAllRecordsPill(boolean show) {
		this.showAllRecordsPill = show;
	}

	public void setSettingsProvider(SettingsProvider settingsProvider) {
		this.settingsProvider = settingsProvider;
	}

	public void updateState(MUserQuery[] views, MUserQuery activeView, String activeLayout,
			SavedViewConfig config, boolean dirty) {
		updateState(views, activeView, activeLayout, config, dirty, dirty);
	}

	public void updateState(MUserQuery[] views, MUserQuery activeView, String activeLayout,
			SavedViewConfig config, boolean dirty, boolean hasAdHocFilter) {
		this.views = views != null ? views : new MUserQuery[0];
		this.activeView = activeView;
		this.activeLayout = !Util.isEmpty(activeLayout, true) ? activeLayout : SavedViewConfig.LAYOUT_TABLE;
		this.currentConfig = config != null ? config : new SavedViewConfig();
		this.dirty = dirty;
		this.hasAdHocFilter = hasAdHocFilter;
		renderPills();
		renderLayoutSwitcher();
		updateSaveButtonLabel();
	}

	private void updateSaveButtonLabel() {
		boolean readOnlyShared = activeView != null && !activeView.userCanEdit();
		if (readOnlyShared && dirty) {
			btnSave.setLabel(Msg.getMsg(Env.getCtx(), "SaveAsNewView"));
		} else {
			btnSave.setLabel(Msg.getMsg(Env.getCtx(), "SaveView"));
		}
		if (dirty) {
			btnSave.setSclass("saved-view-action-btn saved-view-save-btn is-dirty");
		} else {
			btnSave.setSclass("saved-view-action-btn saved-view-save-btn");
		}
	}

	private void renderPills() {
		pillsContainer.getChildren().clear();

		if (showAllRecordsPill) {
			// Default "All Records" pill — active only when no Saved View and no ad-hoc filter is applied
			boolean allRecordsActive = activeView == null && !hasAdHocFilter;
			Div allPill = createPill(Msg.getMsg(Env.getCtx(), "AllRecords"), null, SavedViewConfig.LAYOUT_TABLE,
					allRecordsActive, false, null);
			allPill.addEventListener(Events.ON_CLICK, e -> {
				if (onSelectView != null)
					onSelectView.accept(null);
			});
			pillsContainer.appendChild(allPill);
		}

		if (views.length == 0)
			return;

		// Single compact Saved Views dropdown pill showing either the active view or the count
		String selectorLabel = activeView != null
				? activeView.getName()
				: Msg.getMsg(Env.getCtx(), "SavedViews") + " (" + views.length + ")";
		String selectorScope = activeView != null ? getScopeIcon(activeView.getShareScope()) : null;
		String selectorLayout = activeView != null ? activeView.getEffectiveViewLayout() : SavedViewConfig.LAYOUT_TABLE;
		String selectorTip = activeView != null ? activeView.getDescription() : Msg.getMsg(Env.getCtx(), "SavedViews");
		Div selector = createPill(selectorLabel, selectorScope, selectorLayout,
				activeView != null, activeView != null && dirty, selectorTip);
		selector.setSclass(selector.getSclass() + " saved-view-selector");
		Span caret = new Span();
		caret.setSclass("z-icon-caret-down saved-view-selector-caret");
		selector.appendChild(caret);

		Menupopup menu = new Menupopup();
		if (!showAllRecordsPill && activeView != null) {
			Menuitem clearItem = new Menuitem(Msg.getMsg(Env.getCtx(), "Reset"));
			clearItem.setIconSclass("z-icon-undo");
			clearItem.addEventListener(Events.ON_CLICK, e -> {
				if (onSelectView != null)
					onSelectView.accept(null);
			});
			menu.appendChild(clearItem);
			menu.appendChild(new Menuseparator());
		}
		for (MUserQuery uq : views) {
			boolean isActive = activeView != null && activeView.getAD_UserQuery_ID() == uq.getAD_UserQuery_ID();
			Menuitem mi = new Menuitem(uq.getName());
			mi.setIconSclass(isActive ? "z-icon-check" : getLayoutIcon(uq.getEffectiveViewLayout()));
			mi.setCheckmark(false);
			if (!Util.isEmpty(uq.getDescription(), true))
				mi.setTooltiptext(uq.getDescription());
			if (isActive)
				mi.setStyle("font-weight: 600;");
			mi.addEventListener(Events.ON_CLICK, e -> {
				if (onSelectView != null)
					onSelectView.accept(uq);
			});
			menu.appendChild(mi);
		}
		pillsContainer.appendChild(menu);
		selector.addEventListener(Events.ON_CLICK, e -> menu.open(selector, "after_start"));
		pillsContainer.appendChild(selector);
	}

	private Div createPill(String label, String scopeIcon, String layout, boolean active, boolean isDirty, String tooltip) {
		Div pill = new Div();
		StringBuilder cls = new StringBuilder("saved-view-pill");
		if (active)
			cls.append(" active");
		if (isDirty)
			cls.append(" dirty");
		pill.setSclass(cls.toString());
		if (!Util.isEmpty(tooltip, true))
			pill.setTooltiptext(tooltip);

		Span icon = new Span();
		icon.setSclass(getLayoutIcon(layout) + " saved-view-pill-icon");
		pill.appendChild(icon);

		Label lbl = new Label(label);
		lbl.setSclass("saved-view-pill-label");
		pill.appendChild(lbl);

		if (scopeIcon != null) {
			Span sIcon = new Span();
			sIcon.setSclass(scopeIcon + " saved-view-scope-icon");
			pill.appendChild(sIcon);
		}
		if (isDirty) {
			Span dot = new Span();
			dot.setSclass("saved-view-dirty-dot");
			pill.appendChild(dot);
		}
		return pill;
	}

	private void renderLayoutSwitcher() {
		layoutSwitcher.getChildren().clear();
		List<IViewLayoutRendererFactory> factories = ViewLayoutRendererRegistry.getSupportedFactories(dataSource);
		// Hide layout switcher unless multiple renderers (e.g. plugin renderers) are registered
		if (factories.size() <= 1) {
			layoutSwitcher.setVisible(false);
			return;
		}
		layoutSwitcher.setVisible(true);
		for (IViewLayoutRendererFactory f : factories) {
			Button btn = new Button();
			btn.setIconSclass(f.getIconSclass());
			btn.setTooltiptext(f.getLabel(Env.getCtx()));
			boolean active = f.getId().equalsIgnoreCase(activeLayout);
			btn.setSclass(active ? "layout-switcher-btn active" : "layout-switcher-btn");
			btn.addEventListener(Events.ON_CLICK, e -> {
				if (onSelectLayout != null)
					onSelectLayout.accept(f.getId());
			});
			layoutSwitcher.appendChild(btn);
		}
	}

	private void openSettingsPopup() {
		settingsPopup.getChildren().clear();
		Vlayout content = new Vlayout();
		content.setSpacing("8px");
		content.setSclass("saved-view-popover-content");

		if (settingsProvider != null) {
			Component custom = settingsProvider.createSettings(currentConfig, () -> settingsPopup.close());
			if (custom != null) {
				content.appendChild(custom);
				if (onCustomizeColumns != null)
					content.appendChild(new Separator());
			}
		}

		if (onCustomizeColumns != null) {
			Button btnColumns = new Button(Msg.getMsg(Env.getCtx(), "CustomizeGrid"));
			btnColumns.setIconSclass("z-icon-columns");
			btnColumns.setSclass("btn-small");
			ZKUpdateUtil.setHflex(btnColumns, "1");
			btnColumns.addEventListener(Events.ON_CLICK, e -> {
				settingsPopup.close();
				onCustomizeColumns.run();
			});
			content.appendChild(btnColumns);
		}

		settingsPopup.appendChild(content);
		settingsPopup.open(btnSettings, "after_end");
	}

	private void openSavePopup() {
		savePopup.getChildren().clear();
		Vlayout content = new Vlayout();
		content.setSpacing("8px");
		content.setSclass("saved-view-popover-content");

		boolean hasActive = activeView != null;
		boolean canEdit = hasActive && activeView.userCanEdit();
		boolean canShare = new MUserQuery(Env.getCtx(), 0, null).userCanShareToRoleOrTenant();

		Label lblName = new Label(Msg.getMsg(Env.getCtx(), "Name"));
		lblName.setSclass("saved-view-settings-label");
		content.appendChild(lblName);

		Textbox txtName = new Textbox(hasActive ? activeView.getName() : "");
		ZKUpdateUtil.setHflex(txtName, "1");
		txtName.setPlaceholder(Msg.getMsg(Env.getCtx(), "SavedViews"));
		content.appendChild(txtName);

		Radiogroup scopeGroup = new Radiogroup();
		Vlayout scopes = new Vlayout();
		scopes.setSpacing("3px");
		Radio rPrivate = new Radio(Msg.getMsg(Env.getCtx(), "SharePrivate"));
		rPrivate.setValue(ShareScope.PRIVATE.name());
		Radio rRole = new Radio(Msg.getMsg(Env.getCtx(), "ShareRole"));
		rRole.setValue(ShareScope.ROLE.name());
		rRole.setDisabled(!canShare);
		Radio rTenant = new Radio(Msg.getMsg(Env.getCtx(), "ShareTenant"));
		rTenant.setValue(ShareScope.TENANT.name());
		rTenant.setDisabled(!canShare);
		scopeGroup.appendChild(rPrivate);
		scopeGroup.appendChild(rRole);
		scopeGroup.appendChild(rTenant);

		ShareScope initialScope = canEdit ? activeView.getShareScope() : ShareScope.PRIVATE;
		if (initialScope == ShareScope.ROLE && canShare)
			scopeGroup.setSelectedItem(rRole);
		else if (initialScope == ShareScope.TENANT && canShare)
			scopeGroup.setSelectedItem(rTenant);
		else
			scopeGroup.setSelectedItem(rPrivate);

		scopes.appendChild(scopeGroup);
		content.appendChild(scopes);

		Checkbox chkDefault = new Checkbox();
		chkDefault.setLabel(Msg.getMsg(Env.getCtx(), "Default"));
		chkDefault.setChecked(canEdit && activeView.isDefault());
		content.appendChild(chkDefault);

		Hlayout actions = new Hlayout();
		actions.setSpacing("6px");
		java.util.function.Consumer<Boolean> submitSave = saveAsNew -> {
			String name = txtName.getValue() != null ? txtName.getValue().trim() : "";
			if (Util.isEmpty(name, true)) {
				Clients.showNotification(Msg.getMsg(Env.getCtx(), "NeedsName"),
						Clients.NOTIFICATION_TYPE_WARNING, txtName, "end_center", 2500);
				return;
			}
			ShareScope scope = ShareScope.valueOf(scopeGroup.getSelectedItem().getValue());
			savePopup.close();
			if (onSaveView != null)
				onSaveView.save(name, scope, chkDefault.isChecked(), Boolean.TRUE.equals(saveAsNew));
		};

		txtName.addEventListener(Events.ON_OK, e -> {
			Events.sendEvent(new org.zkoss.zk.ui.event.InputEvent(Events.ON_CHANGE, txtName, txtName.getRawText(), null));
			submitSave.accept(!canEdit);
		});
		txtName.addEventListener(Events.ON_CANCEL, e -> {
			savePopup.close();
			btnSave.focus();
		});

		if (canEdit) {
			Button btnUpdate = new Button(Msg.getMsg(Env.getCtx(), "Save"));
			btnUpdate.setSclass("btn-small saved-view-primary-btn");
			btnUpdate.addEventListener(Events.ON_CLICK, e -> submitSave.accept(false));
			actions.appendChild(btnUpdate);
		}

		Button btnSaveNew = new Button(Msg.getMsg(Env.getCtx(), "SaveAsNewView"));
		btnSaveNew.setSclass(canEdit ? "btn-small" : "btn-small saved-view-primary-btn");
		btnSaveNew.addEventListener(Events.ON_CLICK, e -> submitSave.accept(true));
		actions.appendChild(btnSaveNew);

		if (canEdit) {
			Button btnDelete = new Button();
			btnDelete.setIconSclass("z-icon-trash");
			btnDelete.setSclass("btn-small saved-view-danger-btn");
			btnDelete.setTooltiptext(Msg.getMsg(Env.getCtx(), "Delete"));
			btnDelete.addEventListener(Events.ON_CLICK, e -> {
				savePopup.close();
				if (onDeleteView != null)
					onDeleteView.run();
			});
			actions.appendChild(btnDelete);
		}
		content.appendChild(actions);

		savePopup.appendChild(content);
		savePopup.open(btnSave, "after_end");
		txtName.focus();
	}

	private String getLayoutIcon(String layout) {
		IViewLayoutRendererFactory factory = ViewLayoutRendererRegistry.getFactory(layout, dataSource);
		if (factory != null && !Util.isEmpty(factory.getIconSclass(), true))
			return factory.getIconSclass();
		return "z-icon-table";
	}

	private String getScopeIcon(ShareScope scope) {
		if (scope == ShareScope.PRIVATE)
			return "z-icon-lock";
		if (scope == ShareScope.ROLE)
			return "z-icon-users";
		if (scope == ShareScope.TENANT || scope == ShareScope.SYSTEM)
			return "z-icon-globe";
		return null;
	}
}
