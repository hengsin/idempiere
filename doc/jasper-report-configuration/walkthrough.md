# Walkthrough: Jasper Report Field Validation, Help & Guided Configuration

> **Note:** Follow-up summary for branch `jasper-report-configuration`. See [implementation_plan.md](./implementation_plan.md) for the design and [pending_db_changes.md](./pending_db_changes.md) for the Application Dictionary (Centralized ID) checklist. Remove `doc/jasper-report-configuration/` before opening the final upstream PR.

---

## Summary of Changes

### 1. `org.adempiere.base` — Syntax Validation & `MProcess` Save Rules
- **[NEW] [`JasperReportPathValidator.java`](../../org.adempiere.base/src/org/compiere/util/JasperReportPathValidator.java)**
  - Pure-Java syntax validator, best-effort parser, and canonical serializer supporting all 7 `ReportStarter` source formats (`attachment:`, `bundle:`, `resource:`, `file:/`, `http(s)://` with `@#LocalHttpAddr@`, `/abs`, and `REPORT_HOME` relative paths), semicolon-separated batch paths, `.jrxml`/`.jasper` extension checks, path-traversal checks, and unknown-scheme rejection.
  - Resolves localized error text via `AD_Message` keys with English fallbacks when keys are not yet in the database.
- **[MODIFY] [`MProcess.java`](../../org.adempiere.base/src/org/compiere/model/MProcess.java)**
  - Trims `JasperReport`, validates syntax on new/changed values in `beforeSave` (blocking malformed syntax while keeping resource existence checks non-blocking), and automatically sets `IsReport = true` when `JasperReport` is populated.

### 2. `org.adempiere.report.jasper` — Discovery, Verification & Parameter Sync
- **[MODIFY] [`ReportStarter.java`](../../org.adempiere.report.jasper/src/org/adempiere/report/jasper/ReportStarter.java)**
  - Exposes `BUILTIN_PARAMETERS`, `getReportHome()`, and `getJasperReportsContext()` without altering any existing signatures.
- **[NEW] [`JasperReportHelper.java`](../../org.adempiere.report.jasper/src/org/adempiere/report/jasper/JasperReportHelper.java)**
  - Resource discovery for `attachment:` entries, installed OSGi bundles & `.jrxml`/`.jasper` entries (`bundle:` / `resource:`), and canonical-path-bounded `REPORT_HOME` listing.
  - On-demand resolution & test compilation using `ReportStarter.getJasperReportsContext()` (with explicit opt-in & 5s timeout for `http://`/`https://`), subreport reference checking, and cross-field warning detection (redundant `ReportStarter` classname, conflicting `AD_PrintFormat_ID`/`AD_ReportView_ID`).
  - Parameter extraction filtering Jasper system parameters, `ReportStarter.BUILTIN_PARAMETERS`, and attached subreport stems; merges `<Name>1`/`<Name>2` range pairs (`IsRange=Y`); matches `M_Element` metadata and infers `DisplayType` (`Search`, `TableDir`, `TableDirUU`, or Java-type mapping); parses simple literal default values.
  - Non-destructive `syncParameters(...)` and `saveStagedAttachments(...)`.
- **[NEW] [`SyncJasperParameters.java`](../../org.adempiere.report.jasper/src/org/adempiere/report/jasper/SyncJasperParameters.java)** & **[MODIFY] [`ProcessFactory.java`](../../org.adempiere.report.jasper/src/org/adempiere/report/jasper/ProcessFactory.java)**
  - Headless `SvrProcess` registered in `ProcessFactory` for syncing Jasper report parameters on an `AD_Process` record.

### 3. `org.adempiere.ui.zk` — Custom Field Editor, Helper Dialog, Actions & Wizard
- **[NEW] [`JasperReportEditorFactory.java`](../../org.adempiere.ui.zk/WEB-INF/src/org/adempiere/webui/jasper/JasperReportEditorFactory.java)** & **[`org.adempiere.webui.jasper.JasperReportEditorFactory.xml`](../../org.adempiere.ui.zk/OSGI-INF/org.adempiere.webui.jasper.JasperReportEditorFactory.xml)**
  - OSGi `IEditorFactory` (`service.ranking=1`) binding `WJasperReportEditor` to `AD_Process.JasperReport` while preserving `AD_Reference_ID = String`.
- **[NEW] [`WJasperReportEditor.java`](../../org.adempiere.ui.zk/WEB-INF/src/org/adempiere/webui/jasper/WJasperReportEditor.java)**
  - `EditorBox` with placeholder fallback, inline syntax validation border/tooltip, cross-field warning tooltip, automatic `IsReport=Y` update on the `GridTab`, and helper button opening `WJasperReportDialog`.
