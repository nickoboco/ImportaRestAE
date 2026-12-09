package com.automationedge.ps.plugins.importarestae;

import com.automationedge.ps.core.Const;
import com.automationedge.ps.core.gui.UndoInterface;
import com.automationedge.ps.core.plugins.PluginInterface;
import com.automationedge.ps.core.plugins.PluginRegistry;
import com.automationedge.ps.core.plugins.StepPluginType;
import com.automationedge.ps.core.xml.XMLHandler;
import com.automationedge.ps.ui.studio.ProcessStudio;
import com.automationedge.ps.ui.studio.workflow.WorkflowGraph;
import com.automationedge.ps.workflow.WorkflowMeta;
import com.automationedge.ps.workflow.step.StepMeta;
import com.automationedge.ps.workflow.step.StepMetaInterface;
import java.util.ArrayList;
import java.util.List;
import org.w3c.dom.Document;
import org.w3c.dom.Node;

/**
 * Builds and updates AutomationEdge AdvancedRestClient steps using PluginRegistry + XML load.
 */
public final class ArcStepBuilder {

    public static final String ARC_STEP_ID = "AdvancedRestClient";

    private ArcStepBuilder() {
    }

    public static StepMetaInterface buildMeta(ImportedRequest req, WorkflowMeta workflowMeta, StepMetaInterface preserveFrom)
            throws Exception {
        PluginRegistry registry = PluginRegistry.getInstance();
        PluginInterface arcPlugin = registry.findPluginWithId(StepPluginType.class, ARC_STEP_ID);
        if (arcPlugin == null) {
            throw new IllegalStateException("Step AdvancedRestClient não encontrado no PluginRegistry.");
        }

        StepMetaInterface meta = (StepMetaInterface) registry.loadClass(arcPlugin);
        meta.setDefault();

        String respStatusField = getStringGetter(preserveFrom, "getHttpRespStatusField", "");
        String respTimeField = getStringGetter(preserveFrom, "getHttpRespTimeField", "");
        String respHeadersField = getStringGetter(preserveFrom, "getHttpRespHeadersField", "ArcResponseHeaders");
        String respCookiesField = getStringGetter(preserveFrom, "getHttpRespCookiesField", "ArcRespCookies");
        String respBodyField = getStringGetter(preserveFrom, "getHttpRespBodyField", "ArcRespBody");
        String respOutputFileField = getStringGetter(preserveFrom, "getHttpRespOutputFileField", "");
        String respCodeField = getStringGetter(preserveFrom, "getHttpRespCodeField", "ArcRespCode");

        String xml = toStepXml(req, respStatusField, respTimeField, respHeadersField,
            respCookiesField, respBodyField, respOutputFileField, respCodeField);
        Document doc = XMLHandler.loadXMLString(xml);
        Node stepNode = XMLHandler.getSubNode(doc, "step");
        meta.loadXML(stepNode, workflowMeta != null ? workflowMeta.getDatabases() : null,
            workflowMeta != null ? workflowMeta.getMetaStore() : null);
        return meta;
    }

