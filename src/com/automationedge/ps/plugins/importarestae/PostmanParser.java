package com.automationedge.ps.plugins.importarestae;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.File;
import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses Postman Collection v2.0 / v2.1 JSON and Postman Environment JSON files.
 */
public final class PostmanParser {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Pattern POSTMAN_VAR_PATTERN = Pattern.compile("\\{\\{\\s*([^{}]+?)\\s*\\}\\}");

    public static final class Options {
        public boolean convertVariablesToAe = true;
        public boolean applyEnvironmentValues = true;
        public boolean inheritFolderAuth = true;
        public boolean skipDisabledItems = true;
    }

    private PostmanParser() {
    }

    public static Map<String, String> parseEnvironmentFile(File envFile) throws IOException {
        JsonNode root = MAPPER.readTree(envFile);
        return parseEnvironment(root);
    }

    public static Map<String, String> parseEnvironment(JsonNode root) {
        Map<String, String> vars = new LinkedHashMap<>();
        if (root == null || !root.isObject()) {
            return vars;
        }
        JsonNode values = root.get("values");
        if (values == null || !values.isArray()) {
            return vars;
        }
        for (JsonNode entry : values) {
            boolean enabled = !entry.has("enabled") || entry.get("enabled").asBoolean(true);
            if (!enabled) {
                continue;
            }
            String key = text(entry, "key");
            String val = text(entry, "value");
            if (!key.isEmpty()) {
                vars.put(key, val);
            }
        }
        return vars;
    }

    public static List<ImportedRequest> parseCollectionFile(File file, Map<String, String> envVars, Options opts)
            throws IOException {
        JsonNode root = MAPPER.readTree(file);
        return parseCollection(root, envVars, opts);
    }

    public static List<ImportedRequest> parseCollectionJson(String json, Map<String, String> envVars, Options opts)
            throws IOException {
        JsonNode root = MAPPER.readTree(json);
        return parseCollection(root, envVars, opts);
    }

    public static List<ImportedRequest> parseCollection(JsonNode root, Map<String, String> envVars, Options opts)
            throws IOException {
        if (root == null || !root.isObject()) {
            throw new IOException("JSON inválido: objeto raiz esperado.");
        }
        Options effectiveOpts = opts != null ? opts : new Options();
        Map<String, String> mergedVars = new LinkedHashMap<>();
        if (root.has("variable") && root.get("variable").isArray()) {
            for (JsonNode varNode : root.get("variable")) {
                boolean disabled = varNode.has("disabled") && varNode.get("disabled").asBoolean(false);
                if (disabled && effectiveOpts.skipDisabledItems) {
                    continue;
                }
                String k = text(varNode, "key");
                String v = text(varNode, "value");
                if (!k.isEmpty()) {
                    mergedVars.put(k, v);
                }
            }
        }
        if (envVars != null) {
            mergedVars.putAll(envVars);
        }

        JsonNode collectionAuth = effectiveOpts.inheritFolderAuth ? root.get("auth") : null;
        List<ImportedRequest> results = new ArrayList<>();

        JsonNode items = root.get("item");
        if (items != null && items.isArray()) {
            collectItems(items, "", collectionAuth, mergedVars, effectiveOpts, results);
        } else if (root.has("request")) {
            ImportedRequest single = parseRequestItem(root, "", collectionAuth, mergedVars, effectiveOpts);
            if (single != null) {
                results.add(single);
            }
        } else {
            throw new IOException("Nenhuma chamada encontrada no JSON (campo 'item' ausente).");
        }
        return results;
    }

