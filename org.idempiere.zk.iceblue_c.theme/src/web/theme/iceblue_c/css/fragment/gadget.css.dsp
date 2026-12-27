<%-- z-panel customization --%>
.z-panel-noborder {
	border: none !important;
}
.z-panelchildren {
	border: none;
	height: 100%;
}
.z-panel-head {
	padding: 0;
	border: none;
	background: var(--zk-gadget-panel-header-background-color, #ffffff);
}
.z-panel-head .z-panel-header {
	margin: 0;
	padding: 8px 12px;
	background: var(--zk-gadget-panel-header-background-color, #ffffff);
	border-bottom: 1px solid var(--zk-gadget-panel-header-border-color, #f1f5f9);
}
.z-caption {
	display: flex;
	align-items: center;
	width: 100%;
}
.z-caption .z-caption-content {
	cursor: move;
	padding: 0px;
	font-size: 13px;
	font-weight: 600;
	color: var(--zk-gadget-panel-header-text-color, #1e293b);
	letter-spacing: 0.01em;
}
.dashboard-widget .z-caption-content {
	flex: 1 1 auto;
	min-width: 0;
}
.dashboard-widget .z-panel-icons {
	margin-left: auto;
	flex-shrink: 0;
}
.z-panel-icon {
	font-size: 12px !important;
	color: var(--zk-gadget-panel-icon-color, #94a3b8) !important;
	margin: 0 0 0 4px !important;
	line-height: 1 !important;
	border: 0px !important;
	border-radius: 4px !important;
	padding: 4px 6px !important;
	display: inline-flex !important;
	align-items: center !important;
	justify-content: center !important;
	transition: background-color 0.15s ease, color 0.15s ease;
}
.z-panel-icon:hover {
	color: var(--zk-gadget-panel-icon-hover-color, #1e293b) !important;
	background-color: var(--zk-gadget-panel-icon-hover-bg, #f1f5f9) !important;
}

<%-- dashboard widget --%>
.dashboard-layout {
	width: 100%;
	height: 100%;
	position: relative;
}

.dashboard-column {
	padding: 2px 4px;
}

.dashboard-widget.z-panel {
	display: flex; 
	flex-direction: column; 
	justify-content: stretch;
	background: var(--zk-gadget-panel-body-background-color, #ffffff);
	border: 1px solid var(--zk-gadget-dashboard-widget-border-color, #e2e8f0);
	border-radius: var(--zk-gadget-border-radius, 8px);
	box-shadow: var(--zk-gadget-box-shadow, 0 1px 3px 0 rgba(0, 0, 0, 0.05));
	transition: box-shadow 0.2s ease, border-color 0.2s ease;
	overflow: hidden;
}
.dashboard-widget.z-panel:hover {
	box-shadow: var(--zk-gadget-box-shadow-hover, 0 4px 6px -1px rgba(0, 0, 0, 0.07));
}
.dashboard-widget > .z-panel-body {
	flex-grow: 1;
	background: var(--zk-gadget-panel-body-background-color, #ffffff);
}
.dashboard-widget .z-panelchildren {
	background: var(--zk-gadget-panel-body-background-color, #ffffff);
}
.dashboard-widget {
	margin-top: 4px;
	margin-bottom: 8px;
	margin-left: auto; 
	margin-right: auto;
	position: relative;
	width: calc(100% - 6px);	
	height: 100%;
}
.dashboard-widget-max {
	margin: 0;
	width: 100%;
	height: 100%;
	border-radius: 0 !important;
	box-shadow: none !important;
}
.dashboard-widget.dashboard-widget-max > .z-panel-body > .z-panelchildren {
	overflow: auto;
}

<%-- side panel (left / right) overrides --%>
.desktop-left-column .dashboard-widget.z-panel:not(.dashboard-widget-max),
.desktop-right-column .dashboard-widget.z-panel:not(.dashboard-widget-max) {
	box-shadow: none;
	border-radius: 6px;
	margin: 2px auto 6px auto;
	width: calc(100% - 8px);
}

<%-- favourites gadget --%>
.favourites-box {
	width: 100%;
	margin: auto;
	padding: 1px 0px 1px 0px;
}

.favourites-box .z-vbox {
	width: 100%;
}

.favourites-box .z-hbox {
	padding: 0px 4px;
	width: 100%; 
}

.favourites-box .z-toolbar-start {
	float: right;
}
.favourites-box .trash-font-icon {
	font-family: var(--zk-icon-font-family);
	font-size: 20px;
}
.fav-new-btn img {
	height: 16px;
	width: 16px;
}

<%-- recent items gadget --%>
.recentitems-box {
	width: 100%;
	margin: auto;
	padding: 1px 0px 1px 0px;
}

.recentitems-box .z-panelchildren {
	padding: 0px;
}

.recentitems-box .menu-href [class^="z-icon-"] {
	font-size: 12px !important;
	color: var(--zk-gadget-recent-item-text-color);
}

.recentitems-box A {
	display: block;
	padding: 2px 14px 2px 18px;
 	line-height: 24px;
	color: var(--zk-gadget-recent-item-text-color) !important;
}
.recentitems-box A.menu-href:hover {
	background: var(--zk-gadget-recent-item-hover-background-color);
	text-decoration: none !important;
}

.recentitems-box .z-toolbar-start {
	float: right;
}
.recentitems-box A.trash-toolbarbutton {
	display: inline-block;
	padding: 2px 11px;
	border: none;
}
.recentitems-box .z-toolbar .z-toolbar-content {
	display: inline-flex;
	align-items: center;
}
.recentitems-box .trash-font-icon {
	font-family: var(--zk-icon-font-family);
	font-size: 12px;
}

<%-- embedded report content --%>
.dashboard-report-iframe {
	min-height:300px; 
	border: 1px solid lightgray; 
	margin:auto;
	width: 99%;
}
.dashboard-report-toolbar .z-toolbar-content {
	display: block;
}
.dashboard-report-toolbar .rowcount-label {
	float: right;
	padding: 5px;
}
.fill-mandatory-process-para-wrapper {
    padding: 11px;
    display: flex;
    flex-direction: column;
    max-width: 500px;
}

.fill-mandatory-process-para-text {
	background: var(--zk-gadget-mandatory-process-background-color);
	color: var(--zk-gadget-mandatory-process-text-color);
    padding: 10px;
    border-radius: 5px;
    opacity: 90%;
}

<%-- views gadget --%>	
.views-box {
	width: 100%;
	margin: auto;
	padding: 2px 0px 2px 0px;
}
.views-box .z-vbox {
	width: 100%;
}
.views-box .z-toolbarbutton {
	width: 100%;
	padding: 4px 14px;
	line-height: 24px;
}
.views-box .z-toolbarbutton:hover {
	background: var(--zk-gadget-recent-item-hover-background-color);
	color: var(--zk-gadget-views-button-hover-text-color);
}
.views-box .link img {
	height: 16px;
	width: 16px;
}
.views-box .z-toolbarbutton [class^="z-icon"] {
	text-align: center;
}
.views-box .z-toolbarbutton [class^="z-icon"]:before {
	width: 16px;
	display: inline-block;
}
.views-box .z-toolbarbutton .z-toolbarbutton-content {
	justify-content: left;
}

<%-- activities gadget --%>
.activities-box {
	width: 100%;
	margin: auto;
	padding: 0px 14px;
	cursor: pointer;
}
.activities-box .z-vbox {
	width: 100%;
}
.activities-box .z-button {
	text-align: left;
}

<%-- performance indicator --%>
.performance-indicator {
	margin: auto;
	position: relative; 
}
.performance-indicator img {
	display: block; 
	margin: 0px;
}
.window-view-pi .performance-indicator img {
}
.performance-indicator-box {
	background-color: var(--zk-gadget-performance-indicator-background-color); 
	border: 1px solid var(--zk-gadget-performance-indicator-border-color); 
	border-radius: 3px; 
	cursor: pointer;
}
.performance-indicator-title {
	text-align: center; 
	background-color: var(--zk-gadget-performance-title-background-color); 
	border: 1px solid var(--zk-gadget-performance-title-background-color);
	padding-top: 4px; 
	padding-bottom: 4px;
	min-height: 48px;
	width: 100%;
	display: flex;  
	justify-content: center;
	align-items: center;
}
.performance-panel .z-grid {
	border: none;
	margin:0px; 
	padding:0px; 
	position: relative;
	width: 100%;
}
.gauge-indicator-title {
	text-align: center;
	padding-top: 1px; 
	padding-bottom: 1px;
	line-height:12px;
}
.performance-gadget {
	display: flex;
 	justify-content: center;
 	align-items: center;
	cursor: pointer;
}
.performance-gadget > .z-div {
	width: 100%;	
}

@media screen and (min-width: 768px) {
	.dashboard-row .chart-gadget {
		max-height: 300px; 
	}
}

@media screen and (max-width: 767px) {
	.dashboard-row .chart-gadget {
		max-height: 150px; 
	}
}

<%-- chart gadget --%>
.dashboard-widget.dashboard-widget-max .chart-gadget {
	height: 100% !important; 
}
.chart-gadget {
	text-align: center !important;
}

<%-- status line gadget --%>
.statusline-wrapper {
	height: 100%;
}
.statusline-gadget {
	display: flex;
	flex-direction: column;
 	justify-content: center;
 	align-items: center;
 	height: 100%;
 	padding: 10px 0px;
}

<%-- help gadget --%>
.help-content
{
	padding: 5px;
	font-size: 12px;
	font-weight: normal;
	line-height: 1.3em;
}
.help-content p {
	margin-bottom: 7px;
}
.mobile .help-content
{
	font-size: 14px;
}

<%-- User Favorite Dashboard Panel Start --%>
.fav-tree-panel .z-panelchildren {
  padding: 0px;
	color: var(--zk-gadget-recent-item-text-color) !important;
}
.fav-tree-panel .z-treerow .z-treecell {
  border-top: 0px;
}
.fav-toolbar-div {
  position: relative;
  width: 100%;
}
.fav-tree-btn {
  margin-left: 5px !important;
  padding: 3px 15px;
	border: 1px solid var(--zk-gadget-favorite-button-border-color);
}
.fav-folder-textbox {
  width: 100%;
}
.fav-expand-mode {
  transform: rotate(180deg);
}
.fav-mobile-ctx-menu {
  margin: 0px 5px;
  padding: 0px 5px;
  vertical-align: middle;
}
<%-- favourites new button --%>
.new-toolbarbutton.z-toolbarbutton {
	padding: 2px 5px;
}

<%-- help icon and popup for gadget --%>
.dashboard-content-help-icon {
	padding: 5px;
	cursor: default;
	visibility: hidden;
}
.z-caption:hover .dashboard-content-help-icon {
	visibility: visible;
}
.dashboard-content-help-popup {
	display: none;
}
.dashboard-content-help-icon:hover ~ .dashboard-content-help-popup {
	display: inline-flex;
	background: var(--zk-gadget-help-popup-background-color);
	color: var(--zk-gadget-help-popup-text-color);
	border-radius: 5px;
	padding: 4px 7px;
    position: fixed;
    z-index: 1800;
    max-width: 300px;
}
.dashboard-content-help .z-popup-content {
	background: var(--zk-gadget-help-popup-background-color);
	color: var(--zk-gadget-help-popup-text-color);
	border-radius: 5px;
}
.dashboard-widget .z-toolbar {
    padding: 6px 13px 0px 13px;
}
.dashboard-widget .z-row-content {
	padding: 1px 5px;
}

.dashboard-widget .z-row-inner {
	border-top: none;
}

<%-- Unified Contextual Right Panel --%>
.right-panel-root {
	display: flex;
	flex-direction: column;
	height: 100%;
	width: 100%;
	overflow: hidden;
}
.right-panel-tabbox {
	display: flex;
	flex-direction: column;
	height: 100%;
	border: none;
}
.right-panel-tabbox > .z-tabs {
	flex: 0 0 auto;
}
.right-panel-tabbox > .z-tabpanels {
	flex: 1 1 auto;
	overflow: hidden;
}
.right-panel-tabpanel {
	height: 100%;
	overflow-y: auto;
	overflow-x: hidden;
	padding: 12px;
	box-sizing: border-box;
}
.right-panel-help-layout {
	width: 100%;
}
.right-panel-overlay.z-popup {
	box-shadow: -4px 0 16px rgba(15, 23, 42, 0.18);
	padding-top: 24px;
}
.right-panel-overlay-close {
	position: absolute;
	top: 4px;
	right: 6px;
	z-index: 2;
	padding: 2px 6px;
}
.entity-summary-container {
	display: flex;
	flex-direction: column;
	gap: 12px;
	width: 100%;
	box-sizing: border-box;
}
.entity-summary-card {
	background: #ffffff;
	border: 1px solid var(--zk-gadget-dashboard-widget-border-color, #e2e8f0);
	border-radius: 6px;
	padding: 12px 14px;
	box-sizing: border-box;
}
.entity-summary-card-header {
	display: flex;
	align-items: center;
	gap: 8px;
	margin-bottom: 10px;
	font-weight: 600;
	font-size: 13px;
	color: #1e293b;
}
.entity-card-icon {
	color: #475569;
	font-size: 13px;
}
.entity-header-top {
	display: flex;
	align-items: flex-start;
	justify-content: space-between;
	gap: 8px;
}
.entity-header-titles {
	min-width: 0;
	flex: 1 1 auto;
	display: flex;
	flex-direction: column;
	gap: 3px;
}
.entity-header-title {
	font-weight: 600;
	font-size: 13.5px;
	line-height: 1.35;
	color: #0f172a;
	word-break: break-word;
}
.entity-header-subtitle {
	font-size: 12px;
	color: #475569;
}
.entity-icon-btn {
	flex: 0 0 auto;
	padding: 2px 4px;
	color: #475569;
}
.entity-status-badges {
	display: flex;
	flex-wrap: wrap;
	gap: 6px;
	margin-top: 8px;
}
.entity-status-badge {
	display: inline-block;
	padding: 2px 8px;
	border-radius: 999px;
	font-size: 11px;
	font-weight: 600;
	line-height: 1.4;
}
.entity-badge-co {
	background-color: #dcfce7;
	color: #166534;
}
.entity-badge-dr {
	background-color: #f1f5f9;
	color: #334155;
}
.entity-badge-ip {
	background-color: #dbeafe;
	color: #1e40af;
}
.entity-badge-vo {
	background-color: #fee2e2;
	color: #991b1b;
}
.entity-badge-re {
	background-color: #fef3c7;
	color: #92400e;
}
.entity-badge-inactive {
	background-color: #fee2e2;
	color: #991b1b;
}
.entity-badge-default {
	background-color: #e2e8f0;
	color: #1e293b;
}
.entity-quickinfo-widget {
	background: #f8fafc;
	border: 1px solid var(--zk-gadget-dashboard-widget-border-color, #e2e8f0);
	border-radius: 6px;
	padding: 10px 12px;
}
.entity-plugin-sections {
	display: flex;
	flex-direction: column;
	gap: 12px;
}
.entity-related-list {
	display: flex;
	flex-direction: column;
	gap: 8px;
}
.entity-related-item {
	border: 1px solid #e2e8f0;
	border-radius: 6px;
	overflow: hidden;
	background: #ffffff;
}
.entity-related-item-open {
	border-color: #cbd5e1;
}
.entity-related-header {
	display: flex;
	align-items: center;
	gap: 8px;
	padding: 9px 12px;
	cursor: pointer;
	background: #f8fafc;
	font-size: 12.5px;
	line-height: 1.4;
	color: #1e293b;
}
.entity-related-header:hover {
	background: #eff6ff;
}
.entity-related-chevron {
	font-size: 10px;
	color: #64748b;
	width: 12px;
	flex: 0 0 auto;
	text-align: center;
}
.entity-related-name {
	flex: 1 1 auto;
	min-width: 0;
	word-break: break-word;
	line-height: 1.35;
}
.entity-count-badge {
	flex: 0 0 auto;
	min-width: 24px;
	text-align: center;
	background: #e2e8f0;
	color: #1e293b;
	font-size: 11px;
	font-weight: 600;
	padding: 2px 8px;
	border-radius: 999px;
}
.entity-related-rows {
	border-top: 1px solid #e2e8f0;
	padding: 6px 12px 10px 12px;
	display: flex;
	flex-direction: column;
	background: #ffffff;
}
.entity-related-row {
	display: flex;
	flex-direction: column;
	gap: 3px;
	padding: 8px 6px;
	border-bottom: 1px solid #f1f5f9;
	border-radius: 4px;
}
.entity-related-row:hover {
	background: #f8fafc;
}
.entity-related-row-title {
	display: block;
}
.entity-related-row-link {
	font-size: 12.5px;
	font-weight: 500;
	line-height: 1.35;
	color: #1d4ed8;
	cursor: pointer;
	word-break: break-word;
	text-decoration: none;
}
.entity-related-row-link:hover {
	text-decoration: underline;
}
.entity-related-row-sub {
	font-size: 11.5px;
	line-height: 1.35;
	color: #64748b;
}
.entity-related-open-all-wrap {
	margin-top: 4px;
	padding: 8px 6px 2px 6px;
	border-top: 1px dashed #e2e8f0;
}
.entity-related-open-all {
	font-size: 12px;
	font-weight: 600;
	color: #1d4ed8;
	cursor: pointer;
	text-decoration: none;
}
.entity-related-open-all:hover {
	text-decoration: underline;
}
.entity-header-timeline {
	margin-top: 10px;
	padding-top: 10px;
	border-top: 1px solid #e2e8f0;
}
.entity-activity-feed {
	display: flex;
	flex-direction: column;
	gap: 8px;
}
.entity-activity-item {
	display: flex;
	align-items: flex-start;
	gap: 8px;
	padding-bottom: 8px;
	border-bottom: 1px solid #f1f5f9;
}
.entity-activity-item:last-child {
	border-bottom: none;
	padding-bottom: 0;
}
.entity-activity-icon {
	margin-top: 2px;
	font-size: 12px;
	color: #475569;
	flex: 0 0 auto;
}
.entity-activity-content {
	display: flex;
	flex-direction: column;
	gap: 2px;
	min-width: 0;
	flex: 1 1 auto;
}
.entity-activity-text {
	font-size: 12px;
	line-height: 1.35;
	color: #1e293b;
	word-break: break-word;
}
.entity-activity-link {
	font-size: 12px;
	line-height: 1.35;
	color: #1d4ed8;
	cursor: pointer;
	word-break: break-word;
	text-decoration: none;
}
.entity-activity-link:hover {
	text-decoration: underline;
}
.entity-activity-meta {
	font-size: 11px;
	color: #64748b;
}
.entity-empty-state,
.entity-muted-text {
	font-size: 12px;
	color: #64748b;
	font-style: italic;
}
.entity-skeleton-line {
	height: 12px;
	border-radius: 4px;
	background: linear-gradient(90deg, #f1f5f9 25%, #e2e8f0 50%, #f1f5f9 75%);
	background-size: 200% 100%;
	animation: entity-skeleton-shimmer 1.4s ease-in-out infinite;
	margin: 6px 0;
}
@keyframes entity-skeleton-shimmer {
	0% { background-position: 200% 0; }
	100% { background-position: -200% 0; }
}
@media (prefers-reduced-motion: reduce) {
	.entity-skeleton-line {
		animation: none;
		background: #e2e8f0;
	}
}