    public static List<StepMeta> createStepsInWorkflow(WorkflowGraph wg, List<ImportedRequest> requests) throws Exception {
        WorkflowMeta workflowMeta = wg.getWorkflowMeta();
        ProcessStudio ps = ProcessStudio.getInstance();
        PluginInterface arcPlugin = PluginRegistry.getInstance().findPluginWithId(StepPluginType.class, ARC_STEP_ID);
        if (arcPlugin == null) {
            throw new IllegalStateException("Step AdvancedRestClient não encontrado no PluginRegistry.");
        }

        List<StepMeta> created = new ArrayList<>();
        workflowMeta.unselectAll();

        int startX = 120;
        int startY = 100;
        com.automationedge.ps.core.gui.Point maxPoint = workflowMeta.getMaximum();
        if (maxPoint != null && maxPoint.y > 0 && !workflowMeta.getSteps().isEmpty()) {
            startY = maxPoint.y + 80;
        }

        int col = 0;
        int row = 0;
        for (ImportedRequest req : requests) {
            StepMetaInterface meta = buildMeta(req, workflowMeta, null);
            String stepName = buildUniqueStepName(workflowMeta, sanitizeStepName(req.name));
            StepMeta stepMeta = new StepMeta(arcPlugin.getIds()[0], stepName, meta);

            int x = startX + (col * 200);
            int y = startY + (row * 110);
            stepMeta.setLocation(x, y);
            stepMeta.setDraw(true);
            stepMeta.setSelected(true);
            workflowMeta.addStep(stepMeta);
            created.add(stepMeta);

            col++;
            if (col >= 4) {
                col = 0;
                row++;
            }
        }

        if (!created.isEmpty() && ps != null) {
            StepMeta[] arr = created.toArray(new StepMeta[0]);
            int[] idx = new int[arr.length];
            for (int i = 0; i < arr.length; i++) {
                idx[i] = workflowMeta.indexOfStep(arr[i]);
            }
            ps.addUndoNew((UndoInterface) workflowMeta, arr, idx);
            ps.refreshTree();
            ps.setShellText();
            wg.redraw();
        }
        return created;
    }

    public static void updateExistingStep(WorkflowGraph wg, StepMeta targetStep, ImportedRequest req) throws Exception {
        WorkflowMeta workflowMeta = wg.getWorkflowMeta();
        ProcessStudio ps = ProcessStudio.getInstance();
        StepMeta before = (StepMeta) targetStep.clone();

        StepMetaInterface updatedMeta = buildMeta(req, workflowMeta, targetStep.getStepMetaInterface());
        targetStep.setStepMetaInterface(updatedMeta);
        targetStep.setChanged();

        if (ps != null) {
            ps.addUndoChange((UndoInterface) workflowMeta, new StepMeta[] { before },
                new StepMeta[] { (StepMeta) targetStep.clone() },
                new int[] { workflowMeta.indexOfStep(targetStep) });
            ps.setShellText();
        }
        wg.redraw();
    }

