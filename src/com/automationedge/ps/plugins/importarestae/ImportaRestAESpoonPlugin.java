package com.automationedge.ps.plugins.importarestae;

import com.automationedge.ps.ui.studio.SpoonLifecycleListener;
import com.automationedge.ps.ui.studio.SpoonPerspective;
import com.automationedge.ps.ui.studio.SpoonPlugin;
import com.automationedge.ps.ui.studio.SpoonPluginCategories;
import com.automationedge.ps.ui.studio.SpoonPluginInterface;
import org.eclipse.jface.action.Action;
import org.eclipse.jface.action.ActionContributionItem;
import org.eclipse.jface.action.IMenuManager;
import org.eclipse.jface.action.Separator;
import org.pentaho.ui.xul.XulDomContainer;
import org.pentaho.ui.xul.XulException;
import org.pentaho.ui.xul.containers.XulMenupopup;
import org.pentaho.ui.xul.dom.Document;

/**
 * Registers "ImportaRestAE: Importar Postman / cURL..." in the Process Studio Tools menu and Workflow canvas background menu.
 */
@SpoonPlugin(
    id = "ImportaRestAE",
    name = "ImportaRestAE",
    description = "Import Postman Collections and cURL commands into Advanced REST Client steps",
    image = ""
)
@SpoonPluginCategories({ "spoon", "workflow-graph" })
public class ImportaRestAESpoonPlugin implements SpoonPluginInterface {

    private static final String TOOLS_ACTION_ID = "importarestae.tools.import";
    private static final String CANVAS_ACTION_ID = "importarestae.canvas.import";

    @Override
    public void applyToContainer(String category, XulDomContainer container) throws XulException {
        if (container == null || container.getDocumentRoot() == null) {
            return;
        }
        Document doc = container.getDocumentRoot();

        if ("spoon".equals(category)) {
            addMenuItem(doc, "tools-popup", "importarestae.tools.sep", TOOLS_ACTION_ID,
                "ImportaRestAE: Importar Postman / cURL...");
        } else if ("workflow-graph".equals(category)) {
            addMenuItem(doc, "workflow-graph-background", "importarestae.canvas.sep", CANVAS_ACTION_ID,
                "ImportaRestAE: Importar Postman / cURL...");
        }
    }

    private void addMenuItem(Document doc, String popupId, String sepId, String actionId, String label) {
        Object el = doc.getElementById(popupId);
        if (!(el instanceof XulMenupopup)) {
            return;
        }
        Object managed = ((XulMenupopup) el).getManagedObject();
        if (!(managed instanceof IMenuManager)) {
            return;
        }
        IMenuManager menuManager = (IMenuManager) managed;
        if (menuManager.find(actionId) != null) {
            return;
        }
        menuManager.add(new Separator(sepId));
        Action action = new Action(label) {
            @Override
            public void run() {
                ImportaRestAEDialog.openForWorkflow(null, null);
            }
        };
        action.setId(actionId);
        menuManager.add(new ActionContributionItem(action));
    }

    @Override
    public SpoonLifecycleListener getLifecycleListener() {
        return null;
    }

    @Override
    public SpoonPerspective getPerspective() {
        return null;
    }

    @Override
    public void removeFromContainer(String category) {
    }
}
