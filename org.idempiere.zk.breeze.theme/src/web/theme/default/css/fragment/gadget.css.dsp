.fav-new-btn {
}

.fav-new-btn img {
	height: 16px;
	width: 16px;
}

.z-panel-head {
	background-image: none; background-color: #FFFFFF;
}

.dashboard-widget.z-panel {
	display: flex; 
	flex-direction: column; 
	justify-content: stretch;
}
.dashboard-widget > .z-panel-body {
	flex-grow: 1;
}

.statusline-wrapper {
	height: 100%;
}

.z-panel {
	border-radius: 3px;
	box-shadow: rgba(0, 0, 0, 0.05) 0px 6px 24px 0px, rgba(0, 0, 0, 0.08) 0px 0px 0px 1px;
}

.z-panel-noborder {
	border: none !important;
}

.z-panelchildren {
	border: none;
	height: 100%;
}

.z-panel-head {
	padding-bottom: 1px;
	border: none;
}

.z-panel-head .z-panel-header {
	padding: 0 0 2px 0;
	color: #262626; 
	background: white;
	font-weight: 300;
	font-size: 13px;
}	

.z-caption .z-caption-content {
	padding: 1px 1px 1px 6px;
	color: #262626; 
	font-weight: 500;
	font-size: 13px;
	cursor: move;
}

.dashboard-layout {
	width: 100%;
	height: 100%;
	position: relative;
}

.dashboard-widget {
	margin-top: 1px; 
	margin-left: auto; 
	margin-right: auto;
	position: relative;
	width: 99%;	
	height: 100%;
}

.dashboard-widget-max {
	margin: auto;
	width: auto;	
}

.dashboard-widget.dashboard-widget-max > .z-panel-body > .z-panelchildren {
	overflow: auto;
}

.dashboard-report-iframe {
	min-height:300px; 
	border: 1px solid lightgray; 
	margin:auto;
	width: 99%;
}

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
	font-family: FontAwesome;
	font-size: 20px;
}

.recentitems-box {
	width: 100%;
	margin: auto;
	padding: 1px 0px 1px 0px;
}

.recentitems-box A {
	display: block;
	padding: 1px 0px;
}

.recentitems-box .z-toolbar-start {
	float: right;
}
.recentitems-box A.trash-toolbarbutton {
	display: inline-block;
}
.recentitems-box .z-toolbar .z-toolbar-content {
	display: inline-flex;
	align-items: center;
}

.dashboard-report-toolbar .z-toolbar-content {
	display: block;
}

.dashboard-report-toolbar .rowcount-label {
	float: right;
	padding: 5px;
}

.recentitems-box .trash-toolbarbutton .z-toolbarbutton-content {
	font-size: 16px;
}
.recentitems-box .trash-font-icon {
	font-family: FontAwesome;
	font-size: 20px;
}
	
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
	padding: 0px 14px;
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

.recentitems-box .z-toolbar, .favourites-box .z-toolbar {
	margin-top: 1px;
	margin-bottom: 1px;
}

<%-- performance indicator --%>
.performance-indicator {
	margin: 0px; 
	position: relative; 
}
.performance-indicator img {
	display: block; 
	margin: 0px;
	padding:0px;
}
.window-view-pi .performance-indicator img {
}
.performance-indicator-box {
	background-color: #eee; 
	border: 1px solid #d8d8d8; 
	border-radius: 5px; 
	cursor: pointer;
}
.performance-indicator-title {
	text-align: center; 
	background-color: #c8c8c8; 
	border: 1px solid #c8c8c8;
	padding-top: 1px; 
	padding-bottom: 1px;
	line-height:12px;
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

.dashboard-widget.dashboard-widget-max .chart-gadget {
	height: 100% !important; 
}

.statusline-gadget {
	display: flex;
	flex-direction: column;
 	justify-content: center;
 	align-items: center;
 	height: 100%;
	padding: 10px 0px;
}

.help-content
{
	padding: 2px;
	font-size: 12px;
	font-weight: normal;
}
.mobile .help-content
{
	font-size: 14px;
}

.fav-new-btn.z-toolbarbutton [class^="z-icon-"] {
	font-size: smaller;
	color: #333;
	padding-left: 4px;
	padding-right: 4px;
}

<%-- User Favorite Dashboard Panel Start --%>
.fav-tree-panel {
  border-radius: 0px;
  border: 1px solid #d8d8d8 !important;
}

.fav-toolbar {
}

.fav-toolbar-div {
  position: relative;
  width: 100%;
}

.fav-tree-btn {
  margin-left: 5px !important;
  padding: 3px 15px;
  border: 1px solid #6d6d6d;
}

.fav-folder-textbox {
  width: 100%;
}
.fav-summary-folder .z-treecell-content {
  font-weight: bold;
}

.fav-expand-mode {
  transform: rotate(180deg);
}

.fav-mobile-ctx-menu {
  margin: 0px 5px;
  padding: 0px 5px;
  vertical-align: middle;
}
<%-- User Favorite Dashboard Panel End --%>

.z-anchorchildren .z-hlayout {
	white-space: normal;
}

.desktop-home-tabpanel .z-hlayout-inner {
	padding: 5px !important;
}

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
	background: black;
	color: white;
	border-radius: 5px;
	padding: 4px 7px;
    position: fixed;
    z-index: 1800;
    max-width: 300px;
}