    static String toStepXml(ImportedRequest req, String respStatusField, String respTimeField,
            String respHeadersField, String respCookiesField, String respBodyField,
            String respOutputFileField, String respCodeField) {
        StringBuilder xml = new StringBuilder(1024);
        xml.append("<step>").append(Const.CR);
        xml.append("  ").append(XMLHandler.addTagValue("httpMethod", nonEmpty(req.method, "GET")));
        xml.append("  ").append(XMLHandler.addTagValue("url", nonEmpty(req.url, "")));
        xml.append("  ").append(XMLHandler.addTagValue("requestTimeoutSeconds", "60"));

        xml.append("  <sslProxy>").append(Const.CR);
        xml.append("    ").append(XMLHandler.addTagValue("ignoreSslVerification", req.ignoreSslVerification));
        xml.append("    ").append(XMLHandler.addTagValue("useSystemProxy", false));
        xml.append("  </sslProxy>").append(Const.CR);

        xml.append("  <auth>").append(Const.CR);
        String arcAuthType = mapAuthType(req.authType);
        xml.append("    ").append(XMLHandler.addTagValue("authType", arcAuthType));
        xml.append("    ").append(XMLHandler.addTagValue("authUsername", nonEmpty(req.authUsername, "")));
        xml.append("    ").append(XMLHandler.addTagValue("authPass", nonEmpty(req.authPassword, "")));
        xml.append("    ").append(XMLHandler.addTagValue("bearerToken", nonEmpty(req.bearerToken, "")));
        if ("OAUTH2".equals(arcAuthType)) {
            xml.append("    ").append(XMLHandler.addTagValue("grantType", nonEmpty(req.oauthGrantType, "CLIENT_CRED")));
            xml.append("    ").append(XMLHandler.addTagValue("accessTokenURL", nonEmpty(req.oauthTokenUrl, "")));
            xml.append("    ").append(XMLHandler.addTagValue("clientID", nonEmpty(req.oauthClientId, "")));
            xml.append("    ").append(XMLHandler.addTagValue("clientSecret", nonEmpty(req.oauthClientSecret, "")));
            xml.append("    ").append(XMLHandler.addTagValue("oAuthUsername", nonEmpty(req.oauthUsername, "")));
            xml.append("    ").append(XMLHandler.addTagValue("oAuthPassword", nonEmpty(req.oauthPassword, "")));
            xml.append("    ").append(XMLHandler.addTagValue("scope", nonEmpty(req.oauthScope, "")));
            xml.append("    ").append(XMLHandler.addTagValue("clientAuthentication", nonEmpty(req.oauthClientAuth, "SEND_AS_BASIC_AUTH_HEADER")));
            xml.append("    ").append(XMLHandler.addTagValue("resource", nonEmpty(req.oauthResource, "")));
            xml.append("    ").append(XMLHandler.addTagValue("audience", nonEmpty(req.oauthAudience, "")));
        }
        xml.append("  </auth>").append(Const.CR);

        xml.append("  <requestParameters>").append(Const.CR);
        for (ImportedRequest.Param p : req.queryParams) {
            appendParamXml(xml, p);
        }
        xml.append("  </requestParameters>").append(Const.CR);

        xml.append("  <requestHeaders>").append(Const.CR);
        for (ImportedRequest.Param h : req.headers) {
            appendParamXml(xml, h);
        }
        xml.append("  </requestHeaders>").append(Const.CR);

        xml.append("  <requestBody>").append(Const.CR);
        String arcBodyType = mapBodyType(req.bodyMode);
        xml.append("    ").append(XMLHandler.addTagValue("reqBodyType", arcBodyType));
        switch (arcBodyType) {
            case "RAW":
                xml.append("    ").append(XMLHandler.addTagValue("rawReqBodyContentType", mapRawContentType(req.rawLanguage)));
                xml.append("    ").append(XMLHandler.addTagValue("rawReqBodyText", nonEmpty(req.rawBody, "")));
                break;
            case "FORM_DATA":
                for (ImportedRequest.Param p : req.formParams) {
                    appendParamXml(xml, p);
                }
                break;
            case "URL_ENCODE":
                for (ImportedRequest.Param p : req.urlEncodedParams) {
                    appendParamXml(xml, p);
                }
                break;
            case "GRAPHQL":
                xml.append("    ").append(XMLHandler.addTagValue("graphQLReqBodyContentType", "JSON (application/json)"));
                xml.append("    ").append(XMLHandler.addTagValue("reqGraphQLQuery", nonEmpty(req.graphQlQuery, "")));
                xml.append("    ").append(XMLHandler.addTagValue("graphQLQueryVariable", nonEmpty(req.graphQlVariables, "")));
                break;
            case "BINARY":
                xml.append("    ").append(XMLHandler.addTagValue("reqBinaryBodyFilePath", nonEmpty(req.binaryFilePath, "")));
                break;
            default:
                break;
        }
        xml.append("  </requestBody>").append(Const.CR);

        xml.append("  <responseBody>").append(Const.CR);
        xml.append("    ").append(XMLHandler.addTagValue("httpRespStatusField", nonEmpty(respStatusField, "")));
        xml.append("    ").append(XMLHandler.addTagValue("httpRespTimeField", nonEmpty(respTimeField, "")));
        xml.append("    ").append(XMLHandler.addTagValue("httpRespHeadersField", nonEmpty(respHeadersField, "ArcResponseHeaders")));
        xml.append("    ").append(XMLHandler.addTagValue("httpRespCookiesField", nonEmpty(respCookiesField, "ArcRespCookies")));
        xml.append("    ").append(XMLHandler.addTagValue("httpRespBodyField", nonEmpty(respBodyField, "ArcRespBody")));
        xml.append("    ").append(XMLHandler.addTagValue("httpRespOutputFileField", nonEmpty(respOutputFileField, "")));
        xml.append("    ").append(XMLHandler.addTagValue("httpRespCodeField", nonEmpty(respCodeField, "ArcRespCode")));
        xml.append("    ").append(XMLHandler.addTagValue("sanitizeOutputFileName", false));
        xml.append("    ").append(XMLHandler.addTagValue("addHttpRespFileToResult", false));
        xml.append("  </responseBody>").append(Const.CR);

        xml.append("  <retryConfig>").append(Const.CR);
        xml.append("    ").append(XMLHandler.addTagValue("retryOnStatusCodes", ""));
        xml.append("    ").append(XMLHandler.addTagValue("maxRetries", "3"));
        xml.append("    ").append(XMLHandler.addTagValue("retryDelayMs", "1000"));
        xml.append("  </retryConfig>").append(Const.CR);

        xml.append("</step>");
        return xml.toString();
    }

