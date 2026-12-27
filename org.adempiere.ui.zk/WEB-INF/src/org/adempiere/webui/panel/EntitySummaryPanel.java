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

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.atomic.AtomicLong;
import java.util.logging.Level;

import org.adempiere.base.Service;
import org.adempiere.model.ZoomInfoFactory;
import org.adempiere.webui.apps.AEnv;
import org.adempiere.webui.apps.DesktopRunnable;
import org.adempiere.webui.component.Label;
import org.adempiere.webui.component.ToolBarButton;
import org.adempiere.webui.event.ZoomEvent;
import org.adempiere.webui.panel.EntitySummaryDataLoader.ActivityBundle;
import org.adempiere.webui.panel.EntitySummaryDataLoader.ActivityItem;
import org.adempiere.webui.panel.EntitySummaryDataLoader.ActivityType;
import org.adempiere.webui.panel.EntitySummaryDataLoader.RelatedRowPreview;
import org.adempiere.webui.util.Icon;
import org.adempiere.webui.util.ServerPushTemplate;
import org.adempiere.webui.util.ZkContextRunnable;
import org.compiere.Adempiere;
import org.compiere.model.GridTab;
import org.compiere.model.MQuery;
import org.compiere.model.SystemIDs;
import org.compiere.process.DocAction;
import org.compiere.util.CLogger;
import org.compiere.util.DisplayType;
import org.compiere.util.Env;
import org.compiere.util.Msg;
import org.compiere.util.Util;
import org.zkoss.zk.ui.Component;
import org.zkoss.zk.ui.Desktop;
import org.zkoss.zk.ui.event.Events;
import org.zkoss.zk.ui.util.Clients;
import org.zkoss.zul.A;
import org.zkoss.zul.Div;
import org.zkoss.zul.Html;
import org.zkoss.zul.Span;
import org.zkoss.zul.Timer;

/**
 * Unified Entity 360° Summary tab rendered inside {@link HelpController}.
 * <p>
 * Combines:
 * <ul>
 *   <li>Record identity header, status badges, and chronological timeline feed</li>
 *   <li>Existing {@code AD_StatusLine} Quick Info widget</li>
 *   <li>Two-stage async Related Records accordion ({@link ZoomInfoFactory})</li>
 *   <li>OSGi {@link IEntitySummarySectionProvider} extension cards</li>
 * </ul>
 */
public class EntitySummaryPanel extends Div {

	private static final long serialVersionUID = 1L;
	private static final CLogger log = CLogger.getCLogger(EntitySummaryPanel.class);
	private static final String ZOOM_ACROSS_ICON = "ZoomAcross";
	private static final int DEBOUNCE_MS = 250;

	private final EntitySummaryDataLoader dataLoader = new EntitySummaryDataLoader();
	private final AtomicLong loadGeneration = new AtomicLong(0);

	private final Div headerSection = new Div();
	private final Div headerInfoContainer = new Div();
	private final Div timelineContainer = new Div();
	private final Div quickInfoWidgetWrap = new Div();
	private final Html htmlQuickInfo = new Html();
	private final Div relatedRecordsSection = new Div();
	private final Div relatedRecordsBody = new Div();
	private final Div pluginSectionsContainer = new Div();
	private final Timer debounceTimer = new Timer();

	private EntitySummaryContext currentContext;
	private String lastRenderedCacheKey;
	private Map<String, String> docStatusLabels;

	/**
	 * Default constructor.
	 */
	public EntitySummaryPanel() {
		setSclass("entity-summary-container");

		initQuickInfoHtml();
		initSections();
		initDebounceTimer();
	}

	private void initQuickInfoHtml() {
		Env.setContext(Env.getCtx(), "#clientInfo_QuickInfoComponentId", htmlQuickInfo.getUuid());
		htmlQuickInfo.addEventListener(ZoomEvent.EVENT_NAME, event -> {
			if (event instanceof ZoomEvent) {
				Clients.clearBusy();
				ZoomEvent ze = (ZoomEvent) event;
				if (ze.getData() instanceof MQuery) {
					AEnv.zoom((MQuery) ze.getData());
				}
			}
		});
		quickInfoWidgetWrap.setSclass("help-content entity-quickinfo-widget");
		quickInfoWidgetWrap.appendChild(htmlQuickInfo);
		quickInfoWidgetWrap.setVisible(false);
	}

