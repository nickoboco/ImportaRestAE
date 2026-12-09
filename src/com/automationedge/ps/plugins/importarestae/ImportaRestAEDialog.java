package com.automationedge.ps.plugins.importarestae;

import com.automationedge.ps.ui.core.PropsUI;
import com.automationedge.ps.ui.core.gui.GUIResource;
import com.automationedge.ps.ui.studio.ProcessStudio;
import com.automationedge.ps.ui.studio.workflow.WorkflowGraph;
import com.automationedge.ps.workflow.step.StepMeta;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.CTabFolder;
import org.eclipse.swt.custom.CTabItem;
import org.eclipse.swt.dnd.Clipboard;
import org.eclipse.swt.dnd.TextTransfer;
import org.eclipse.swt.events.SelectionAdapter;
import org.eclipse.swt.events.SelectionEvent;
import org.eclipse.swt.layout.FormAttachment;
import org.eclipse.swt.layout.FormData;
import org.eclipse.swt.layout.FormLayout;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.FileDialog;
import org.eclipse.swt.widgets.Group;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.MessageBox;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Table;
import org.eclipse.swt.widgets.TableColumn;
import org.eclipse.swt.widgets.TableItem;
import org.eclipse.swt.widgets.Text;

/**
 * SWT dialog for importing Postman Collections (v2.0/v2.1 JSON) or cURL commands
 * into AutomationEdge Advanced REST Client steps.
 */
public class ImportaRestAEDialog {

    private final Shell parent;
    private final WorkflowGraph wg;
    private final StepMeta targetStep;

    private Shell shell;
    private CTabFolder tabFolder;
    private CTabItem postmanTab;
    private CTabItem curlTab;

    // Postman tab controls
    private Text txtCollectionPath;
    private Text txtEnvPath;
    private Button chkConvertVars;
    private Button chkApplyEnv;
    private Button chkInheritAuth;
    private Button chkSkipDisabled;
    private Table tblRequests;
    private Label lblPostmanStatus;

    private File selectedCollectionFile;
    private File selectedEnvFile;
    private List<ImportedRequest> parsedPostmanRequests = new ArrayList<>();

    // cURL tab controls
    private Text txtCurlInput;
    private Button chkCurlConvertVars;
    private Text txtCurlPreview;

    public ImportaRestAEDialog(Shell parent, WorkflowGraph wg, StepMeta targetStep) {
        this.parent = parent;
        this.wg = wg;
        this.targetStep = targetStep;
    }

    public static void openForWorkflow(WorkflowGraph wg, StepMeta targetStep) {
        ProcessStudio ps = ProcessStudio.getInstance();
        WorkflowGraph activeWg = wg != null ? wg : (ps != null ? ps.getActiveWorkflowGraph() : null);
        if (activeWg == null || activeWg.getWorkflowMeta() == null) {
            Shell s = ps != null ? ps.getShell() : null;
            if (s != null && !s.isDisposed()) {
                MessageBox mb = new MessageBox(s, SWT.ICON_INFORMATION | SWT.OK);
                mb.setText("ImportaRestAE — Importar Postman / cURL");
                mb.setMessage("Abra ou crie um Workflow antes de importar chamadas REST.");
                mb.open();
            }
            return;
        }
        ImportaRestAEDialog dlg = new ImportaRestAEDialog(activeWg.getShell(), activeWg, targetStep);
        dlg.open();
    }

