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

/**
 * Role-filtered AD catalog entry used to ground {@link IAICommandProvider} resolvers.
 *
 * @param type        menu item type (window, process, report, form, info, workflow, task)
 * @param menuId      AD_Menu_ID (0 if not menu-backed)
 * @param targetId    AD_Window_ID / AD_Process_ID / AD_Form_ID / AD_InfoWindow_ID / AD_Workflow_ID
 * @param name        translated display name
 * @param description translated description
 * @param actionType  AD_Menu Action code (W, P, R, X, I, F, T)
 */
public record CatalogEntry(String type, int menuId, int targetId, String name, String description, String actionType) {
}