	private void initSections() {
		headerSection.setSclass("entity-summary-card entity-header-card");
		headerSection.appendChild(headerInfoContainer);
		timelineContainer.setSclass("entity-header-timeline");
		timelineContainer.setVisible(false);
		headerSection.appendChild(timelineContainer);
		appendChild(headerSection);
		appendChild(quickInfoWidgetWrap);

		relatedRecordsSection.setSclass("entity-summary-card entity-related-card");
		relatedRecordsSection.setVisible(false);
		relatedRecordsBody.setSclass("entity-related-list");
		relatedRecordsSection.appendChild(buildCardHeader(
				msg(Env.getCtx(), "ZoomAcross", "Related Records"), Icon.getIconSclass(ZOOM_ACROSS_ICON)));
		relatedRecordsSection.appendChild(relatedRecordsBody);
		appendChild(relatedRecordsSection);

		pluginSectionsContainer.setSclass("entity-plugin-sections");
		appendChild(pluginSectionsContainer);
	}

	private void initDebounceTimer() {
		debounceTimer.setDelay(DEBOUNCE_MS);
		debounceTimer.setRepeats(false);
		debounceTimer.stop();
		debounceTimer.addEventListener(Events.ON_TIMER, event -> {
			EntitySummaryContext ctxSnapshot = currentContext;
			if (ctxSnapshot != null && ctxSnapshot.hasActiveRecord()) {
				triggerAsyncLoad(ctxSnapshot, loadGeneration.get());
			}
		});
		appendChild(debounceTimer);
	}

	/**
	 * @return the preserved Quick Info {@link Html} component
	 */
	public Html getHtmlQuickInfo() {
		return htmlQuickInfo;
	}

	/**
	 * Re-register the Quick Info component UUID in context (e.g., if reparented).
	 */
	public void registerQuickInfoComponentId() {
		Env.setContext(Env.getCtx(), "#clientInfo_QuickInfoComponentId", htmlQuickInfo.getUuid());
	}

	/**
	 * Update the Summary tab for the given context and Quick Info HTML widget.
	 * @param context immutable context snapshot
	 * @param quickInfoWidgetHtml HTML string from {@link GridTab#getStatusLinesWidget()} or {@link InfoPanel#getStatusLinesWidget()}
	 */
	public void render(EntitySummaryContext context, String quickInfoWidgetHtml) {
		this.currentContext = context;
		Properties ctx = Env.getCtx();

		// 1. Existing AD_StatusLine Quick Info widget (exact backward compatibility)
		if (!Util.isEmpty(quickInfoWidgetHtml)) {
			quickInfoWidgetWrap.setVisible(true);
			htmlQuickInfo.setContent(quickInfoWidgetHtml);
		} else {
			quickInfoWidgetWrap.setVisible(false);
			htmlQuickInfo.setContent("");
		}

		// 2. Header & status badges
		renderHeader(ctx, context);

		// 3. Plugin sections
		renderPluginSections(context);

		// 4. Async sections (Header timeline + Related Records)
		if (context == null || !context.hasActiveRecord()) {
			debounceTimer.stop();
			loadGeneration.incrementAndGet();
			lastRenderedCacheKey = null;
			timelineContainer.setVisible(false);
			timelineContainer.getChildren().clear();
			relatedRecordsSection.setVisible(false);
			relatedRecordsBody.getChildren().clear();
			return;
		}

		String cacheKey = context.getCacheKey(ctx);
		timelineContainer.setVisible(true);
		relatedRecordsSection.setVisible(true);

		boolean sameKey = cacheKey.equals(lastRenderedCacheKey);
		List<ZoomInfoFactory.ZoomInfo> cachedZoom = dataLoader.getCachedZoomTargets(ctx, context);
		if (sameKey && cachedZoom != null) {
			return;
		}
		lastRenderedCacheKey = cacheKey;

		// Cancel stale in-flight requests and debounce rapid row changes
		long gen = loadGeneration.incrementAndGet();
		debounceTimer.stop();

		if (cachedZoom != null) {
			renderZoomTargets(ctx, context, cachedZoom, gen);
			triggerAsyncActivityOnly(context, gen);
		} else {
			showSkeleton(timelineContainer, 2);
			showSkeleton(relatedRecordsBody, 3);
			debounceTimer.start();
		}
	}

