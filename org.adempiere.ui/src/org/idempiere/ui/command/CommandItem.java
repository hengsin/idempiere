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

import java.util.List;
import java.util.Objects;

/**
 * Immutable result item displayed in the Unified Command Palette.
 */
public final class CommandItem {

	/** Character offset range [start, end) to highlight within {@link #getTitle()}. */
	public record HighlightRange(int start, int end) { }

	private final String id;
	private final String title;
	private final String subtitle;
	private final String badge;
	private final String iconSclass;
	private final String imageUrl;
	private final CommandCategory category;
	private final int score;
	private final CommandAction action;
	private final CommandAction secondaryAction;
	private final String secondaryActionTooltip;
	private final int menuNodeId;
	private final boolean favoriteSupported;
	private final String shortcutHint;
	private final String richHtmlContent;
	private final String scopedCss;
	private final List<HighlightRange> highlightRanges;

	private CommandItem(Builder builder) {
		this.id = Objects.requireNonNull(builder.id, "id must not be null");
		this.title = builder.title != null ? builder.title : "";
		this.subtitle = builder.subtitle;
		this.badge = builder.badge;
		this.iconSclass = builder.iconSclass;
		this.imageUrl = builder.imageUrl;
		this.category = Objects.requireNonNull(builder.category, "category must not be null");
		this.score = builder.score;
		this.action = Objects.requireNonNull(builder.action, "action must not be null");
		this.secondaryAction = builder.secondaryAction;
		this.secondaryActionTooltip = builder.secondaryActionTooltip;
		this.menuNodeId = builder.menuNodeId;
		this.favoriteSupported = builder.favoriteSupported;
		this.shortcutHint = builder.shortcutHint;
		this.richHtmlContent = builder.richHtmlContent;
		this.scopedCss = builder.scopedCss;
		this.highlightRanges = builder.highlightRanges == null ? List.of() : List.copyOf(builder.highlightRanges);
	}

	public static Builder builder(String id, String title, CommandCategory category, CommandAction action) {
		return new Builder(id, title, category, action);
	}

	public String getId() {
		return id;
	}

	public String getTitle() {
		return title;
	}

	public String getSubtitle() {
		return subtitle;
	}

	public String getBadge() {
		return badge;
	}

	public String getIconSclass() {
		return iconSclass;
	}

	public String getImageUrl() {
		return imageUrl;
	}

	public CommandCategory getCategory() {
		return category;
	}

	public int getScore() {
		return score;
	}

	public CommandAction getAction() {
		return action;
	}

	public CommandAction getSecondaryAction() {
		return secondaryAction;
	}

	public String getSecondaryActionTooltip() {
		return secondaryActionTooltip;
	}

	public int getMenuNodeId() {
		return menuNodeId;
	}

	public boolean isFavoriteSupported() {
		return favoriteSupported;
	}

	public String getShortcutHint() {
		return shortcutHint;
	}

	public String getRichHtmlContent() {
		return richHtmlContent;
	}

	public String getScopedCss() {
		return scopedCss;
	}

	public List<HighlightRange> getHighlightRanges() {
		return highlightRanges;
	}

	public static final class Builder {
		private final String id;
		private final String title;
		private final CommandCategory category;
		private final CommandAction action;
		private String subtitle;
		private String badge;
		private String iconSclass;
		private String imageUrl;
		private int score;
		private CommandAction secondaryAction;
		private String secondaryActionTooltip;
		private int menuNodeId;
		private boolean favoriteSupported;
		private String shortcutHint;
		private String richHtmlContent;
		private String scopedCss;
		private List<HighlightRange> highlightRanges;

		private Builder(String id, String title, CommandCategory category, CommandAction action) {
			this.id = id;
			this.title = title;
			this.category = category;
			this.action = action;
		}

		public Builder subtitle(String subtitle) {
			this.subtitle = subtitle;
			return this;
		}

		public Builder badge(String badge) {
			this.badge = badge;
			return this;
		}

		public Builder iconSclass(String iconSclass) {
			this.iconSclass = iconSclass;
			return this;
		}

		public Builder imageUrl(String imageUrl) {
			this.imageUrl = imageUrl;
			return this;
		}

		public Builder score(int score) {
			this.score = score;
			return this;
		}

		public Builder secondaryAction(CommandAction secondaryAction, String tooltip) {
			this.secondaryAction = secondaryAction;
			this.secondaryActionTooltip = tooltip;
			return this;
		}

		public Builder favorite(int menuNodeId, boolean supported) {
			this.menuNodeId = menuNodeId;
			this.favoriteSupported = supported;
			return this;
		}

		public Builder shortcutHint(String shortcutHint) {
			this.shortcutHint = shortcutHint;
			return this;
		}

		public Builder richHtml(String richHtmlContent, String scopedCss) {
			this.richHtmlContent = richHtmlContent;
			this.scopedCss = scopedCss;
			return this;
		}

		public Builder highlightRanges(List<HighlightRange> highlightRanges) {
			this.highlightRanges = highlightRanges;
			return this;
		}

		public CommandItem build() {
			return new CommandItem(this);
		}
	}
}
