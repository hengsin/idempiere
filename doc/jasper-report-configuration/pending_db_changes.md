# Pending Application Dictionary (DB) Changes — Jasper Report Configuration

> **Note:** Per iDempiere core contribution rules, no migration scripts or `AD_*` IDs have been hand-written.
> Use this checklist to generate official PostgreSQL and Oracle migration scripts from the iDempiere UI with **Centralized IDs**, then remove `doc/jasper-report-configuration/` before opening the final upstream PR.

---

## Before Generating Migration Scripts

1. Create/confirm the Jira ticket (`IDEMPIERE-####`) and rename this branch:
   ```bash
   git branch -m IDEMPIERE-####-jasper-report-configuration
   ```
2. Log in to the iDempiere web UI as **System Administrator** (`AD_Client_ID = 0`, `AD_Org_ID = 0`).
3. Open **Preference** (next to *Change Role*):
   - Enable **Dictionary Maintenance**
   - Enable **Log Migration Scripts**
   - Set **Migration Script Comment** to: `IDEMPIERE-#### Jasper Report field validation, help and configuration wizard`
4. Verify **Centralized ID** settings (`PROJECT_ID_*` / official ID server) are active so all new records receive official IDs.

---

## 1. Update Existing AD Metadata

### 1.1 `AD_Element` — `JasperReport`
Open **System Element** (`AD_Element`), search `ColumnName = JasperReport`:

| Field | Value |
|---|---|
| **Description** | `Path or URI to the Jasper Report file (.jrxml or .jasper).` |
| **Help** | `Path or URI to the Jasper Report template (.jrxml) or compiled report (.jasper). Supported formats: attachment:<filename> (attached to this Process), bundle:[<bundleSymbolicName>:]<path> (OSGi bundle), resource:[<bundleSymbolicName>:]<path> (classpath), file:/<path> or /<abs-path> (server filesystem), <relative-path> (under REPORT_HOME), and http(s)://<url> (supports @#LocalHttpAddr@). Separate multiple reports with ';' for batch output. Leave Classname blank unless running a pre-report Java process.` |

Run **Synchronize Terminology** if appropriate, or verify propagation to `AD_Column` and `AD_Field`.

### 1.2 `AD_Field` — *Report & Process* → *Process* → *Jasper Report*
Open **Window, Tab & Field** → Window **Report & Process** → Tab **Process** → Field **Jasper Report**:

| Field | Value |
|---|---|
| **IsCentrallyMaintained** | `Y` |
| **Placeholder** | `attachment:report.jrxml` |

*(Note: Keep `AD_Column.AD_Reference_ID = String` — the custom ZK editor is bound via `JasperReportEditorFactory` to preserve full backward compatibility with 2Packs, REST API, and plugins.)*

---

## 2. Create New `AD_Form` & `AD_Menu` (Wizard)

### 2.1 `AD_Form`
Open **Form** (`AD_Form`) and create a new record:

| Field | Value |
|---|---|
| **Name** | `Jasper Report Configuration Wizard` |
| **Description** | `Guided wizard to create or reconfigure a Jasper Report process` |
| **Help** | `Step-by-step wizard to upload or select a Jasper Report (.jrxml/.jasper), test compilation, configure process settings, synchronize parameters from the report, and optionally create a Menu entry or link/create a System Print Format.` |
| **Classname** | `org.adempiere.webui.apps.form.WJasperReportWizard` |
| **AccessLevel** | `4` (System Only) |
| **EntityType** | `D` (Dictionary) |
| **IsBetaFunctionality** | `N` |

### 2.2 `AD_Menu`
Open **Menu** (`AD_Menu`) and create a new record:

| Field | Value |
|---|---|
| **Name** | `Jasper Report Configuration Wizard` |
| **Description** | `Guided wizard to create or reconfigure a Jasper Report process` |
| **Action** | `X` (Form) |
| **Special Form (`AD_Form_ID`)** | `Jasper Report Configuration Wizard` *(created in 2.1)* |
| **EntityType** | `D` (Dictionary) |
| **IsCentrallyMaintained** | `Y` |

Place the new menu node in the System Menu Tree (`AD_TreeNodeMM`) under **System Admin → General Rules → Printing** (or **Application Dictionary**, next to *Report & Process*).

---

## 3. Create New `AD_Process` (Headless Parameter Sync)

Open **Report & Process** (`AD_Process`) and create a new record:

| Field | Value |
|---|---|
| **Search Key (`Value`)** | `AD_Process_SyncJasperParams` |
| **Name** | `Sync Jasper Report Parameters` |
| **Description** | `Inspect a Jasper Report and synchronize its user parameters into Process Parameters` |
| **Help** | `Parses the configured .jrxml or .jasper file, skips built-in Jasper and iDempiere parameters, combines Param1/Param2 pairs into range parameters, matches AD_Element metadata, and adds missing AD_Process_Para records.` |
| **Classname** | `org.adempiere.report.jasper.SyncJasperParameters` |
| **AccessLevel** | `4` (System Only) |
| **EntityType** | `D` (Dictionary) |
| **IsReport** | `N` |