	/**
	 * Force refresh of cached async sections for the active record.
	 */
	public void refreshCurrent() {
		if (currentContext == null || !currentContext.hasActiveRecord()) {
			return;
		}
		dataLoader.invalidate(Env.getCtx(), currentContext);
		lastRenderedCacheKey = null;
		long gen = loadGeneration.incrementAndGet();
		debounceTimer.stop();
		showSkeleton(timelineContainer, 2);
		showSkeleton(relatedRecordsBody, 3);
		triggerAsyncLoad(currentContext, gen);
	}

	/**
	 * Cancel pending timers, invalidate in-flight loads, and clear session caches.
	 */
	public void cleanup() {
		debounceTimer.stop();
		loadGeneration.incrementAndGet();
		lastRenderedCacheKey = null;
		currentContext = null;
		dataLoader.clearAll();
	}

	private void renderHeader(Properties ctx, EntitySummaryContext context) {
		headerInfoContainer.getChildren().clear();

		if (context == null || (!context.hasActiveRecord() && !context.hasQuickInfoWidget()
				&& Util.isEmpty(context.getDisplayTitle()))) {
			Div empty = new Div();
			empty.setSclass("entity-empty-state");
			empty.appendChild(new Label(msg(ctx, "NoRecord", "Select a record to view summary.")));
			headerInfoContainer.appendChild(empty);
			return;
		}

		Div topRow = new Div();
		topRow.setSclass("entity-header-top");

		Div titleBlock = new Div();
		titleBlock.setSclass("entity-header-titles");
		if (!Util.isEmpty(context.getDisplayTitle())) {
			Div tWrap = new Div();
			Label title = new Label(context.getDisplayTitle());
			title.setSclass("entity-header-title");
			tWrap.appendChild(title);
			titleBlock.appendChild(tWrap);
		}
		if (!Util.isEmpty(context.getDisplaySubtitle())) {
			Div sWrap = new Div();
			Label subtitle = new Label(context.getDisplaySubtitle());
			subtitle.setSclass("entity-header-subtitle");
			sWrap.appendChild(subtitle);
			titleBlock.appendChild(sWrap);
		}
		topRow.appendChild(titleBlock);

		if (context.hasActiveRecord()) {
			ToolBarButton refreshBtn = new ToolBarButton();
			refreshBtn.setIconSclass(Icon.getIconSclass(Icon.REFRESH));
			refreshBtn.setSclass("entity-icon-btn");
			refreshBtn.setTooltiptext(Util.cleanAmp(msg(ctx, "Refresh", "Refresh")));
			refreshBtn.addEventListener(Events.ON_CLICK, e -> refreshCurrent());
			topRow.appendChild(refreshBtn);
		}
		headerInfoContainer.appendChild(topRow);

		// Status badges
		boolean hasDocStatus = !Util.isEmpty(context.getDocStatus());
		boolean isInactive = Boolean.FALSE.equals(context.getActive());
		if (hasDocStatus || isInactive) {
			Div badges = new Div();
			badges.setSclass("entity-status-badges");
			if (hasDocStatus) {
				String code = context.getDocStatus();
				String label = getDocStatusLabel(code);
				Span pill = new Span();
				pill.setSclass("entity-status-badge " + resolveDocStatusBadgeClass(code));
				pill.appendChild(new Label(label));
				badges.appendChild(pill);
			}
			if (isInactive) {
				Span pill = new Span();
				pill.setSclass("entity-status-badge entity-badge-inactive");
				pill.appendChild(new Label(msg(ctx, "Inactive", "Inactive")));
				badges.appendChild(pill);
			}
			headerInfoContainer.appendChild(badges);
		}
	}

	private void renderPluginSections(EntitySummaryContext context) {
		pluginSectionsContainer.getChildren().clear();
		if (context == null) {
			return;
		}
		try {
			List<IEntitySummarySectionProvider> providers = Service.locator()
					.list(IEntitySummarySectionProvider.class).getServices();
			if (providers == null || providers.isEmpty()) {
				return;
			}
			List<IEntitySummarySectionProvider> sorted = new ArrayList<>(providers);
			sorted.sort(Comparator.comparingInt(IEntitySummarySectionProvider::getPriority));
			for (IEntitySummarySectionProvider provider : sorted) {
				if (provider != null && provider.isSupported(context)) {
					Div wrapper = new Div();
					wrapper.setSclass("entity-summary-card entity-plugin-card");
					wrapper.setAttribute("sectionId", provider.getSectionId());
					try {
						provider.render(context, wrapper);
						if (!wrapper.getChildren().isEmpty()) {
							pluginSectionsContainer.appendChild(wrapper);
						}
					} catch (Exception e) {
						log.log(Level.WARNING, "Failed to render summary section provider: " + provider.getSectionId(), e);
					}
				}
			}
		} catch (Exception e) {
			log.log(Level.FINE, "No IEntitySummarySectionProvider services available", e);
		}
	}

