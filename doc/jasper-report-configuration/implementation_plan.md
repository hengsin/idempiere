# Implementation Plan: Jasper Report Field Validation, Help & Guided Process Configuration

> **Note:** Follow-up design & planning reference for this feature branch. Remove `doc/jasper-report-configuration/` before opening the final upstream PR.

## Goal Description

Today, configuring a Jasper Report in the **Report & Process** (`AD_Process`) window is error-prone and tedious:

1. **No validation or user guidance on `AD_Process.JasperReport`:**
   - [`MProcess.beforeSave`](../../org.adempiere.base/src/org/compiere/model/MProcess.java) previously performed no validation on `JasperReport`, `IsReport`, or related fields.
   - The field was rendered as a plain text box with no syntax guidance, placeholder, or picker for the 7 path formats actually supported by [`ReportStarter.getReport`](../../org.adempiere.report.jasper/src/org/adempiere/report/jasper/ReportStarter.java) (`attachment:`, `bundle:`, `resource:`, `file:/`, `http(s)://`, `/abs`, and relative under `REPORT_HOME`, plus `@#LocalHttpAddr@` and `;`-separated multi-report paths).
   - Users only discovered typos, missing attachments, invalid URIs, forgotten `IsReport=Y`, or `.jrxml` compile failures at runtime.
2. **High friction when setting up a new Jasper Report process:**
   - Administrators had to manually create `AD_Process`, save it, open Attachment, upload `.jrxml`/`.jasper` and subreports, retype `attachment:<filename>` into `JasperReport`, save again, manually inspect the `.jrxml` to create every `AD_Process_Para` row (including `1`/`2` range pairs and `AD_Element` references), and then separately create an `AD_Menu` entry and/or link `AD_PrintFormat.JasperProcess_ID`.

This implementation introduces:
- **Syntax validation & safe defaults** in `MProcess.beforeSave` (blocking malformed syntax while keeping resource existence checks non-blocking so records can be saved before attaching/deploying).
- **A custom ZK field editor** (`WJasperReportEditor`) bound via `IEditorFactory` (preserving `AD_Reference_ID = String` for full backward compatibility) with a helper dialog (`WJasperReportDialog`) offering source-type pickers, direct attachment upload, multi-report (`;`) support, inline syntax help, cross-field warnings, and on-demand test-resolve/compile.
- **A guided 5-step Wizard (`WJasperReportWizard`)** accessible both from the Menu (`AD_Form`) and from a Toolbar action on the *Report & Process* window, plus a standalone **Sync Jasper Parameters** action and `SvrProcess` — automating upload, `.jrxml`/`.jasper` compilation verification, `AD_Process_Para` extraction/sync, optional `AD_Menu` placement, and optional System `AD_PrintFormat` creation or linking.

---

## Architecture Overview

To keep OSGi bundle boundaries clean and avoid circular dependencies (`org.adempiere.base` does not depend on `org.adempiere.report.jasper`, while `org.adempiere.ui.zk` already requires both `org.adempiere.base` and `org.adempiere.report.jasper`):

```mermaid
flowchart TD
    subgraph BASE["org.adempiere.base"]
        V["JasperReportPathValidator\n(pure syntax validation)"]
        MP["MProcess.beforeSave\n(validates syntax, sets IsReport=Y)"]
        MP --> V
    end

    subgraph JASPER["org.adempiere.report.jasper"]
        RS["ReportStarter\n(shared REPORT_HOME & built-in param constants)"]
        JH["JasperReportHelper\n(resolve, compile test, list bundle/attachment/REPORT_HOME,\nextract JRParameters, sync AD_Process_Para)"]
        SP["SyncJasperParameters\n(SvrProcess for headless sync)"]
        PF["ProcessFactory\n(registers SyncJasperParameters)"]
        JH --> RS
        JH --> V
        SP --> JH
        PF --> SP
    end

    subgraph ZK["org.adempiere.ui.zk"]
        EF["JasperReportEditorFactory\n(IEditorFactory for AD_Process.JasperReport)"]
        ED["WJasperReportEditor\n(EditorBox + status + helper button)"]
        DLG["WJasperReportDialog\n(multi-report picker, upload, help, test)"]
        PP["WJasperReportParamPanel\n(reusable editable parameter preview grid)"]
        WIZ["WJasperReportWizard\n(5-step ADForm wizard)"]
        ACT1["ConfigureJasperReportAction\n(IAction toolbar button)"]
        ACT2["SyncJasperParametersAction\n(IAction toolbar button)"]

        EF --> ED
        ED --> DLG
        ED --> V
        DLG --> JH
        WIZ --> JH
        WIZ --> PP
        ACT1 --> WIZ
        ACT2 --> PP
        ACT2 --> JH
    end
```

