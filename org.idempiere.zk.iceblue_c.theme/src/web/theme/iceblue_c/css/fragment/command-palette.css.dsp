<%@ taglib uri="http://www.zkoss.org/dsp/web/core" prefix="c" %>

<%-- Unified Command Palette compact header trigger button --%>
.command-palette-trigger {
	display: inline-flex;
	align-items: center;
	justify-content: center;
	gap: 5px;
	height: 26px;
	padding: 0 7px;
	margin-left: 4px;
	border: 1px solid var(--zk-desktop-header-border-color, #cbd5e1);
	border-radius: 5px;
	background-color: var(--zk-desktop-column-background-color, #f8fafc);
	color: var(--zk-adwindow-breadcrumb-summary-color, #475569);
	cursor: pointer;
	user-select: none;
	box-sizing: border-box;
	flex-shrink: 0;
	transition: border-color 0.15s ease, background-color 0.15s ease;
}
.command-palette-trigger:hover {
	background-color: var(--zk-desktop-header-hover-background-color, #f1f5f9);
	border-color: var(--zk-color-primary, #0093F9);
}
.command-palette-trigger:focus-visible {
	outline: 2px solid var(--zk-color-primary, #0093F9);
	outline-offset: 2px;
}
.command-palette-trigger-icon {
	font-size: 13px;
	color: #475569;
	flex-shrink: 0;
}
.command-palette-trigger-kbd {
	display: inline-flex;
	align-items: center;
	padding: 0 4px;
	border: 1px solid #cbd5e1;
	border-radius: 3px;
	background-color: #ffffff;
	color: #475569;
	font-size: 10px;
	font-weight: 500;
	line-height: 15px;
	flex-shrink: 0;
}
@media screen and (max-width: 767px) {
	.command-palette-trigger-kbd {
		display: none;
	}
}

<%-- Centered modal backdrop and dialog --%>
.command-palette-backdrop {
	position: fixed;
	inset: 0;
	z-index: 9999;
	background-color: rgba(15, 23, 42, 0.35);
	display: flex;
	align-items: flex-start;
	justify-content: center;
	padding-top: 10vh;
}
.command-palette-dialog {
	width: 100%;
	max-width: 660px;
	max-height: 76vh;
	margin: 0 12px;
	display: flex;
	flex-direction: column;
	background-color: #ffffff;
	border: 1px solid var(--zk-desktop-header-border-color, #e2e8f0);
	border-radius: 10px;
	box-shadow: 0 20px 50px rgba(15, 23, 42, 0.22);
	overflow: hidden;
}

<%-- Input header row --%>
.command-palette-input-row {
	display: flex;
	align-items: center;
	gap: 8px;
	padding: 12px 14px;
	border-bottom: 1px solid #e2e8f0;
}
.command-palette-search-icon {
	font-size: 16px;
	color: #64748b;
	flex-shrink: 0;
}
.command-palette-input.z-textbox {
	border: none !important;
	box-shadow: none !important;
	outline: none !important;
	background: transparent;
	font-size: 15px;
	line-height: 24px;
	color: var(--zk-body-text-color, #0f172a);
	padding: 2px 0;
}
.command-palette-input.z-textbox:focus {
	border: none !important;
	box-shadow: none !important;
}
.command-palette-spinner {
	font-size: 14px;
	color: var(--zk-color-primary, #0093F9);
}
.command-palette-clear-btn.z-toolbarbutton {
	padding: 2px 6px;
	color: #64748b;
	border: none;
}

<%-- Scope pills --%>
.command-palette-scope-bar {
	display: flex;
	align-items: center;
	flex-wrap: wrap;
	gap: 6px;
	padding: 8px 14px;
	background-color: #f8fafc;
	border-bottom: 1px solid #e2e8f0;
}
.command-palette-scope-pill.z-button {
	padding: 3px 10px;
	min-height: 24px;
	font-size: 11px;
	font-weight: 500;
	border-radius: 999px;
	border: 1px solid #cbd5e1;
	background-color: #ffffff;
	color: #334155;
	box-shadow: none;
	text-shadow: none;
}
.command-palette-scope-pill.z-button:hover {
	border-color: var(--zk-color-primary, #0093F9);
	color: #0f172a;
}
.command-palette-scope-pill.z-button.active {
	background-color: var(--zk-color-primary, #0093F9);
	border-color: var(--zk-color-primary, #0093F9);
	color: #ffffff;
}
.command-palette-scope-pill.z-button:focus-visible {
	outline: 2px solid var(--zk-color-primary, #0093F9);
	outline-offset: 1px;
}

<%-- Grouped result list --%>
.command-palette-results {
	flex: 1;
	overflow-y: auto;
	padding: 6px 0;
	scroll-padding-top: 34px;
	scroll-padding-bottom: 6px;
	min-height: 120px;
	max-height: 54vh;
}
.command-palette-group-header {
	padding: 8px 14px 4px 14px;
	font-size: 11px;
	font-weight: 600;
	letter-spacing: 0.03em;
	text-transform: uppercase;
	color: #475569;
	background-color: #ffffff;
	position: sticky;
	top: 0;
	z-index: 1;
}
.command-palette-more-row {
	padding: 6px 14px;
}
.command-palette-more-row .command-palette-item-icon,
.command-palette-more-row .command-palette-item-title {
	color: #64748b;
	font-size: 12px;
	font-weight: 400;
}
.command-palette-more-row:hover .command-palette-item-icon,
.command-palette-more-row:hover .command-palette-item-title,
.command-palette-more-row.active .command-palette-item-icon,
.command-palette-more-row.active .command-palette-item-title {
	color: #0369a1;
}
.command-palette-item {
	padding: 8px 14px;
	cursor: pointer;
	border-left: 3px solid transparent;
	transition: background-color 0.1s ease;
}
.command-palette-item:hover,
.command-palette-item.active {
	background-color: var(--zk-appmenu-link-hover-background-color, #e0f2ff);
	border-left-color: var(--zk-color-primary, #0093F9);
}
.command-palette-item-main {
	display: flex;
	align-items: center;
	gap: 10px;
}
.command-palette-item-icon {
	width: 18px;
	text-align: center;
	font-size: 14px;
	color: #475569;
	flex-shrink: 0;
}
.command-palette-item.active .command-palette-item-icon {
	color: #0369a1;
}
.command-palette-item-img {
	width: 16px;
	height: 16px;
	flex-shrink: 0;
}
.command-palette-item-text {
	flex: 1;
	min-width: 0;
	display: flex;
	flex-direction: column;
	gap: 1px;
}
.command-palette-item-title {
	font-size: 13px;
	font-weight: 500;
	color: var(--zk-body-text-color, #0f172a);
	white-space: nowrap;
	overflow: hidden;
	text-overflow: ellipsis;
}
.command-palette-item-title .highlight {
	background-color: var(--zk-appmenu-highlight-background-color, #fef08a);
	color: #0f172a;
	font-weight: 600;
	border-radius: 2px;
}
.command-palette-item-subtitle.z-label {
	font-size: 11px;
	color: #64748b;
	white-space: nowrap;
	overflow: hidden;
	text-overflow: ellipsis;
}
.command-palette-item-actions {
	display: inline-flex;
	align-items: center;
	gap: 6px;
	flex-shrink: 0;
}
.command-palette-item-badge.z-label {
	padding: 1px 7px;
	border-radius: 999px;
	background-color: #f1f5f9;
	color: #334155;
	font-size: 10px;
	font-weight: 600;
	border: 1px solid #e2e8f0;
}
.command-palette-item.active .command-palette-item-badge.z-label {
	background-color: #ffffff;
	border-color: #bae6fd;
}
.command-palette-item-kbd {
	padding: 1px 5px;
	border-radius: 3px;
	border: 1px solid #cbd5e1;
	background-color: #ffffff;
	color: #475569;
	font-size: 10px;
}
.command-palette-inline-btn.z-toolbarbutton {
	padding: 2px 5px;
	border: none;
	color: #475569;
	opacity: 0.7;
}
.command-palette-item:hover .command-palette-inline-btn.z-toolbarbutton,
.command-palette-item.active .command-palette-inline-btn.z-toolbarbutton,
.command-palette-inline-btn.z-toolbarbutton:focus-visible {
	opacity: 1;
}
.command-palette-star-btn .z-icon-star {
	color: #d97706;
}
.command-palette-item-preview {
	margin-top: 4px;
	margin-left: 28px;
	padding: 6px 8px;
	font-size: 11px;
	border-radius: 4px;
	background-color: #f8fafc;
	border: 1px solid #e2e8f0;
}
.command-palette-answer-card {
	background-color: #f0f9ff;
	border-left-color: var(--zk-color-primary, #0093F9);
}
.command-palette-answer-body.z-label {
	display: block;
	margin-top: 4px;
	margin-left: 28px;
	font-size: 12px;
	color: #1e293b;
	white-space: pre-wrap;
}

<%-- Empty state --%>
.command-palette-empty {
	display: flex;
	flex-direction: column;
	align-items: center;
	justify-content: center;
	gap: 10px;
	padding: 32px 16px;
	color: #64748b;
	font-size: 13px;
}
.command-palette-ask-ai-btn.z-button {
	background-color: var(--zk-color-primary, #0093F9);
	color: #ffffff;
	border: none;
	border-radius: 6px;
	padding: 6px 14px;
	font-size: 12px;
}

<%-- Footer & screen-reader live region --%>
.command-palette-footer {
	padding: 7px 14px;
	border-top: 1px solid #e2e8f0;
	background-color: #f8fafc;
	display: flex;
	align-items: center;
	justify-content: space-between;
}
.command-palette-footer-hints.z-label {
	font-size: 11px;
	color: #475569;
}
.command-palette-sr-only {
	position: absolute;
	width: 1px;
	height: 1px;
	padding: 0;
	margin: -1px;
	overflow: hidden;
	clip: rect(0, 0, 0, 0);
	white-space: nowrap;
	border: 0;
}

@media screen and (max-width: 649px) {
	.command-palette-backdrop {
		padding-top: 0;
	}
	.command-palette-dialog {
		max-width: 100%;
		max-height: 92vh;
		margin: 0;
		border-radius: 0 0 10px 10px;
	}
	.command-palette-footer-hints.z-label {
		font-size: 10px;
	}
}

@media (prefers-reduced-motion: reduce) {
	.command-palette-trigger,
	.command-palette-item {
		transition: none;
	}
}