    private static void collectItems(JsonNode items, String folderPath, JsonNode parentAuth,
            Map<String, String> vars, Options opts, List<ImportedRequest> out) {
        for (JsonNode item : items) {
            if (item.has("item") && item.get("item").isArray()) {
                String folderName = text(item, "name");
                String nextPath = folderPath.isEmpty() ? folderName : folderPath + " / " + folderName;
                JsonNode folderAuth = opts.inheritFolderAuth && item.has("auth") && !item.get("auth").isNull()
                    ? item.get("auth")
                    : parentAuth;
                collectItems(item.get("item"), nextPath, folderAuth, vars, opts, out);
            } else if (item.has("request")) {
                ImportedRequest req = parseRequestItem(item, folderPath, parentAuth, vars, opts);
                if (req != null) {
                    out.add(req);
                }
            }
        }
    }

    private static ImportedRequest parseRequestItem(JsonNode item, String folderPath, JsonNode inheritedAuth,
            Map<String, String> vars, Options opts) {
        JsonNode reqNode = item.get("request");
        if (reqNode == null || reqNode.isNull()) {
            return null;
        }

        ImportedRequest req = new ImportedRequest();
        req.name = textOrDefault(item, "name", "Postman Request");
        req.folderPath = folderPath != null ? folderPath : "";

        // Detect Postman scripts to warn the user
        if (item.has("event") && item.get("event").isArray()) {
            for (JsonNode evt : item.get("event")) {
                String listen = text(evt, "listen");
                JsonNode exec = evt.path("script").path("exec");
                boolean hasCode = exec.isArray() && exec.size() > 0 && !isAllBlank(exec);
                if (hasCode) {
                    req.warnings.add("Contém script '" + listen + "' (JS não é importado no ARC)");
                }
            }
        }

        if (reqNode.isTextual()) {
            req.method = "GET";
            parseUrlString(reqNode.asText(), req, vars, opts);
            applyAuth(inheritedAuth, req, vars, opts);
            return req;
        }

        req.description = text(reqNode, "description");
        req.method = textOrDefault(reqNode, "method", "GET").toUpperCase();

        // URL
        JsonNode urlNode = reqNode.get("url");
        if (urlNode != null) {
            if (urlNode.isTextual()) {
                parseUrlString(urlNode.asText(), req, vars, opts);
            } else if (urlNode.isObject()) {
                parseUrlObject(urlNode, req, vars, opts);
            }
        }

        // Headers
        JsonNode headerNode = reqNode.get("header");
        if (headerNode != null && headerNode.isArray()) {
            for (JsonNode h : headerNode) {
                boolean disabled = h.has("disabled") && h.get("disabled").asBoolean(false);
                if (disabled && opts.skipDisabledItems) {
                    continue;
                }
                String k = resolveText(text(h, "key"), vars, opts);
                String v = resolveText(text(h, "value"), vars, opts);
                String desc = text(h, "description");
                if (!k.isEmpty()) {
                    req.headers.add(new ImportedRequest.Param(k, v, "Text", desc, !disabled));
                }
            }
        }

        // Auth (request overrides inherited collection/folder auth)
        JsonNode authNode = reqNode.has("auth") && !reqNode.get("auth").isNull()
            ? reqNode.get("auth")
            : inheritedAuth;
        applyAuth(authNode, req, vars, opts);

        // Body
        JsonNode bodyNode = reqNode.get("body");
        if (bodyNode != null && bodyNode.isObject()) {
            parseBody(bodyNode, req, vars, opts);
        }

        return req;
    }

    private static void parseUrlString(String rawUrl, ImportedRequest req, Map<String, String> vars, Options opts) {
        String resolved = resolveText(rawUrl, vars, opts);
        int qIdx = resolved.indexOf('?');
        if (qIdx >= 0) {
            req.url = resolved.substring(0, qIdx);
            String query = resolved.substring(qIdx + 1);
            int hashIdx = query.indexOf('#');
            if (hashIdx >= 0) {
                query = query.substring(0, hashIdx);
            }
            for (String pair : query.split("&")) {
                if (pair.isEmpty()) {
                    continue;
                }
                int eq = pair.indexOf('=');
                String k = eq >= 0 ? decodeQuietly(pair.substring(0, eq)) : decodeQuietly(pair);
                String v = eq >= 0 ? decodeQuietly(pair.substring(eq + 1)) : "";
                req.queryParams.add(new ImportedRequest.Param(k, v));
            }
        } else {
            req.url = resolved;
        }
    }