---

## Design Decisions Settled

1. **Validation Policy**:
   - `MProcess.beforeSave` validates path syntax & `.jrxml`/`.jasper` extension on new/changed values and auto-enables `IsReport=Y`.
   - Resource existence and `.jrxml` compilation are checked on demand in the UI (non-blocking on save, so users can save before uploading/deploying).
   - Custom `Classname` values remain allowed for pre-report Java logic; redundant `ReportStarter` and conflicting `AD_PrintFormat_ID`/`AD_ReportView_ID` produce non-blocking UI warnings.
2. **Editor Binding**:
   - Bound via OSGi `IEditorFactory` (`JasperReportEditorFactory`, `service.ranking=1`) matching `AD_Process.JasperReport`, keeping `AD_Column.AD_Reference_ID = String` for full backward compatibility with 2Packs, REST, and plugins.
3. **Multi-Report & Pickers**:
   - `WJasperReportDialog` supports single and semicolon-separated batch reports, Attachment browse + multi-file upload, OSGi Bundle/Resource auto-discovery, and `REPORT_HOME`-bounded relative file listing (no arbitrary server filesystem browser for `file:/` or `/abs`, and HTTP reachability only runs on explicit **Test** click with a 5s timeout).
   - `WJasperReportWizard` handles a primary report + staged subreports/resources, Process metadata, interactive `WJasperReportParamPanel` parameter preview, optional `AD_Menu` + parent summary folder placement, and optional System `AD_PrintFormat` link or creation (`AD_Client_ID = 0`).
4. **Application Dictionary Changes**:
   - See [pending_db_changes.md](./pending_db_changes.md) for the full Centralized ID AD specification.

---

## Collateral Impact Analysis

| Affected Area | Impact & Mitigation |
|---|---|
| [`MProcessTest.java`](../../org.idempiere.test/src/org/idempiere/test/base/MProcessTest.java) | Lines 175 & 505 previously used `"SourceJasper"` without extension; updated to `"SourceJasper.jrxml"`. |
| [`PrintWithinProcess.java`](../../org.idempiere.test/src/org/idempiere/test/jasper/PrintWithinProcess.java) | Uses `file://...AR_Invoice.jrxml`, `bundle:org.idempiere.test:/AR_Invoice_Bundle.jrxml`, `resource:org.idempiere.test:org/idempiere/test/jasper/AR_Invoice.jrxml`, and `attachment:...` — all valid under `JasperReportPathValidator`. |
| **2Pack / PackIn / REST API** | `AD_Process.JasperReport` remains `String`; `beforeSave` validates syntax only and never blocks on missing attachments/files. |
| **Processes with custom pre-report `Classname`** | Allowed without restriction; `ServerProcessCtl` continues to run the Java class before `ReportStarter`. |
| **PostgreSQL & Oracle** | All DB queries use `M*` models, `Query`, and `DB.*` helpers with bind parameters (`?`). |
| **Security** | Server file listing is bounded strictly inside `REPORT_HOME` via canonical path checks; `..` traversal is rejected; HTTP test checks are explicit-click only with 5s timeout; Wizard `AD_Form` and `SyncJasperParameters` `AD_Process` are System-only (`AccessLevel = 4`). |

---

## Verification Plan

### Automated Tests
```bash
./mvnw clean verify -DskipTests=false -Dtest=JasperReportPathValidatorTest,MProcessTest,JasperReportHelperTest,PrintWithinProcess
```

### Manual Verification (ZK Web Client as System Administrator)
1. **Report & Process (`AD_Process`) — Validation & Help**: verify updated Description/Help/Placeholder, invalid syntax inline border + save block, valid `attachment:sample.jrxml` save auto-enabling `IsReport=Y`.
2. **Custom Editor & Helper Dialog**: test Attachment upload + Test & Compile, OSGi Bundle auto-discovery (`org.idempiere.test`), semicolon batch add/remove/reorder, and non-blocking cross-field warnings.
3. **Sync Jasper Parameters Toolbar Action**: verify built-in param filtering, `Param1`/`Param2` range-pair merging, `AD_Element` lookup, and non-destructive re-sync.
4. **Jasper Report Configuration Wizard**: run from both Menu (`AD_Form`) and *Report & Process* toolbar; verify atomic save of `AD_Process`, `MAttachment`, `AD_Process_Para`, optional `AD_Menu` + `AD_TreeNodeMM`, and optional System `AD_PrintFormat`.