	private void triggerAsyncLoad(final EntitySummaryContext ctxSnapshot, final long gen) {
		Desktop desktop = resolveDesktop(ctxSnapshot);
		if (desktop == null || !desktop.isAlive()) {
			return;
		}
		final ServerPushTemplate spt = new ServerPushTemplate(desktop);
		ZkContextRunnable runnable = new ZkContextRunnable() {
			@Override
			protected void doRun() {
				if (gen != loadGeneration.get()) {
					return;
				}
				Properties workerCtx = Env.getCtx();
				final List<ZoomInfoFactory.ZoomInfo> zoomTargets = dataLoader.loadZoomTargets(workerCtx, ctxSnapshot);
				if (gen != loadGeneration.get()) {
					return;
				}
				final ActivityBundle activity = dataLoader.loadActivityBundle(workerCtx, ctxSnapshot);
				if (gen != loadGeneration.get()) {
					return;
				}
				spt.executeAsync(() -> {
					if (gen != loadGeneration.get()) {
						return;
					}
					Properties uiCtx = Env.getCtx();
					renderZoomTargets(uiCtx, ctxSnapshot, zoomTargets, gen);
					renderTimelineFeed(uiCtx, activity);
				});
			}
		};
		Adempiere.getThreadPoolExecutor().submit(new DesktopRunnable(runnable, desktop));
	}

	private void triggerAsyncActivityOnly(final EntitySummaryContext ctxSnapshot, final long gen) {
		Desktop desktop = resolveDesktop(ctxSnapshot);
		if (desktop == null || !desktop.isAlive()) {
			return;
		}
		final ServerPushTemplate spt = new ServerPushTemplate(desktop);
		ZkContextRunnable runnable = new ZkContextRunnable() {
			@Override
			protected void doRun() {
				if (gen != loadGeneration.get()) {
					return;
				}
				final ActivityBundle activity = dataLoader.loadActivityBundle(Env.getCtx(), ctxSnapshot);
				if (gen != loadGeneration.get()) {
					return;
				}
				spt.executeAsync(() -> {
					if (gen != loadGeneration.get()) {
						return;
					}
					renderTimelineFeed(Env.getCtx(), activity);
				});
			}
		};
		Adempiere.getThreadPoolExecutor().submit(new DesktopRunnable(runnable, desktop));
	}

	private void renderZoomTargets(Properties ctx, EntitySummaryContext ctxSnapshot,
			List<ZoomInfoFactory.ZoomInfo> targets, long gen) {
		relatedRecordsBody.getChildren().clear();
		if (targets == null || targets.isEmpty()) {
			Label none = new Label(msg(ctx, "NoZoomTarget", "No related records"));
			none.setSclass("entity-muted-text");
			relatedRecordsBody.appendChild(none);
			return;
		}

		for (final ZoomInfoFactory.ZoomInfo zi : targets) {
			Div item = new Div();
			item.setSclass("entity-related-item");

			Div header = new Div();
			header.setSclass("entity-related-header");

			Span chevron = new Span();
			chevron.setSclass("entity-related-chevron " + Icon.getIconSclass("chevron-right"));
			header.appendChild(chevron);

			Label nameLbl = new Label(zi.destinationDisplay);
			nameLbl.setSclass("entity-related-name");
			header.appendChild(nameLbl);

			Span countBadge = new Span();
			countBadge.setSclass("entity-count-badge");
			countBadge.appendChild(new Label(String.valueOf(zi.getRecordCount())));
			header.appendChild(countBadge);

			final Div rowsContainer = new Div();
			rowsContainer.setSclass("entity-related-rows");
			rowsContainer.setVisible(false);

			header.addEventListener(Events.ON_CLICK, e -> {
				boolean expand = !rowsContainer.isVisible();
				rowsContainer.setVisible(expand);
				if (expand) {
					item.setSclass("entity-related-item entity-related-item-open");
					chevron.setSclass("entity-related-chevron " + Icon.getIconSclass("chevron-down"));
					if (rowsContainer.getAttribute("loaded") == null) {
						rowsContainer.setAttribute("loaded", Boolean.TRUE);
						loadRelatedRowsAsync(ctxSnapshot, zi, rowsContainer, gen);
					}
				} else {
					item.setSclass("entity-related-item");
					chevron.setSclass("entity-related-chevron " + Icon.getIconSclass("chevron-right"));
				}
			});

			item.appendChild(header);
			item.appendChild(rowsContainer);
			relatedRecordsBody.appendChild(item);
		}
	}