.fill-mandatory-process-para-wrapper {
	padding: 11px;
	display: flex;
	flex-direction: column;
	max-width: 500px;
}

.fill-mandatory-process-para-text {
    background: #C62223;
    color: white;
    padding: 10px;
    border-radius: 5px;
    opacity: 90%;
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
	box-shadow: -4px 0 16px rgba(15, 23, 42, 0.22);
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
	border: 1px solid #d4d4d4;
	border-radius: 4px;
	padding: 12px 14px;
	box-sizing: border-box;
}
.entity-summary-card-header {
	display: flex;
	align-items: center;
	gap: 8px;
	margin-bottom: 10px;
	font-weight: bold;
	font-size: 13px;
	color: #1f2937;
}
.entity-card-icon {
	color: #4b5563;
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
	font-weight: bold;
	font-size: 13.5px;
	line-height: 1.35;
	color: #111827;
	word-break: break-word;
}
.entity-header-subtitle {
	font-size: 12px;
	color: #4b5563;
}
.entity-icon-btn {
	flex: 0 0 auto;
	padding: 2px 4px;
	color: #4b5563;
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
	font-weight: bold;
	line-height: 1.4;
}
.entity-badge-co {
	background-color: #dcfce7;
	color: #166534;
}
.entity-badge-dr {
	background-color: #f3f4f6;
	color: #374151;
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
	background-color: #e5e7eb;
	color: #1f2937;
}
.entity-quickinfo-widget {
	background: #f9fafb;
	border: 1px solid #d4d4d4;
	border-radius: 4px;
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
	border: 1px solid #d1d5db;
	border-radius: 4px;
	overflow: hidden;
	background: #ffffff;
}
.entity-related-item-open {
	border-color: #9ca3af;
}
.entity-related-header {
	display: flex;
	align-items: center;
	gap: 8px;
	padding: 9px 12px;
	cursor: pointer;
	background: #f3f4f6;
	font-size: 12.5px;
	line-height: 1.4;
	color: #1f2937;
}
.entity-related-header:hover {
	background: #e5eefc;
}
.entity-related-chevron {
	font-size: 10px;
	color: #4b5563;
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
	background: #d1d5db;
	color: #111827;
	font-size: 11px;
	font-weight: bold;
	padding: 2px 8px;
	border-radius: 999px;
}
.entity-related-rows {
	border-top: 1px solid #d1d5db;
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
	border-bottom: 1px solid #e5e7eb;
	border-radius: 3px;
}
.entity-related-row:hover {
	background: #f9fafb;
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
	color: #4b5563;
}
.entity-related-open-all-wrap {
	margin-top: 4px;
	padding: 8px 6px 2px 6px;
	border-top: 1px dashed #d1d5db;
}
.entity-related-open-all {
	font-size: 12px;
	font-weight: bold;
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
	border-top: 1px solid #d1d5db;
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
	border-bottom: 1px solid #e5e7eb;
}
.entity-activity-item:last-child {
	border-bottom: none;
	padding-bottom: 0;
}
.entity-activity-icon {
	margin-top: 2px;
	font-size: 12px;
	color: #4b5563;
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
	color: #1f2937;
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
	color: #4b5563;
}
.entity-empty-state,
.entity-muted-text {
	font-size: 12px;
	color: #4b5563;
	font-style: italic;
}
.entity-skeleton-line {
	height: 12px;
	border-radius: 3px;
	background: linear-gradient(90deg, #f3f4f6 25%, #e5e7eb 50%, #f3f4f6 75%);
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
		background: #e5e7eb;
	}
}