    private static void appendParamXml(StringBuilder xml, ImportedRequest.Param p) {
        xml.append("    <parameter>").append(Const.CR);
        xml.append("      ").append(XMLHandler.addTagValue("keyType", nonEmpty(p.type, "Text")));
        xml.append("      ").append(XMLHandler.addTagValue("key", nonEmpty(p.key, "")));
        xml.append("      ").append(XMLHandler.addTagValue("value", nonEmpty(p.value, "")));
        xml.append("      ").append(XMLHandler.addTagValue("valueField", ""));
        xml.append("      ").append(XMLHandler.addTagValue("desc", nonEmpty(p.description, "")));
        xml.append("    </parameter>").append(Const.CR);
    }

    private static String mapAuthType(ImportedRequest.AuthType authType) {
        if (authType == null) return "NONE";
        switch (authType) {
            case BASIC: return "BASIC";
            case BEARER: return "BEARER_TOKEN";
            case OAUTH2: return "OAUTH2";
            default: return "NONE";
        }
    }

    private static String mapBodyType(ImportedRequest.BodyMode mode) {
        if (mode == null) return "NONE";
        switch (mode) {
            case RAW: return "RAW";
            case FORM_DATA: return "FORM_DATA";
            case URL_ENCODE: return "URL_ENCODE";
            case GRAPHQL: return "GRAPHQL";
            case BINARY: return "BINARY";
            default: return "NONE";
        }
    }

    private static String mapRawContentType(String lang) {
        if (lang == null) return "Text (text/plain)";
        switch (lang.toLowerCase()) {
            case "json": return "JSON (application/json)";
            case "xml": return "XML (application/xml)";
            case "html": return "HTML (text/html)";
            case "text": return "Text (text/plain)";
            default: return "Other";
        }
    }

    private static String sanitizeStepName(String name) {
        String s = name != null ? name.trim() : "";
        if (s.isEmpty()) {
            return "REST Call";
        }
        return s.replaceAll("[\\r\\n\\t]+", " ");
    }

    private static String buildUniqueStepName(WorkflowMeta workflowMeta, String baseName) {
        if (workflowMeta.findStep(baseName) == null) {
            return baseName;
        }
        int idx = 2;
        while (workflowMeta.findStep(baseName + " " + idx) != null) {
            idx++;
        }
        return baseName + " " + idx;
    }

    private static String getStringGetter(Object obj, String methodName, String fallback) {
        if (obj == null) return fallback;
        try {
            Object val = obj.getClass().getMethod(methodName).invoke(obj);
            return val != null ? String.valueOf(val) : fallback;
        } catch (Exception e) {
            return fallback;
        }
    }

    private static String nonEmpty(String s, String def) {
        return s != null && !s.isEmpty() ? s : def;
    }
}