- **[NEW] [`WJasperReportDialog.java`](../../org.adempiere.ui.zk/WEB-INF/src/org/adempiere/webui/jasper/WJasperReportDialog.java)**
  - Modal helper supporting single and semicolon-separated batch reports, source-type pickers (Attachment + direct multi-file upload, OSGi Bundle/Resource auto-discovery, `REPORT_HOME` files, File URI/Server Path, Web URL with `@#LocalHttpAddr@`), collapsible syntax reference, cross-field warning banner, explicit **Test & Compile Report**, and **Sync Parameters...**.
- **[NEW] [`WJasperReportParamPanel.java`](../../org.adempiere.ui.zk/WEB-INF/src/org/adempiere/webui/jasper/WJasperReportParamPanel.java)**
  - Reusable editable parameter preview grid (`New`/`Exists` status, ColumnName, Name, Reference dropdown, Range, Mandatory, DefaultValue, SeqNo, and non-prompting toggle).
- **[NEW] [`WJasperReportWizard.java`](../../org.adempiere.ui.zk/WEB-INF/src/org/adempiere/webui/apps/form/WJasperReportWizard.java)**
  - 5-step `ADForm` wizard (Source & staged upload + test compile → Process details → Parameters preview → Optional `AD_Menu` folder placement & System `AD_PrintFormat` create/link → Review & atomic `Trx.run` save).
- **[NEW] [`ConfigureJasperReportAction.java`](../../org.adempiere.ui.zk/WEB-INF/src/org/adempiere/webui/jasper/ConfigureJasperReportAction.java)** & **[`SyncJasperParametersAction.java`](../../org.adempiere.ui.zk/WEB-INF/src/org/adempiere/webui/jasper/SyncJasperParametersAction.java)** (plus OSGi DS XMLs)
  - Toolbar `IAction` components for the *Report & Process* window.
- **[MODIFY] [`MANIFEST.MF`](../../org.adempiere.ui.zk/META-INF/MANIFEST.MF)**
  - Exported `org.adempiere.webui.jasper`.

### 4. `org.idempiere.test` — Unit & Integration Tests
- **[MODIFY] [`MProcessTest.java`](../../org.idempiere.test/src/org/idempiere/test/base/MProcessTest.java)** — Updated `"SourceJasper"` → `"SourceJasper.jrxml"` in copy tests and added `testBeforeSave_JasperReportValidation`.
- **[NEW] [`JasperReportPathValidatorTest.java`](../../org.idempiere.test/src/org/idempiere/test/base/JasperReportPathValidatorTest.java)** — Unit tests for all 7 schemes, batch paths, round-trip formatting, and invalid cases.
- **[NEW] [`JasperReportHelperTest.java`](../../org.idempiere.test/src/org/idempiere/test/jasper/JasperReportHelperTest.java)** — Integration tests for bundle discovery, compilation, parameter extraction, range-pair merging, and non-destructive `syncParameters`.

---

## Verification Status

### Verified
- **Standalone compilation & execution of `JasperReportPathValidator`**: Compiled with `javac --release 17` and ran all 66 assertions covering all 7 URI/path schemes, `@#LocalHttpAddr@`, semicolon batching, round-trip join/parse, and 17 rejection cases — **all 66 assertions passed**.
- **Static API & import audit**: Verified every new/modified file against the repository's iDempiere and ZK signatures (catching and fixing `Groupbox` caption usage, `ADForm.initForm()` lifecycle in `WJasperReportWizard`, and verifying zero unused imports across all 12 new Java files).

### Not Yet Verified (Pending Local Dev Environment)
- **Full Maven/Tycho build (`./mvnw clean verify`)**: Not run in the remote VM because outbound Maven repository downloads are restricted and no `~/.m2/repository` cache was present.
- **GardenWorld JUnit 5 tests (`MProcessTest`, `JasperReportHelperTest`, `PrintWithinProcess`) & ZK UI manual tests**: Not run in the remote VM (no local PostgreSQL/GardenWorld database configured).

---

## Follow-Up Checklist

1. Create/assign Jira ticket `IDEMPIERE-####` and rename branch:
   ```bash
   git branch -m IDEMPIERE-####-jasper-report-configuration
   ```
2. Follow [pending_db_changes.md](./pending_db_changes.md) to generate PostgreSQL & Oracle migration scripts with Centralized IDs via the iDempiere UI.
3. Run full build and unit tests:
   ```bash
   ./mvnw clean verify -DskipTests=false -Dtest=JasperReportPathValidatorTest,MProcessTest,JasperReportHelperTest,PrintWithinProcess
   ```
4. Perform manual ZK UI tests on GardenWorld.
5. Remove `doc/jasper-report-configuration/`, squash/reword commits with `IDEMPIERE-####` prefix, and open the PR against `idempiere/idempiere` `master`.
