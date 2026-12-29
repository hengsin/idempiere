/* Unified Saved Views */
.adtab-saved-views-shell {
	width: 100%;
	height: 100%;
}

.saved-views-header {
	background: #ffffff;
	border-bottom: 1px solid #d9d9d9;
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
	border-top: 1px solid #d9d9d9;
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
	padding: 2px 7px;
	border: none;
	box-shadow: none;
	background: transparent;
	color: #555;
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
	border-color: #d9d9d9;
	background: #f8f8f8;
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
}

.saved-view-pill.active {
	background: #e0f2ff;
	border-color: #3399ff;
	font-weight: 600;
}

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
	color: #666;
	pointer-events: none;
}

.quick-search-input.z-textbox {
	width: 100%;
	padding-left: 26px;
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
	background: #f2f2f2;
	border: 1px solid #ccc;
}

.filter-chip-label {
	cursor: pointer;
	overflow: hidden;
	text-overflow: ellipsis;
	white-space: nowrap;
	min-width: 0;
}

.filter-chip-advanced {
	background: #efe6ff;
	border-color: #b794f4;
}

.filter-chip-group {
	background: #e0f2ff;
	border-color: #7dd3fc;
	color: #0369a1;
}

.high-volume-banner {
	margin: 4px 12px 8px 12px;
	padding: 8px 12px;
	border-radius: 6px;
	background: #e8f4fd;
	border: 1px solid #90cdf4;
}

.advanced-query-builder {
	padding: 10px 12px;
	background: #f8f8f8;
	border-top: 1px solid #ddd;
}

.query-group-box {
	border: 1px solid #ccc;
	border-radius: 4px;
	padding: 8px;
	background: #fff;
}

.query-group-box.nested {
	margin-left: 20px;
	background: #fafafa;
}

.grouped-table-container {
	overflow-y: auto;
	padding: 8px 12px;
}

.grouped-table-section {
	border: 1px solid #ddd;
	border-radius: 4px;
	margin-bottom: 8px;
	background: #fff;
}

.grouped-table-header {
	padding: 8px 12px;
	background: #f4f8fb;
	cursor: pointer;
	gap: 8px;
}

.record-detail-drawer {
	background: #fff;
	height: 100%;
	width: 100%;
}

.record-detail-drawer-header {
	padding: 8px 12px;
	border-bottom: 1px solid #d9d9d9;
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

.record-detail-drawer-body {
	overflow: auto;
	padding: 10px 12px;
}

.field-picker-item.z-button {
	display: flex;
	justify-content: flex-start;
	text-align: left;
	border: none;
	box-shadow: none;
	background: transparent;
	color: #222;
	padding: 5px 8px;
}

.field-picker-item.z-button:hover {
	background: #f1f5f9;
}

.field-picker-item.z-button.is-active {
	background: #e0f2ff;
	color: #0369a1;
	font-weight: 600;
}

.filter-bar-btn.z-button:focus,
.filter-bar-btn.z-button:focus-visible,
.field-picker-item.z-button:focus-visible {
	outline: 2px solid #3399ff;
	outline-offset: 1px;
}

.floating-action-bar {
	display: flex;
	justify-content: center;
	padding: 6px 12px;
	background: #222;
	color: #fff;
}
