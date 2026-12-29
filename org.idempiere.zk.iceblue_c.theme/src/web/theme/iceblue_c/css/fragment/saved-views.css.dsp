/* Unified Saved Views */
.adtab-saved-views-shell {
	width: 100%;
	height: 100%;
}

.saved-views-header {
	background: var(--zk-desktop-header-background-color, #ffffff);
	border-bottom: 1px solid var(--zk-desktop-header-border-color, #e2e8f0);
	flex-shrink: 0;
}

.info-saved-views-container {
	width: 100%;
	height: 100%;
}

.info-saved-views-header {
	width: 100%;
	max-height: 45vh;
	overflow-y: auto;
	border-top: 1px solid var(--zk-desktop-header-border-color, #e2e8f0);
}

.info-saved-views-body {
	width: 100%;
	height: 100%;
	position: relative;
	overflow: hidden;
}

.saved-view-renderer-host {
	height: 100%;
	overflow: auto;
	width: 100%;
}

.info-saved-views-body .saved-view-table-root,
.info-saved-views-body .grouped-table-container {
	width: 100%;
	height: 100%;
}

.saved-views-header.is-open {
	animation: savedViewSlideDown 0.16s ease-out;
}

@keyframes savedViewSlideDown {
	from {
		opacity: 0;
		transform: translateY(-6px);
	}
	to {
		opacity: 1;
		transform: translateY(0);
	}
}

.saved-view-close-btn.z-button {
	min-height: 26px;
	padding: 2px 7px;
	border: none;
	box-shadow: none;
	background: transparent;
	color: #64748b;
	border-radius: 4px;
}

.saved-view-close-btn.z-button [class*="z-icon-"] {
	color: #64748b;
}

.saved-view-close-btn.z-button:hover {
	background: #f1f5f9;
	color: #0f172a;
}

.saved-view-bar {
	padding: 5px 12px;
}

.saved-view-bar-inner {
	display: flex;
	align-items: center;
	width: 100%;
	min-width: 0;
	gap: 8px;
}

.saved-view-bar-inner > .saved-view-action-btn,
.saved-view-bar-inner > .saved-view-close-btn,
.saved-view-bar-inner > .layout-switcher {
	flex-shrink: 0;
}

.saved-view-inline-slot {
	display: flex;
	align-items: center;
	flex: 1 1 auto;
	min-width: 0;
}

.inline-filter-bar-inline {
	width: 100%;
	min-width: 0;
}

.saved-view-pills {
	display: flex;
	flex-wrap: nowrap;
	align-items: center;
	gap: 4px;
	flex-shrink: 0;
}

.saved-view-selector {
	border-color: var(--zk-desktop-header-border-color, #cbd5e1);
	background: #f8fafc;
}

.saved-view-selector-caret {
	font-size: 10px;
	opacity: 0.7;
	margin-left: 2px;
}

.saved-view-pill {
	display: inline-flex;
	align-items: center;
	gap: 5px;
	padding: 4px 10px;
	border-radius: 999px;
	font-size: 12px;
	cursor: pointer;
	white-space: nowrap;
	border: 1px solid transparent;
	color: var(--zk-body-text-color, #334155);
	background: transparent;
	transition: background-color 0.15s ease, border-color 0.15s ease;
}

.saved-view-pill:hover {
	background: var(--zk-desktop-header-hover-background-color, #f1f5f9);
}

.saved-view-pill.active {
	background: #e0f2fe;
	border-color: var(--zk-color-primary, #0093F9);
	color: #0369a1;
	font-weight: 600;
}

.saved-view-pill-icon,
.saved-view-scope-icon {
	font-size: 11px;
	opacity: 0.75;
}

.saved-view-dirty-dot {
	width: 6px;
	height: 6px;
	border-radius: 50%;
	background: #f59e0b;
	display: inline-block;
}

.layout-switcher {
	display: inline-flex;
	background: #f1f5f9;
	border-radius: 6px;
	padding: 2px;
}

.layout-switcher-btn.z-button {
	min-height: 26px;
	padding: 2px 8px;
	border: none;
	background: transparent;
	color: #475569;
	border-radius: 4px;
	box-shadow: none;
}

.layout-switcher-btn.z-button [class*="z-icon-"] {
	color: #475569;
}

.layout-switcher-btn.z-button:hover {
	background: #e2e8f0;
	color: #1e293b;
}

.layout-switcher-btn.z-button.active {
	background: #ffffff;
	color: var(--zk-color-primary, #0093F9);
	box-shadow: 0 1px 2px rgba(0, 0, 0, 0.08);
}

.layout-switcher-btn.z-button.active [class*="z-icon-"] {
	color: var(--zk-color-primary, #0093F9);
}

.saved-view-action-btn.z-button {
	min-height: 28px;
	padding: 3px 10px;
	border-radius: 6px;
	border: 1px solid var(--zk-desktop-header-border-color, #cbd5e1);
	background: #ffffff;
	color: var(--zk-body-text-color, #334155);
	font-size: 12px;
}

.saved-view-action-btn.z-button [class*="z-icon-"] {
	color: #475569;
}

.saved-view-action-btn.z-button:hover {
	background: #f1f5f9;
	color: #0f172a;
}

.saved-view-save-btn.z-button.is-dirty {
	border-color: var(--zk-color-primary, #0093F9);
	color: var(--zk-color-primary, #0093F9);
	font-weight: 600;
}

.saved-view-save-btn.z-button.is-dirty [class*="z-icon-"] {
	color: var(--zk-color-primary, #0093F9);
}

.saved-view-primary-btn.z-button {
	background: var(--zk-color-primary, #0093F9);
	border-color: var(--zk-color-primary, #0093F9);
	color: #ffffff;
}

.saved-view-primary-btn.z-button [class*="z-icon-"] {
	color: #ffffff;
}

.saved-view-danger-btn.z-button {
	color: #dc2626;
	border: 1px solid #fecaca;
	background: #fef2f2;
}

.saved-view-danger-btn.z-button [class*="z-icon-"] {
	color: #dc2626;
}

.saved-view-danger-btn.z-button:hover {
	background: #fee2e2;
	border-color: #f87171;
}

/* Inline Filter Bar */
.inline-filter-bar {
	display: flex;
	padding: 0;
	gap: 6px;
	align-items: center;
	flex-wrap: nowrap;
	width: 100%;
	min-width: 0;
}

.inline-filter-actions {
	display: inline-flex;
	align-items: center;
	gap: 6px;
	flex-shrink: 0;
}

.quick-search-wrap {
	position: relative;
	display: inline-flex;
	align-items: center;
	width: 220px;
}

.quick-search-icon {
	position: absolute;
	left: 8px;
	font-size: 12px;
	color: #64748b;
	pointer-events: none;
}

.quick-search-input.z-textbox {
	width: 100%;
	padding-left: 26px;
	border-radius: 6px;
	border: 1px solid #cbd5e1;
	height: 28px;
	font-size: 12px;
}

.filter-chips-container {
	display: flex;
	flex: 1 1 auto;
	flex-wrap: wrap;
	align-items: center;
	gap: 6px;
	min-width: 0;
}

.filter-chip {
	display: inline-flex;
	align-items: center;
	gap: 6px;
	padding: 3px 9px;
	border-radius: 999px;
	font-size: 12px;
	max-width: 280px;
	background: #f1f5f9;
	border: 1px solid #cbd5e1;
	color: #1e293b;
}

.filter-chip-advanced {
	background: #ede9fe;
	border-color: #c4b5fd;
	color: #5b21b6;
}

.filter-chip-group {
	background: #e0f2fe;
	border-color: #7dd3fc;
	color: #0369a1;
}

.filter-chip-label {
	cursor: pointer;
	overflow: hidden;
	text-overflow: ellipsis;
	white-space: nowrap;
	min-width: 0;
}

.filter-chip-remove {
	cursor: pointer;
	font-size: 11px;
	opacity: 0.65;
}

.filter-chip-remove:hover {
	opacity: 1;
	color: #dc2626;
}

.filter-bar-btn.z-button {
	min-height: 28px;
	padding: 3px 9px;
	border-radius: 6px;
	font-size: 12px;
	border: 1px dashed #cbd5e1;
	background: transparent;
	color: #334155;
}

.filter-bar-btn.z-button [class*="z-icon-"] {
	color: #475569;
}

.filter-bar-btn.z-button:hover {
	background: #f1f5f9;
	color: #0f172a;
}

.filter-bar-btn.z-button:focus,
.filter-bar-btn.z-button:focus-visible {
	outline: 2px solid var(--zk-color-primary, #0093F9);
	outline-offset: 1px;
	border-style: solid;
	border-color: var(--zk-color-primary, #0093F9);
}

.filter-bar-btn.z-button.active {
	border-style: solid;
	border-color: var(--zk-color-primary, #0093F9);
	background: #e0f2fe;
	color: #0369a1;
}

.filter-bar-btn.z-button.active [class*="z-icon-"] {
	color: #0369a1;
}

/* High Volume Banner */
.high-volume-banner {
	margin: 4px 12px 8px 12px;
	padding: 8px 12px;
	border-radius: 6px;
	background: #eff6ff;
	border: 1px solid #bfdbfe;
	color: #1e40af;
	font-size: 12px;
}

/* Popovers */
.saved-view-popover-content {
	padding: 12px;
	min-width: 260px;
	max-width: 360px;
}

.saved-view-settings-label {
	font-weight: 600;
	font-size: 12px;
	color: #334155;
}

.saved-view-select {
	width: 100%;
	height: 28px;
	padding: 2px 6px;
	border: 1px solid #cbd5e1;
	border-radius: 6px;
	background: #ffffff;
	color: #1e293b;
	font-size: 12px;
}

.filter-chip-checklist {
	max-height: 220px;
	overflow-y: auto;
	padding: 4px 0;
}

.filter-date-presets {
	display: flex;
	flex-wrap: wrap;
	gap: 4px;
}

.filter-preset-btn.z-button {
	font-size: 11px;
	padding: 3px 8px;
	border-radius: 999px;
	border: 1px solid #cbd5e1;
	background: #f8fafc;
	color: #334155;
}

.filter-preset-btn.z-button.active {
	background: #e0f2fe;
	border-color: var(--zk-color-primary, #0093F9);
	color: #0369a1;
}

.field-picker-list {
	max-height: 260px;
	overflow-y: auto;
}

.field-picker-item.z-button {
	display: flex;
	justify-content: flex-start;
	text-align: left;
	border: none;
	box-shadow: none;
	background: transparent;
	color: var(--zk-body-text-color, #1e293b);
	padding: 5px 8px;
	border-radius: 4px;
	font-size: 12px;
}

.field-picker-item.z-button:hover {
	background: #f1f5f9;
	color: #0f172a;
}

.field-picker-item.z-button.is-active {
	background: #e0f2fe;
	color: #0369a1;
	font-weight: 600;
}

.field-picker-item.z-button:focus-visible {
	outline: 2px solid var(--zk-color-primary, #0093F9);
	outline-offset: -2px;
}

/* Advanced Query Builder */
.advanced-query-builder {
	padding: 10px 12px;
	background: #f8fafc;
	border-top: 1px solid #e2e8f0;
}

.query-group-box {
	border: 1px solid #cbd5e1;
	border-radius: 6px;
	padding: 8px;
	background: #ffffff;
}

.query-group-box.nested {
	margin-left: 20px;
	background: #f8fafc;
	border-left: 3px solid var(--zk-color-primary, #0093F9);
}

.query-group-header {
	margin-bottom: 6px;
}

.aqb-footer {
	margin-top: 8px;
	padding-top: 8px;
	border-top: 1px solid #e2e8f0;
}

/* Grouped Table Accordion */
.grouped-table-container {
	overflow-y: auto;
	padding: 8px 12px;
}

.grouped-table-section {
	border: 1px solid #e2e8f0;
	border-radius: 6px;
	margin-bottom: 8px;
	background: #ffffff;
	overflow: hidden;
}

.grouped-table-header {
	padding: 8px 12px;
	background: #f8fafc;
	cursor: pointer;
	gap: 8px;
}

.grouped-table-header:hover {
	background: #f1f5f9;
}

.grouped-table-title {
	font-weight: 600;
	font-size: 13px;
}

.saved-view-badge {
	display: inline-block;
	padding: 1px 8px;
	border-radius: 999px;
	font-size: 11px;
	font-weight: 600;
	background: #e2e8f0;
	color: #334155;
}

.grouped-table-sums {
	margin-left: auto;
	display: inline-flex;
	gap: 12px;
	font-size: 12px;
	color: #475569;
}

.grouped-table-row {
	padding: 6px 12px;
	border-top: 1px solid #f1f5f9;
	gap: 8px;
	cursor: pointer;
}

.grouped-table-row:hover {
	background: #f8fafc;
}

.saved-view-load-more-btn.z-button {
	width: 100%;
	margin-top: 6px;
	font-size: 12px;
	border-radius: 6px;
}

/* Record Detail Drawer */
.record-detail-drawer {
	background: #ffffff;
	height: 100%;
	width: 100%;
	display: flex;
	flex-direction: column;
}

.record-detail-drawer.is-overlay {
	position: fixed;
	top: 0;
	right: 0;
	width: min(92vw, 480px);
	height: 100vh;
	z-index: 1200;
	box-shadow: -4px 0 24px rgba(0, 0, 0, 0.16);
}

.record-detail-drawer-header {
	padding: 8px 12px;
	border-bottom: 1px solid #e2e8f0;
	background: #f8fafc;
	display: flex;
	align-items: center;
	gap: 6px;
}

.record-detail-drawer-header .z-hlayout-inner {
	display: inline-flex;
	align-items: center;
	flex-shrink: 0;
}

.record-detail-drawer-header .z-hlayout-inner:first-child {
	flex: 1 1 auto;
	min-width: 0;
}

.record-detail-drawer-title {
	display: block;
	width: 100%;
	font-weight: 600;
	font-size: 13px;
	overflow: hidden;
	text-overflow: ellipsis;
	white-space: nowrap;
}

.drawer-icon-btn.z-button {
	padding: 3px 7px;
	border: none;
	box-shadow: none;
	background: transparent;
	color: #475569;
}

.drawer-icon-btn.z-button [class*="z-icon-"] {
	color: #475569;
}

.drawer-icon-btn.z-button:hover {
	background: #e2e8f0;
	color: #0f172a;
}

.record-detail-drawer-body {
	overflow: auto;
	padding: 10px 12px;
}

/* Floating Action Bar */
.floating-action-bar {
	display: flex;
	justify-content: center;
	padding: 6px 12px;
	background: #0f172a;
	color: #ffffff;
	border-top: 1px solid #1e293b;
}

.floating-action-count {
	font-weight: 600;
	font-size: 12px;
	color: #ffffff;
}

.floating-action-sep {
	width: 1px;
	height: 16px;
	background: #475569;
	display: inline-block;
}

.floating-action-btn.z-button {
	background: #1e293b;
	border: 1px solid #334155;
	color: #ffffff;
	border-radius: 6px;
	font-size: 12px;
	padding: 3px 10px;
}

.floating-action-danger.z-button {
	color: #fca5a5;
	border-color: #7f1d1d;
}

.floating-action-clear-btn.z-button {
	background: transparent;
	border: none;
	color: #94a3b8;
	font-size: 12px;
}

.saved-view-empty-state {
	padding: 32px;
	text-align: center;
	color: #64748b;
	font-size: 13px;
}

/* Keyboard accessibility focus rings */
.saved-view-pill:focus-visible,
.filter-chip-label:focus-visible,
.filter-chip-remove:focus-visible,
.layout-switcher-btn:focus-visible {
	outline: 2px solid var(--zk-color-primary, #0093F9);
	outline-offset: 2px;
}