    public void open() {
        shell = new Shell(parent, SWT.DIALOG_TRIM | SWT.RESIZE | SWT.MAX | SWT.MIN | SWT.APPLICATION_MODAL);
        PropsUI.getInstance().setLook(shell);
        shell.setImage(GUIResource.getInstance().getImageProcessStudio());
        shell.setText(targetStep != null
            ? "ImportaRestAE — Importar para \"" + targetStep.getName() + "\""
            : "ImportaRestAE — Importar Postman / cURL → Advanced REST Client");
        shell.setLayout(new FormLayout());
        shell.setSize(880, 620);

        tabFolder = new CTabFolder(shell, SWT.BORDER);
        FormData fdTabs = new FormData();
        fdTabs.left = new FormAttachment(0, 8);
        fdTabs.top = new FormAttachment(0, 8);
        fdTabs.right = new FormAttachment(100, -8);
        fdTabs.bottom = new FormAttachment(100, -52);
        tabFolder.setLayoutData(fdTabs);

        buildPostmanTab();
        buildCurlTab();
        tabFolder.setSelection(postmanTab);

        // Bottom buttons
        Composite btnBar = new Composite(shell, SWT.NONE);
        FormData fdBtns = new FormData();
        fdBtns.left = new FormAttachment(0, 8);
        fdBtns.right = new FormAttachment(100, -8);
        fdBtns.bottom = new FormAttachment(100, -8);
        btnBar.setLayoutData(fdBtns);
        GridLayout barLayout = new GridLayout(3, false);
        barLayout.marginWidth = 0;
        barLayout.marginHeight = 0;
        btnBar.setLayout(barLayout);

        Label spacer = new Label(btnBar, SWT.NONE);
        spacer.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

        Button btnImport = new Button(btnBar, SWT.PUSH);
        btnImport.setText(targetStep != null ? "Aplicar no Step" : "Importar no Workflow");
        GridData gdImport = new GridData(SWT.RIGHT, SWT.CENTER, false, false);
        gdImport.widthHint = 170;
        btnImport.setLayoutData(gdImport);
        btnImport.addSelectionListener(new SelectionAdapter() {
            @Override
            public void widgetSelected(SelectionEvent e) {
                onImport();
            }
        });

        Button btnCancel = new Button(btnBar, SWT.PUSH);
        btnCancel.setText("Cancelar");
        GridData gdCancel = new GridData(SWT.RIGHT, SWT.CENTER, false, false);
        gdCancel.widthHint = 100;
        btnCancel.setLayoutData(gdCancel);
        btnCancel.addSelectionListener(new SelectionAdapter() {
            @Override
            public void widgetSelected(SelectionEvent e) {
                shell.dispose();
            }
        });

        shell.open();
        while (!shell.isDisposed()) {
            if (!shell.getDisplay().readAndDispatch()) {
                shell.getDisplay().sleep();
            }
        }
    }

