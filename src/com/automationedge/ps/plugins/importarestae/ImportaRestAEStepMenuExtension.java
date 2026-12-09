package com.automationedge.ps.plugins.importarestae;

import com.automationedge.ps.core.exception.ProcessStudioException;
import com.automationedge.ps.core.extension.ExtensionPoint;
import com.automationedge.ps.core.extension.ExtensionPointInterface;
import com.automationedge.ps.core.logging.LogChannelInterface;
import com.automationedge.ps.ui.studio.workflow.StepMenuExtension;
import com.automationedge.ps.ui.studio.workflow.WorkflowGraph;
import com.automationedge.ps.workflow.step.StepMeta;
import org.eclipse.jface.action.Action;
import org.eclipse.jface.action.ActionContributionItem;
import org.eclipse.jface.action.IContributionItem;
import org.eclipse.jface.action.IMenuManager;
import org.eclipse.jface.action.Separator;
import org.pentaho.ui.xul.containers.XulMenupopup;

/**
 * Adds "ImportaRestAE: Importar Postman / cURL neste step..." when right-clicking an AdvancedRestClient step.
 */
@ExtensionPoint(
    id = "ImportaRestAEStepContextMenu",
    extensionPointId = "WorkflowStepRightClick",
    description = "Adds ImportaRestAE Postman / cURL import action on Advanced REST Client steps"
)
public class ImportaRestAEStepMenuExtension implements ExtensionPointInterface {

    private static final String SEPARATOR_ID = "importarestae.step.separator";
    private static final String ACTION_ID = "importarestae.step.import";

    @Override
    public void callExtensionPoint(LogChannelInterface log, Object object) throws ProcessStudioException {
        try {
            if (!(object instanceof StepMenuExtension)) {
                return;
            }
            StepMenuExtension ext = (StepMenuExtension) object;
            WorkflowGraph wg = ext.getWorkflowGraph();
            XulMenupopup popup = ext.getMenu();
            if (wg == null || popup == null || !(popup.getManagedObject() instanceof IMenuManager)) {
                return;
            }
            IMenuManager menuManager = (IMenuManager) popup.getManagedObject();
            StepMeta currentStep = wg.getCurrentStep();

            IContributionItem oldAction = menuManager.find(ACTION_ID);
            if (oldAction != null) {
                menuManager.remove(oldAction);
            }
            IContributionItem oldSep = menuManager.find(SEPARATOR_ID);
            if (oldSep != null) {
                menuManager.remove(oldSep);
            }

            if (currentStep == null || !ArcStepBuilder.ARC_STEP_ID.equals(currentStep.getStepID())) {
                return;
            }

            menuManager.add(new Separator(SEPARATOR_ID));
            Action action = new Action("ImportaRestAE: Importar Postman / cURL neste step...") {
                @Override
                public void run() {
                    ImportaRestAEDialog.openForWorkflow(wg, currentStep);
                }
            };
            action.setId(ACTION_ID);
            menuManager.add(new ActionContributionItem(action));
        } catch (Throwable t) {
            if (log != null) {
                log.logError("ImportaRestAEStepMenuExtension failed", t);
            }
        }
    }
}