### Process Parameter (`AD_Process_Para`)

| SeqNo | ColumnName | Name | Reference | DefaultValue | Mandatory | EntityType |
|---|---|---|---|---|---|---|
| `10` | `IsOverwriteExisting` | `Overwrite Existing` | `Yes-No` (`20`) | `N` | `N` | `D` |

---

## 4. Create New `AD_ToolBarButton` Entries on *Report & Process*

Open **Toolbar Button** (`AD_ToolBarButton`) (or Window **Report & Process** → Tab **Process** → **Toolbar Button**):

### 4.1 `ConfigureJasperReport`

| Field | Value |
|---|---|
| **Name** | `Configure Jasper Report` |
| **ComponentName** | `ConfigureJasperReport` |
| **Action** | `W` (Window) |
| **ActionClassName** | `org.adempiere.webui.jasper.ConfigureJasperReportAction` |
| **AD_Tab_ID** | *Report & Process* → *Process* tab |
| **KeyStroke_KeyCode** | *(optional / none)* |
| **DisplayLogic** | *(blank — always available on Process tab to create new or reconfigure current)* |
| **EntityType** | `D` (Dictionary) |

### 4.2 `SyncJasperParameters`

| Field | Value |
|---|---|
| **Name** | `Sync Jasper Parameters` |
| **ComponentName** | `SyncJasperParameters` |
| **Action** | `W` (Window) |
| **ActionClassName** | `org.adempiere.webui.jasper.SyncJasperParametersAction` |
| **AD_Tab_ID** | *Report & Process* → *Process* tab |
| **DisplayLogic** | `@JasperReport@!''` |
| **EntityType** | `D` (Dictionary) |

---

## 5. Create New `AD_Message` Records

Open **Message** (`AD_Message`) and create the following records (all with `EntityType = D`, `AD_Client_ID = 0`, `AD_Org_ID = 0`):

| Search Key (`Value`) | MsgType | Message Text (`MsgText`) |
|---|---|---|
| `JasperReportInvalidPath` | `E` | `Invalid Jasper Report path: {0}` |
| `JasperReportEmptySegment` | `E` | `Jasper Report path contains an empty entry between semicolons.` |
| `JasperReportUnsupportedScheme` | `E` | `Unsupported Jasper Report URI scheme "{0}". Supported prefixes: attachment:, bundle:, resource:, file:/, http://, https://, or a file path.` |
| `JasperReportMissingFileName` | `E` | `Missing report file name in "{0}".` |
| `JasperReportInvalidExtension` | `E` | `Jasper Report "{0}" must end with .jrxml or .jasper.` |
| `JasperReportInvalidURI` | `E` | `Malformed URI in Jasper Report path "{0}": {1}` |
| `JasperReportPlaceholder` | `I` | `e.g. attachment:report.jrxml or bundle:plugin:path/report.jrxml` |
| `JasperReportRedundantClassnameWarning` | `I` | `Classname is set to ReportStarter, which is automatic when Jasper Report is filled and can be left blank.` |
| `JasperReportConflictPrintFormatWarning` | `I` | `Print Format or Report View is also set; Jasper Report takes precedence when executed.` |
| `JasperReportResourceNotFoundWarning` | `I` | `Report resource could not be resolved right now: {0}. You can still save and upload/deploy the file later.` |
| `JasperReportTestSuccess` | `I` | `Jasper Report resolved and compiled successfully ({0} user parameter(s) found).` |
| `JasperReportTestFailed` | `E` | `Jasper Report verification failed: {0}` |
| `JasperReportSaveBeforeUpload` | `I` | `Please save the Process record first before uploading attachments, or upload inside the Jasper Report Wizard.` |
| `JasperReportWizardTitle` | `I` | `Jasper Report Configuration Wizard` |
| `JasperReportSyncParamsSuccess` | `I` | `Synchronized Jasper parameters: {0} added, {1} updated, {2} skipped.` |

---

## 6. Post-Generation Review Checklist

After generating the scripts in `migration/iD<version>/{postgresql,oracle}/`:

- [ ] Both `postgresql/` and `oracle/` files exist with identical filename `yyyyMMddHHmm_IDEMPIERE-####.sql`.
- [ ] Timestamp is newer than the latest existing script in the folder.
- [ ] Header starts with `-- IDEMPIERE-#### <description>` and `SELECT register_migration_script('<filename>') FROM dual;`.
- [ ] Oracle file includes `SET SQLBLANKLINES ON` and `SET DEFINE OFF`.
- [ ] No failed statements, duplicates, trial-and-error edits, or unrelated records.
- [ ] All IDs are official Centralized IDs, `EntityType = 'D'`, and `AD_Client_ID = 0`.
- [ ] `bash RUN_SyncDBDev.sh` applies cleanly against a fresh database.
- [ ] `./mvnw clean verify -DskipTests=false -Dtest=JasperReportPathValidatorTest,MProcessTest,JasperReportHelperTest,PrintWithinProcess` passes.