    private void buildPostmanTab() {
        postmanTab = new CTabItem(tabFolder, SWT.NONE);
        postmanTab.setText("Postman Collection (JSON)");

        Composite root = new Composite(tabFolder, SWT.NONE);
        root.setLayout(new GridLayout(1, false));
        postmanTab.setControl(root);

        // File selection group
        Group filesGroup = new Group(root, SWT.NONE);
        filesGroup.setText("Arquivos do Postman");
        filesGroup.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false));
        filesGroup.setLayout(new GridLayout(4, false));

        new Label(filesGroup, SWT.NONE).setText("Collection JSON:");
        txtCollectionPath = new Text(filesGroup, SWT.BORDER | SWT.READ_ONLY);
        txtCollectionPath.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        Button btnBrowseCol = new Button(filesGroup, SWT.PUSH);
        btnBrowseCol.setText("Selecionar...");
        btnBrowseCol.addSelectionListener(new SelectionAdapter() {
            @Override
            public void widgetSelected(SelectionEvent e) {
                browseCollection();
            }
        });
        Button btnPasteCol = new Button(filesGroup, SWT.PUSH);
        btnPasteCol.setText("Colar JSON");
        btnPasteCol.addSelectionListener(new SelectionAdapter() {
            @Override
            public void widgetSelected(SelectionEvent e) {
                pasteCollectionFromClipboard();
            }
        });

        new Label(filesGroup, SWT.NONE).setText("Environment (opcional):");
        txtEnvPath = new Text(filesGroup, SWT.BORDER | SWT.READ_ONLY);
        txtEnvPath.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        Button btnBrowseEnv = new Button(filesGroup, SWT.PUSH);
        btnBrowseEnv.setText("Selecionar...");
        btnBrowseEnv.addSelectionListener(new SelectionAdapter() {
            @Override
            public void widgetSelected(SelectionEvent e) {
                browseEnvironment();
            }
        });
        Button btnClearEnv = new Button(filesGroup, SWT.PUSH);
        btnClearEnv.setText("Limpar");
        btnClearEnv.addSelectionListener(new SelectionAdapter() {
            @Override
            public void widgetSelected(SelectionEvent e) {
                selectedEnvFile = null;
                txtEnvPath.setText("");
                reloadPostmanIfLoaded();
            }
        });

        // Options group
        Group optGroup = new Group(root, SWT.NONE);
        optGroup.setText("Opções de Conversão");
        optGroup.setLayoutData(new GridData(SWT.FILL, SWT.TOP, true, false));
        optGroup.setLayout(new GridLayout(2, true));

        SelectionAdapter reloadOnToggle = new SelectionAdapter() {
            @Override
            public void widgetSelected(SelectionEvent e) {
                reloadPostmanIfLoaded();
            }
        };

        chkConvertVars = new Button(optGroup, SWT.CHECK);
        chkConvertVars.setText("Converter {{variavel}} para ${variavel} (Process Studio)");
        chkConvertVars.setSelection(true);
        chkConvertVars.addSelectionListener(reloadOnToggle);

        chkApplyEnv = new Button(optGroup, SWT.CHECK);
        chkApplyEnv.setText("Substituir valores do Environment / Collection");
        chkApplyEnv.setSelection(true);
        chkApplyEnv.addSelectionListener(reloadOnToggle);

        chkInheritAuth = new Button(optGroup, SWT.CHECK);
        chkInheritAuth.setText("Herdar Auth da Collection / Pasta");
        chkInheritAuth.setSelection(true);
        chkInheritAuth.addSelectionListener(reloadOnToggle);

        chkSkipDisabled = new Button(optGroup, SWT.CHECK);
        chkSkipDisabled.setText("Ignorar headers e parâmetros desabilitados");
        chkSkipDisabled.setSelection(true);
        chkSkipDisabled.addSelectionListener(reloadOnToggle);

        // Toolbar above table
        Composite selBar = new Composite(root, SWT.NONE);
        selBar.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        GridLayout selLayout = new GridLayout(4, false);
        selLayout.marginWidth = 0;
        selLayout.marginHeight = 0;
        selBar.setLayout(selLayout);

        if (targetStep == null) {
            Button btnSelAll = new Button(selBar, SWT.PUSH);
            btnSelAll.setText("Selecionar Todos");
            btnSelAll.addSelectionListener(new SelectionAdapter() {
                @Override
                public void widgetSelected(SelectionEvent e) {
                    for (TableItem item : tblRequests.getItems()) {
                        item.setChecked(true);
                    }
                }
            });

            Button btnClearSel = new Button(selBar, SWT.PUSH);
            btnClearSel.setText("Desmarcar Todos");
            btnClearSel.addSelectionListener(new SelectionAdapter() {
                @Override
                public void widgetSelected(SelectionEvent e) {
                    for (TableItem item : tblRequests.getItems()) {
                        item.setChecked(false);
                    }
                }
            });
        }

        lblPostmanStatus = new Label(selBar, SWT.NONE);
        lblPostmanStatus.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        lblPostmanStatus.setText("Selecione ou cole uma Postman Collection v2.1 (JSON).");

        // Requests table
        int tableStyle = targetStep != null
            ? (SWT.BORDER | SWT.FULL_SELECTION | SWT.SINGLE)
            : (SWT.BORDER | SWT.FULL_SELECTION | SWT.CHECK | SWT.MULTI);
        tblRequests = new Table(root, tableStyle);
        tblRequests.setHeaderVisible(true);
        tblRequests.setLinesVisible(true);
        tblRequests.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));

        String[] cols = { "Pasta", "Nome da Chamada", "Método", "URL", "Auth / Body", "Avisos" };
        int[] widths = { 140, 170, 65, 250, 130, 140 };
        for (int i = 0; i < cols.length; i++) {
            TableColumn col = new TableColumn(tblRequests, SWT.LEFT);
            col.setText(cols[i]);
            col.setWidth(widths[i]);
        }
    }

    private void buildCurlTab() {
        curlTab = new CTabItem(tabFolder, SWT.NONE);
        curlTab.setText("cURL");

        Composite root = new Composite(tabFolder, SWT.NONE);
        root.setLayout(new GridLayout(1, false));
        curlTab.setControl(root);

        Composite topBar = new Composite(root, SWT.NONE);
        topBar.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        GridLayout gl = new GridLayout(3, false);
        gl.marginWidth = 0;
        gl.marginHeight = 0;
        topBar.setLayout(gl);

        Label lbl = new Label(topBar, SWT.NONE);
        lbl.setText("Cole o comando cURL (Postman, Chrome DevTools ou Insomnia):");
        lbl.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

        Button btnPaste = new Button(topBar, SWT.PUSH);
        btnPaste.setText("Colar do Clipboard");
        btnPaste.addSelectionListener(new SelectionAdapter() {
            @Override
            public void widgetSelected(SelectionEvent e) {
                Clipboard cb = new Clipboard(shell.getDisplay());
                try {
                    Object data = cb.getContents(TextTransfer.getInstance());
                    if (data instanceof String) {
                        txtCurlInput.setText((String) data);
                        previewCurl();
                    }
                } finally {
                    cb.dispose();
                }
            }
        });

        Button btnAnalyze = new Button(topBar, SWT.PUSH);
        btnAnalyze.setText("Analisar Preview");
        btnAnalyze.addSelectionListener(new SelectionAdapter() {
            @Override
            public void widgetSelected(SelectionEvent e) {
                previewCurl();
            }
        });

        txtCurlInput = new Text(root, SWT.BORDER | SWT.MULTI | SWT.WRAP | SWT.V_SCROLL);
        GridData gdIn = new GridData(SWT.FILL, SWT.FILL, true, true);
        gdIn.minimumHeight = 200;
        txtCurlInput.setLayoutData(gdIn);

        chkCurlConvertVars = new Button(root, SWT.CHECK);
        chkCurlConvertVars.setText("Converter {{variavel}} para ${variavel} (Process Studio)");
        chkCurlConvertVars.setSelection(true);
        chkCurlConvertVars.addSelectionListener(new SelectionAdapter() {
            @Override
            public void widgetSelected(SelectionEvent e) {
                previewCurl();
            }
        });

        Label lblPrev = new Label(root, SWT.NONE);
        lblPrev.setText("Resumo detectado:");

        txtCurlPreview = new Text(root, SWT.BORDER | SWT.MULTI | SWT.READ_ONLY | SWT.V_SCROLL);
        GridData gdPrev = new GridData(SWT.FILL, SWT.FILL, true, false);
        gdPrev.heightHint = 130;
        txtCurlPreview.setLayoutData(gdPrev);
    }

    private void browseCollection() {
        FileDialog fd = new FileDialog(shell, SWT.OPEN);
        fd.setText("Selecionar Postman Collection JSON");
        fd.setFilterExtensions(new String[] { "*.json", "*.*" });
        String path = fd.open();
        if (path == null) {
            return;
        }
        selectedCollectionFile = new File(path);
        txtCollectionPath.setText(path);
        loadCollectionFromFile(selectedCollectionFile);
    }

    private void browseEnvironment() {
        FileDialog fd = new FileDialog(shell, SWT.OPEN);
        fd.setText("Selecionar Postman Environment JSON");
        fd.setFilterExtensions(new String[] { "*.json", "*.*" });
        String path = fd.open();
        if (path == null) {
            return;
        }
        selectedEnvFile = new File(path);
        txtEnvPath.setText(path);
        reloadPostmanIfLoaded();
    }

    private void pasteCollectionFromClipboard() {
        Clipboard cb = new Clipboard(shell.getDisplay());
        try {
            Object data = cb.getContents(TextTransfer.getInstance());
            if (!(data instanceof String) || ((String) data).trim().isEmpty()) {
                showMessage(SWT.ICON_INFORMATION, "Clipboard vazio", "Nenhum texto encontrado no clipboard.");
                return;
            }
            selectedCollectionFile = null;
            txtCollectionPath.setText("<Clipboard JSON>");
            lastPastedCollectionJson = (String) data;
            loadCollectionFromJson(lastPastedCollectionJson);
        } finally {
            cb.dispose();
        }
    }

    private String lastPastedCollectionJson;

    private void reloadPostmanIfLoaded() {
        if (selectedCollectionFile != null && selectedCollectionFile.isFile()) {
            loadCollectionFromFile(selectedCollectionFile);
        } else if (lastPastedCollectionJson != null && !lastPastedCollectionJson.isEmpty()) {
            loadCollectionFromJson(lastPastedCollectionJson);
        }
    }

    private Map<String, String> loadEnvVars() {
        if (selectedEnvFile == null || !selectedEnvFile.isFile()) {
            return new LinkedHashMap<>();
        }
        try {
            return PostmanParser.parseEnvironmentFile(selectedEnvFile);
        } catch (Exception e) {
            showMessage(SWT.ICON_WARNING, "Environment inválido", "Erro ao ler Environment: " + e.getMessage());
            return new LinkedHashMap<>();
        }
    }

    private PostmanParser.Options currentOptions() {
        PostmanParser.Options opts = new PostmanParser.Options();
        opts.convertVariablesToAe = chkConvertVars.getSelection();
        opts.applyEnvironmentValues = chkApplyEnv.getSelection();
        opts.inheritFolderAuth = chkInheritAuth.getSelection();
        opts.skipDisabledItems = chkSkipDisabled.getSelection();
        return opts;
    }

    private void loadCollectionFromFile(File file) {
        try {
            String json = Files.readString(file.toPath(), StandardCharsets.UTF_8);
            loadCollectionFromJson(json);
        } catch (Exception e) {
            showMessage(SWT.ICON_ERROR, "Erro ao ler arquivo", e.getMessage());
        }
    }

    private void loadCollectionFromJson(String json) {
        try {
            Map<String, String> envVars = loadEnvVars();
            parsedPostmanRequests = PostmanParser.parseCollectionJson(json, envVars, currentOptions());
            populateRequestsTable();
            lblPostmanStatus.setText(parsedPostmanRequests.size() + " chamada(s) carregada(s).");
        } catch (Exception e) {
            parsedPostmanRequests = new ArrayList<>();
            tblRequests.removeAll();
            lblPostmanStatus.setText("Erro ao ler Collection JSON.");
            showMessage(SWT.ICON_ERROR, "Erro ao interpretar Postman JSON", e.getMessage());
        }
    }

    private void populateRequestsTable() {
        tblRequests.removeAll();
        for (int i = 0; i < parsedPostmanRequests.size(); i++) {
            ImportedRequest r = parsedPostmanRequests.get(i);
            TableItem item = new TableItem(tblRequests, SWT.NONE);
            item.setText(0, r.folderPath);
            item.setText(1, r.name);
            item.setText(2, r.method);
            item.setText(3, r.url);
            item.setText(4, r.authType.name() + " / " + r.bodyMode.name());
            item.setText(5, String.join("; ", r.warnings));
            item.setData(r);
            if (targetStep == null) {
                item.setChecked(true);
            } else if (i == 0) {
                tblRequests.select(0);
            }
        }
    }

    private void previewCurl() {
        try {
            boolean convertVars = chkCurlConvertVars == null || chkCurlConvertVars.getSelection();
            ImportedRequest req = CurlParser.parse(txtCurlInput.getText(), convertVars);
            StringBuilder sb = new StringBuilder();
            sb.append("Método: ").append(req.method).append("\n");
            sb.append("URL: ").append(req.url).append("\n");
            sb.append("Query Params: ").append(req.queryParams.size()).append("\n");
            sb.append("Headers: ").append(req.headers.size()).append("\n");
            sb.append("Auth: ").append(req.authType.name()).append("\n");
            sb.append("Body: ").append(req.bodyMode.name());
            if (req.bodyMode == ImportedRequest.BodyMode.RAW) {
                sb.append(" (").append(req.rawLanguage).append(", ").append(req.rawBody.length()).append(" chars)");
            }
            txtCurlPreview.setText(sb.toString());
        } catch (Exception e) {
            txtCurlPreview.setText("Erro: " + e.getMessage());
        }
    }

    private void onImport() {
        try {
            List<ImportedRequest> toImport = new ArrayList<>();
            if (tabFolder.getSelection() == postmanTab) {
                if (targetStep != null) {
                    TableItem[] sel = tblRequests.getSelection();
                    if (sel.length == 0) {
                        showMessage(SWT.ICON_INFORMATION, "Nenhuma chamada selecionada",
                            "Selecione uma chamada na lista para aplicar neste step.");
                        return;
                    }
                    toImport.add((ImportedRequest) sel[0].getData());
                } else {
                    for (TableItem item : tblRequests.getItems()) {
                        if (item.getChecked()) {
                            toImport.add((ImportedRequest) item.getData());
                        }
                    }
                    if (toImport.isEmpty()) {
                        showMessage(SWT.ICON_INFORMATION, "Nenhuma chamada marcada",
                            "Marque ao menos uma chamada para importar.");
                        return;
                    }
                }
            } else {
                boolean convertVars = chkCurlConvertVars == null || chkCurlConvertVars.getSelection();
                ImportedRequest curlReq = CurlParser.parse(txtCurlInput.getText(), convertVars);
                toImport.add(curlReq);
            }

            if (targetStep != null) {
                ArcStepBuilder.updateExistingStep(wg, targetStep, toImport.get(0));
            } else {
                ArcStepBuilder.createStepsInWorkflow(wg, toImport);
            }
            shell.dispose();
        } catch (Exception e) {
            showMessage(SWT.ICON_ERROR, "Erro na importação", e.getMessage());
        }
    }

    private void showMessage(int icon, String title, String msg) {
        MessageBox mb = new MessageBox(shell, icon | SWT.OK);
        mb.setText(title);
        mb.setMessage(msg != null ? msg : "Erro desconhecido");
        mb.open();
    }
}