    private static void parseUrlObject(JsonNode urlNode, ImportedRequest req, Map<String, String> vars, Options opts) {
        String raw = text(urlNode, "raw");
        if (!raw.isEmpty()) {
            String resolvedRaw = resolveText(raw, vars, opts);
            int qIdx = resolvedRaw.indexOf('?');
            req.url = qIdx >= 0 ? resolvedRaw.substring(0, qIdx) : resolvedRaw;
        } else {
            String protocol = textOrDefault(urlNode, "protocol", "https");
            String host = joinArray(urlNode.get("host"), ".");
            String port = text(urlNode, "port");
            String path = joinArray(urlNode.get("path"), "/");
            StringBuilder sb = new StringBuilder();
            if (!host.isEmpty()) {
                sb.append(protocol).append("://").append(host);
                if (!port.isEmpty()) {
                    sb.append(":").append(port);
                }
            }
            if (!path.isEmpty()) {
                if (!path.startsWith("/") && sb.length() > 0) {
                    sb.append("/");
                }
                sb.append(path);
            }
            req.url = resolveText(sb.toString(), vars, opts);
        }

        // Replace Postman path variables (:id) with ${id} if configured or substitute values
        if (urlNode.has("variable") && urlNode.get("variable").isArray()) {
            for (JsonNode pv : urlNode.get("variable")) {
                String k = text(pv, "key");
                String v = resolveText(text(pv, "value"), vars, opts);
                if (!k.isEmpty() && !v.isEmpty()) {
                    req.url = req.url.replace(":" + k, v);
                }
            }
        }

        if (urlNode.has("query") && urlNode.get("query").isArray()) {
            for (JsonNode q : urlNode.get("query")) {
                boolean disabled = q.has("disabled") && q.get("disabled").asBoolean(false);
                if (disabled && opts.skipDisabledItems) {
                    continue;
                }
                String k = resolveText(text(q, "key"), vars, opts);
                String v = resolveText(text(q, "value"), vars, opts);
                String desc = text(q, "description");
                if (!k.isEmpty()) {
                    req.queryParams.add(new ImportedRequest.Param(k, v, "Text", desc, !disabled));
                }
            }
        } else if (!raw.isEmpty() && raw.indexOf('?') >= 0) {
            parseUrlString(raw, req, vars, opts);
        }
    }

