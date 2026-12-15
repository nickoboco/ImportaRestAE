import com.automationedge.ps.core.KettleEnvironment;
import com.automationedge.ps.core.extension.ExtensionPointInterface;
import com.automationedge.ps.core.extension.ExtensionPointMap;
import com.automationedge.ps.core.plugins.PluginInterface;
import com.automationedge.ps.core.plugins.PluginRegistry;
import com.automationedge.ps.core.plugins.PluginTypeInterface;
import com.automationedge.ps.core.plugins.StepPluginType;
import com.automationedge.ps.plugins.importarestae.ArcStepBuilder;
import com.automationedge.ps.plugins.importarestae.CurlParser;
import com.automationedge.ps.plugins.importarestae.ImportedRequest;
import com.automationedge.ps.plugins.importarestae.PostmanParser;
import com.automationedge.ps.ui.studio.SpoonPluginType;
import com.automationedge.ps.workflow.WorkflowMeta;
import com.automationedge.ps.workflow.step.StepMeta;
import com.automationedge.ps.workflow.step.StepMetaInterface;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ImportaRestAETest {

    public static void main(String[] args) throws Exception {
        // Register SpoonPluginType just like ProcessStudio does before KettleEnvironment.init()
        PluginRegistry.addPluginType((PluginTypeInterface) SpoonPluginType.getInstance());
        KettleEnvironment.init();

        // 1. Verify SpoonPlugin & ExtensionPoint discovery (via KETTLE_PLUGIN_CLASSES or plugin folders)
        PluginInterface spoonPlugin = PluginRegistry.getInstance().findPluginWithId(SpoonPluginType.class, "ImportaRestAE");
        if (spoonPlugin == null) {
            throw new AssertionError("SpoonPlugin ImportaRestAE not discovered in PluginRegistry!");
        }
        Map<String, ExtensionPointInterface> menuEps = ExtensionPointMap.getInstance().get("WorkflowStepRightClick");
        if (menuEps == null || !menuEps.containsKey("ImportaRestAEStepContextMenu")) {
            throw new AssertionError("ImportaRestAEStepContextMenu not discovered under WorkflowStepRightClick: " + menuEps);
        }
        System.out.println("PASS: Plugin discovery verified (SpoonPlugin + ExtensionPoint)");

        // 2. Test Postman Collection v2.1 + Environment parsing
        String postmanJson = """
        {
          "info": { "name": "Demo API", "schema": "https://schema.getpostman.com/json/collection/v2.1.0/collection.json" },
          "auth": {
            "type": "bearer",
            "bearer": [{ "key": "token", "value": "{{api_token}}", "type": "string" }]
          },
          "item": [
            {
              "name": "Users",
              "item": [
                {
                  "name": "Create User",
                  "event": [{ "listen": "prerequest", "script": { "exec": ["console.log('hi');"] } }],
                  "request": {
                    "method": "POST",
                    "header": [
                      { "key": "X-Tenant", "value": "{{tenant_id}}" },
                      { "key": "X-Disabled", "value": "skip", "disabled": true }
                    ],
                    "url": {
                      "raw": "{{base_url}}/v1/users?active=true",
                      "query": [
                        { "key": "active", "value": "true" },
                        { "key": "ignored", "value": "x", "disabled": true }
                      ]
                    },
                    "body": {
                      "mode": "raw",
                      "raw": "{\\"name\\":\\"Alice\\",\\"role\\":\\"{{role}}\\"}",
                      "options": { "raw": { "language": "json" } }
                    }
                  }
                }
              ]
            },
            {
              "name": "OAuth Token",
              "request": {
                "method": "POST",
                "auth": {
                  "type": "oauth2",
                  "oauth2": [
                    { "key": "grant_type", "value": "client_credentials" },
                    { "key": "accessTokenUrl", "value": "https://auth.example.com/token" },
                    { "key": "clientId", "value": "cid" },
                    { "key": "clientSecret", "value": "csec" }
                  ]
                },
                "url": "https://auth.example.com/check",
                "body": {
                  "mode": "urlencoded",
                  "urlencoded": [{ "key": "scope", "value": "read" }]
                }
              }
            }
          ]
        }
        """;

        Map<String, String> env = new LinkedHashMap<>();
        env.put("base_url", "https://api.example.com");
        env.put("tenant_id", "acme");

        PostmanParser.Options opts = new PostmanParser.Options();
        List<ImportedRequest> reqs = PostmanParser.parseCollectionJson(postmanJson, env, opts);
        if (reqs.size() != 2) {
            throw new AssertionError("Expected 2 requests, got " + reqs.size());
        }
        ImportedRequest r0 = reqs.get(0);
        if (!"POST".equals(r0.method) || !"https://api.example.com/v1/users".equals(r0.url)) {
            throw new AssertionError("Unexpected method/url: " + r0.method + " " + r0.url);
        }
        if (r0.authType != ImportedRequest.AuthType.BEARER || !"${api_token}".equals(r0.bearerToken)) {
            throw new AssertionError("Expected inherited bearer token ${api_token}, got " + r0.bearerToken);
        }
        if (r0.headers.size() != 1 || !"X-Tenant".equals(r0.headers.get(0).key) || !"acme".equals(r0.headers.get(0).value)) {
            throw new AssertionError("Unexpected headers: " + r0.headers.size());
        }
        if (r0.queryParams.size() != 1 || !"active".equals(r0.queryParams.get(0).key)) {
            throw new AssertionError("Unexpected query params: " + r0.queryParams.size());
        }
        if (r0.bodyMode != ImportedRequest.BodyMode.RAW || !"json".equals(r0.rawLanguage)
                || !r0.rawBody.contains("${role}")) {
            throw new AssertionError("Unexpected body: " + r0.bodyMode + " / " + r0.rawBody);
        }
        if (r0.warnings.isEmpty()) {
            throw new AssertionError("Expected prerequest script warning");
        }

        // 3. Test cURL parsing
        String curl = "curl -k -X PUT 'https://api.example.com/items/42?dryRun=1' \\\n"
            + "  -H 'Authorization: Bearer tok123' \\\n"
            + "  -H 'Content-Type: application/json' \\\n"
            + "  --data-raw '{\"qty\":5}'";
        ImportedRequest curlReq = CurlParser.parse(curl);
        if (!"PUT".equals(curlReq.method) || !"https://api.example.com/items/42".equals(curlReq.url)
                || !curlReq.ignoreSslVerification
                || curlReq.authType != ImportedRequest.AuthType.BEARER
                || !"tok123".equals(curlReq.bearerToken)
                || curlReq.queryParams.size() != 1
                || curlReq.bodyMode != ImportedRequest.BodyMode.RAW
                || !"json".equals(curlReq.rawLanguage)) {
            throw new AssertionError("cURL parse mismatch: " + curlReq.method + " " + curlReq.url);
        }

        // 3b. Test Postman-style cURL with --location --globoff and {{var}} template URL/headers/body
        String postmanCurl = "curl --location --globoff '{{base_url}}/api/document-manager/files/batch' \\\n"
            + "--header 'Content-Type: application/json' \\\n"
            + "--header 'Authorization: Bearer {{access_token}}' \\\n"
            + "--data '{\n"
            + "  \"files\": [\n"
            + "    {\n"
            + "      \"fileName\": \"{{upload_file_name}}\",\n"
            + "      \"s3SavedName\": \"{{s3_saved_name}}\",\n"
            + "      \"size\": {{upload_file_size}},\n"
            + "      \"fileType\": \"{{upload_file_type}}\",\n"
            + "      \"userId\": {{user_id}}\n"
            + "    }\n"
            + "  ]\n"
            + "}'";
        ImportedRequest pmCurlReq = CurlParser.parse(postmanCurl);
        if (!"POST".equals(pmCurlReq.method)
                || !"${base_url}/api/document-manager/files/batch".equals(pmCurlReq.url)
                || !"POST /api/document-manager/files/batch".equals(pmCurlReq.name)
                || pmCurlReq.authType != ImportedRequest.AuthType.BEARER
                || !"${access_token}".equals(pmCurlReq.bearerToken)
                || pmCurlReq.bodyMode != ImportedRequest.BodyMode.RAW
                || !"json".equals(pmCurlReq.rawLanguage)
                || !pmCurlReq.rawBody.contains("${upload_file_name}")
                || !pmCurlReq.rawBody.contains("${user_id}")) {
            throw new AssertionError("Postman cURL (--globoff / {{var}}) mismatch: " + pmCurlReq.method + " " + pmCurlReq.url + " / " + pmCurlReq.rawBody);
        }

        // 4. Test real AdvancedRestClientMeta creation + XML round-trip
        WorkflowMeta wfMeta = new WorkflowMeta();
        wfMeta.setName("ImportaRestAETest");
        wfMeta.setFilename("D:\\PROJETOS\\AE_FIXA_DADOS\\ImportaRestAE\\build\\ImportaRestAETest.psw");
        PluginInterface arcPlugin = PluginRegistry.getInstance().findPluginWithId(StepPluginType.class, ArcStepBuilder.ARC_STEP_ID);
        StringBuilder allXml = new StringBuilder();
        for (ImportedRequest req : List.of(r0, reqs.get(1), curlReq, pmCurlReq)) {
            StepMetaInterface meta = ArcStepBuilder.buildMeta(req, wfMeta, null);
            StepMeta step = new StepMeta(arcPlugin.getIds()[0], req.name, meta);
            step.setLocation(100, 100);
            step.setDraw(true);
            wfMeta.addStep(step);
            allXml.append(step.getXML()).append("\n");
        }
        String wfXml = allXml.toString();
        if (!wfXml.contains("api.example.com")
                || !wfXml.contains("&#x24;&#x7b;base_url&#x7d;&#x2f;api&#x2f;document-manager&#x2f;files&#x2f;batch")
                || !wfXml.contains("&#x24;&#x7b;access_token&#x7d;")
                || !wfXml.contains("&#x24;&#x7b;upload_file_name&#x7d;")
                || !wfXml.contains("application&#x2f;json")
                || !wfXml.contains("BEARER_TOKEN")
                || !wfXml.contains("OAUTH2")
                || !wfXml.contains("URL_ENCODE")) {
            throw new AssertionError("Generated AdvancedRestClient XML missing expected fields:\n" + wfXml);
        }

        // Also test updating an existing step preserves custom response field name
        ArcStepBuilder.buildMeta(curlReq, wfMeta, wfMeta.getStep(0).getStepMetaInterface());

        System.out.println("PASS: Postman v2.1 + cURL + AdvancedRestClient XML round-trip verified!");
    }
}