	private void loadRelatedRowsAsync(final EntitySummaryContext ctxSnapshot,
			final ZoomInfoFactory.ZoomInfo zi, final Div rowsContainer, final long gen) {
		showSkeleton(rowsContainer, 2);
		Desktop desktop = resolveDesktop(ctxSnapshot);
		if (desktop == null || !desktop.isAlive()) {
			return;
		}
		final ServerPushTemplate spt = new ServerPushTemplate(desktop);
		ZkContextRunnable runnable = new ZkContextRunnable() {
			@Override
			protected void doRun() {
				if (gen != loadGeneration.get()) {
					return;
				}
				final List<RelatedRowPreview> rows = dataLoader.loadRelatedRows(Env.getCtx(), ctxSnapshot, zi);
				if (gen != loadGeneration.get()) {
					return;
				}
				spt.executeAsync(() -> {
					if (gen != loadGeneration.get()) {
						return;
					}
					rowsContainer.getChildren().clear();
					for (final RelatedRowPreview row : rows) {
						Div rowDiv = new Div();
						rowDiv.setSclass("entity-related-row");

						Div titleLine = new Div();
						titleLine.setSclass("entity-related-row-title");
						A link = new A(row.getTitle());
						link.setSclass("entity-related-row-link");
						link.addEventListener(Events.ON_CLICK, ev -> {
							MQuery q = EntitySummaryDataLoader.buildSingleRecordQuery(row);
							AEnv.zoom(zi.windowId, q);
						});
						titleLine.appendChild(link);
						rowDiv.appendChild(titleLine);

						if (!Util.isEmpty(row.getSubtitle())) {
							Div subLine = new Div();
							subLine.setSclass("entity-related-row-sub");
							subLine.appendChild(new Label(row.getSubtitle()));
							rowDiv.appendChild(subLine);
						}
						rowsContainer.appendChild(rowDiv);
					}

					Div openAllWrap = new Div();
					openAllWrap.setSclass("entity-related-open-all-wrap");
					A openAll = new A(msg(Env.getCtx(), "Open", "Open all") + " (" + zi.getRecordCount() + ")");
					openAll.setSclass("entity-related-open-all");
					openAll.addEventListener(Events.ON_CLICK, ev -> AEnv.zoom(zi.windowId, zi.query));
					openAllWrap.appendChild(openAll);
					rowsContainer.appendChild(openAllWrap);
				});
			}
		};
		Adempiere.getThreadPoolExecutor().submit(new DesktopRunnable(runnable, desktop));
	}