    private static void applyAuth(JsonNode authNode, ImportedRequest req, Map<String, String> vars, Options opts) {
        if (authNode == null || authNode.isNull() || !authNode.isObject()) {
            return;
        }
        String type = text(authNode, "type").toLowerCase();
        if (type.isEmpty() || "noauth".equals(type)) {
            req.authType = ImportedRequest.AuthType.NONE;
            return;
        }
        Map<String, String> kv = extractAuthParams(authNode.get(type), vars, opts);
        switch (type) {
            case "basic":
                req.authType = ImportedRequest.AuthType.BASIC;
                req.authUsername = kv.getOrDefault("username", "");
                req.authPassword = kv.getOrDefault("password", "");
                break;
            case "bearer":
                req.authType = ImportedRequest.AuthType.BEARER;
                req.bearerToken = kv.getOrDefault("token", "");
                break;
            case "oauth2":
                req.authType = ImportedRequest.AuthType.OAUTH2;
                String grant = kv.getOrDefault("grant_type", "client_credentials").toLowerCase();
                req.oauthGrantType = grant.contains("password") ? "PASSWORD_CRED" : "CLIENT_CRED";
                req.oauthTokenUrl = kv.getOrDefault("accessTokenUrl", "");
                req.oauthClientId = kv.getOrDefault("clientId", "");
                req.oauthClientSecret = kv.getOrDefault("clientSecret", "");
                req.oauthUsername = kv.getOrDefault("username", "");
                req.oauthPassword = kv.getOrDefault("password", "");
                req.oauthScope = kv.getOrDefault("scope", "");
                req.oauthAudience = kv.getOrDefault("audience", "");
                req.oauthResource = kv.getOrDefault("resource", "");
                String clientAuth = kv.getOrDefault("client_authentication", "header").toLowerCase();
                req.oauthClientAuth = clientAuth.contains("body")
                    ? "SEND_CLIENT_CREDS_IN_BODY"
                    : "SEND_AS_BASIC_AUTH_HEADER";
                break;
            case "apikey":
                req.authType = ImportedRequest.AuthType.API_KEY;
                req.apiKeyName = kv.getOrDefault("key", "");
                req.apiKeyValue = kv.getOrDefault("value", "");
                req.apiKeyIn = kv.getOrDefault("in", "header");
                if (!req.apiKeyName.isEmpty()) {
                    if ("query".equalsIgnoreCase(req.apiKeyIn)) {
                        req.queryParams.add(new ImportedRequest.Param(req.apiKeyName, req.apiKeyValue));
                    } else {
                        req.headers.add(new ImportedRequest.Param(req.apiKeyName, req.apiKeyValue));
                    }
                }
                break;
            default:
                req.warnings.add("Auth '" + type + "' não suportada diretamente no ARC");
                break;
        }
    }

    private static Map<String, String> extractAuthParams(JsonNode node, Map<String, String> vars, Options opts) {
        Map<String, String> map = new LinkedHashMap<>();
        if (node == null) {
            return map;
        }
        if (node.isArray()) {
            for (JsonNode entry : node) {
                String k = text(entry, "key");
                String v = resolveText(text(entry, "value"), vars, opts);
                if (!k.isEmpty()) {
                    map.put(k, v);
                }
            }
        } else if (node.isObject()) {
            for (Map.Entry<String, JsonNode> e : node.properties()) {
                map.put(e.getKey(), resolveText(e.getValue().asText(""), vars, opts));
            }
        }
        return map;
    }

    private static void parseBody(JsonNode bodyNode, ImportedRequest req, Map<String, String> vars, Options opts) {
        String mode = text(bodyNode, "mode").toLowerCase();
        switch (mode) {
            case "raw": {
                req.bodyMode = ImportedRequest.BodyMode.RAW;
                req.rawBody = resolveText(text(bodyNode, "raw"), vars, opts);
                String lang = bodyNode.path("options").path("raw").path("language").asText("");
                if (lang.isEmpty()) {
                    lang = inferRawLanguageFromHeaders(req.headers, req.rawBody);
                }
                req.rawLanguage = lang.toLowerCase();
                break;
            }
            case "urlencoded": {
                req.bodyMode = ImportedRequest.BodyMode.URL_ENCODE;
                JsonNode arr = bodyNode.get("urlencoded");
                if (arr != null && arr.isArray()) {
                    for (JsonNode p : arr) {
                        boolean disabled = p.has("disabled") && p.get("disabled").asBoolean(false);
                        if (disabled && opts.skipDisabledItems) {
                            continue;
                        }
                        String k = resolveText(text(p, "key"), vars, opts);
                        String v = resolveText(text(p, "value"), vars, opts);
                        String desc = text(p, "description");
                        if (!k.isEmpty()) {
                            req.urlEncodedParams.add(new ImportedRequest.Param(k, v, "Text", desc, !disabled));
                        }
                    }
                }
                break;
            }
            case "formdata": {
                req.bodyMode = ImportedRequest.BodyMode.FORM_DATA;
                JsonNode arr = bodyNode.get("formdata");
                if (arr != null && arr.isArray()) {
                    for (JsonNode p : arr) {
                        boolean disabled = p.has("disabled") && p.get("disabled").asBoolean(false);
                        if (disabled && opts.skipDisabledItems) {
                            continue;
                        }
                        String k = resolveText(text(p, "key"), vars, opts);
                        String type = textOrDefault(p, "type", "text");
                        String rawVal = "file".equalsIgnoreCase(type) ? extractSrc(p) : text(p, "value");
                        String v = resolveText(rawVal, vars, opts);
                        String desc = text(p, "description");
                        String arcType = "file".equalsIgnoreCase(type) ? "File" : "Text";
                        if (!k.isEmpty()) {
                            req.formParams.add(new ImportedRequest.Param(k, v, arcType, desc, !disabled));
                        }
                    }
                }
                break;
            }
            case "graphql": {
                req.bodyMode = ImportedRequest.BodyMode.GRAPHQL;
                JsonNode gql = bodyNode.get("graphql");
                if (gql != null && gql.isObject()) {
                    req.graphQlQuery = resolveText(text(gql, "query"), vars, opts);
                    req.graphQlVariables = resolveText(text(gql, "variables"), vars, opts);
                }
                break;
            }
            case "file": {
                req.bodyMode = ImportedRequest.BodyMode.BINARY;
                req.binaryFilePath = resolveText(extractSrc(bodyNode.path("file")), vars, opts);
                break;
            }
            default:
                req.bodyMode = ImportedRequest.BodyMode.NONE;
                break;
        }
    }

    private static String extractSrc(JsonNode node) {
        if (node == null || node.isMissingNode()) {
            return "";
        }
        JsonNode src = node.get("src");
        if (src == null || src.isNull()) {
            return "";
        }
        if (src.isArray() && src.size() > 0) {
            return src.get(0).asText("");
        }
        return src.asText("");
    }

    private static String inferRawLanguageFromHeaders(List<ImportedRequest.Param> headers, String rawBody) {
        for (ImportedRequest.Param h : headers) {
            if ("Content-Type".equalsIgnoreCase(h.key)) {
                String val = h.value.toLowerCase();
                if (val.contains("json")) return "json";
                if (val.contains("xml")) return "xml";
                if (val.contains("html")) return "html";
                if (val.contains("text/plain")) return "text";
            }
        }
        String trimmed = rawBody != null ? rawBody.trim() : "";
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            return "json";
        }
        if (trimmed.startsWith("<")) {
            return "xml";
        }
        return "text";
    }

    public static String resolveText(String input, Map<String, String> vars, Options opts) {
        if (input == null || input.isEmpty()) {
            return "";
        }
        Matcher m = POSTMAN_VAR_PATTERN.matcher(input);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String varName = m.group(1).trim();
            String replacement;
            if (opts.applyEnvironmentValues && vars != null && vars.containsKey(varName) && vars.get(varName) != null) {
                replacement = vars.get(varName);
            } else if (opts.convertVariablesToAe) {
                replacement = "${" + varName + "}";
            } else {
                replacement = m.group(0);
            }
            m.appendReplacement(sb, Matcher.quoteReplacement(replacement));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private static String text(JsonNode node, String field) {
        if (node == null || !node.has(field) || node.get(field).isNull()) {
            return "";
        }
        JsonNode val = node.get(field);
        return val.isTextual() || val.isNumber() || val.isBoolean() ? val.asText("") : "";
    }

    private static String textOrDefault(JsonNode node, String field, String def) {
        String s = text(node, field);
        return s.isEmpty() ? def : s;
    }

    private static String joinArray(JsonNode arr, String sep) {
        if (arr == null || !arr.isArray()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (JsonNode n : arr) {
            if (sb.length() > 0) sb.append(sep);
            sb.append(n.asText(""));
        }
        return sb.toString();
    }

    private static boolean isAllBlank(JsonNode arr) {
        for (JsonNode n : arr) {
            if (!n.asText("").trim().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private static String decodeQuietly(String s) {
        try {
            return URLDecoder.decode(s, StandardCharsets.UTF_8.name());
        } catch (Exception e) {
            return s;
        }
    }
}