	private void renderTimelineFeed(Properties ctx, ActivityBundle bundle) {
		timelineContainer.getChildren().clear();
		if (bundle == null || bundle.getFeed().isEmpty()) {
			timelineContainer.setVisible(false);
			return;
		}
		timelineContainer.setVisible(true);

		Div feedList = new Div();
		feedList.setSclass("entity-activity-feed");
		SimpleDateFormat dtFmt = DisplayType.getDateFormat(DisplayType.DateTime, Env.getLanguage(ctx));

		for (final ActivityItem item : bundle.getFeed()) {
			Div row = new Div();
			row.setSclass("entity-activity-item entity-activity-" + item.getType().name().toLowerCase());

			Span icon = new Span();
			icon.setSclass("entity-activity-icon " + resolveActivityIconSclass(item.getType()));
			row.appendChild(icon);

			Div content = new Div();
			content.setSclass("entity-activity-content");

			Div textWrap = new Div();
			if (item.isZoomable()) {
				A link = new A(item.getText());
				link.setSclass("entity-activity-link");
				link.addEventListener(Events.ON_CLICK, e -> {
					MQuery q = new MQuery(item.getZoomTableName());
					if (item.getZoomRecordId() > 0) {
						q.addRestriction(item.getZoomTableName() + "_ID", MQuery.EQUAL, Integer.valueOf(item.getZoomRecordId()));
					} else if (!Util.isEmpty(item.getZoomRecordUU())) {
						q.addRestriction(item.getZoomTableName() + "_UU", MQuery.EQUAL, item.getZoomRecordUU());
					}
					AEnv.zoom(SystemIDs.WINDOW_REQUESTS_ALL, q);
				});
				textWrap.appendChild(link);
			} else {
				Label textLbl = new Label(item.getText());
				textLbl.setSclass("entity-activity-text");
				textWrap.appendChild(textLbl);
			}
			content.appendChild(textWrap);

			StringBuilder meta = new StringBuilder();
			if (!Util.isEmpty(item.getAuthor())) {
				meta.append(item.getAuthor());
			}
			if (item.getTimestamp() != null) {
				if (meta.length() > 0) {
					meta.append(" · ");
				}
				meta.append(dtFmt.format(item.getTimestamp()));
			}
			if (meta.length() > 0) {
				Div metaWrap = new Div();
				Label metaLbl = new Label(meta.toString());
				metaLbl.setSclass("entity-activity-meta");
				metaWrap.appendChild(metaLbl);
				content.appendChild(metaWrap);
			}

			row.appendChild(content);
			feedList.appendChild(row);
		}
		timelineContainer.appendChild(feedList);
	}

	private Div buildCardHeader(String title, String iconSclass) {
		Div hdr = new Div();
		hdr.setSclass("entity-summary-card-header");
		if (!Util.isEmpty(iconSclass)) {
			Span ic = new Span();
			ic.setSclass("entity-card-icon " + iconSclass);
			hdr.appendChild(ic);
		}
		Label lbl = new Label(title);
		lbl.setSclass("entity-card-title");
		hdr.appendChild(lbl);
		return hdr;
	}

	private void showSkeleton(Component container, int lines) {
		container.getChildren().clear();
		for (int i = 0; i < lines; i++) {
			Div sk = new Div();
			sk.setSclass("entity-skeleton-line");
			container.appendChild(sk);
		}
	}

	private Desktop resolveDesktop(EntitySummaryContext ctxSnapshot) {
		if (ctxSnapshot.getDesktop() != null) {
			return ctxSnapshot.getDesktop();
		}
		return getDesktop();
	}

	private String getDocStatusLabel(String code) {
		if (docStatusLabels == null) {
			docStatusLabels = EntitySummaryDataLoader.loadDocStatusLabels();
		}
		return docStatusLabels.getOrDefault(code, code);
	}

	private String resolveDocStatusBadgeClass(String code) {
		if (DocAction.STATUS_Completed.equals(code) || DocAction.STATUS_Closed.equals(code)
				|| DocAction.STATUS_Approved.equals(code)) {
			return "entity-badge-co";
		} else if (DocAction.STATUS_Drafted.equals(code)) {
			return "entity-badge-dr";
		} else if (DocAction.STATUS_InProgress.equals(code) || DocAction.STATUS_WaitingPayment.equals(code)
				|| DocAction.STATUS_WaitingConfirmation.equals(code)) {
			return "entity-badge-ip";
		} else if (DocAction.STATUS_Voided.equals(code) || DocAction.STATUS_Invalid.equals(code)
				|| DocAction.STATUS_NotApproved.equals(code)) {
			return "entity-badge-vo";
		} else if (DocAction.STATUS_Reversed.equals(code)) {
			return "entity-badge-re";
		}
		return "entity-badge-default";
	}

	private String resolveActivityIconSclass(ActivityType type) {
		switch (type) {
		case CHAT:
			return Icon.getIconSclass(Icon.COMMENT);
		case REQUEST:
			return Icon.getIconSclass(Icon.EDIT);
		case STATUS:
		default:
			return Icon.getIconSclass(Icon.CHANGE_LOG);
		}
	}

	private static String msg(Properties ctx, String key, String fallback) {
		String val = Msg.getMsg(ctx, key);
		if (Util.isEmpty(val) || key.equals(val)) {
			return fallback;
		}
		return Util.cleanAmp(val);
	}
}
