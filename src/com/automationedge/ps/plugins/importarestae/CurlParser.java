package com.automationedge.ps.plugins.importarestae;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Parses curl commands (Postman, Chrome DevTools, bash, or Windows CMD copy-as-cURL)
 * into an {@link ImportedRequest}.
 */
public final class CurlParser {

    private CurlParser() {
    }

    public static ImportedRequest parse(String curlCommand) {
        if (curlCommand == null || curlCommand.trim().isEmpty()) {
            throw new IllegalArgumentException("Comando cURL vazio.");
        }

        List<String> tokens = tokenize(curlCommand);
        if (tokens.isEmpty()) {
            throw new IllegalArgumentException("Comando cURL inválido.");
        }

        int idx = 0;
        if ("curl".equalsIgnoreCase(tokens.get(0)) || tokens.get(0).toLowerCase().endsWith("\\curl.exe")) {
            idx = 1;
        }

        ImportedRequest req = new ImportedRequest();
        req.name = "cURL Request";
        String explicitMethod = null;
        boolean forceGet = false;
        StringBuilder rawDataBuilder = new StringBuilder();
        boolean hasDataFlag = false;
        boolean hasUrlEncodedFlag = false;

        while (idx < tokens.size()) {
            String tok = tokens.get(idx);

            if ("-X".equals(tok) || "--request".equals(tok)) {
                if (idx + 1 < tokens.size()) {
                    explicitMethod = tokens.get(++idx).toUpperCase();
                }
            } else if (tok.startsWith("-X") && tok.length() > 2) {
                explicitMethod = tok.substring(2).toUpperCase();
            } else if ("-G".equals(tok) || "--get".equals(tok)) {
                forceGet = true;
            } else if ("-k".equals(tok) || "--insecure".equals(tok)) {
                req.ignoreSslVerification = true;
            } else if ("--url".equals(tok)) {
                if (idx + 1 < tokens.size()) {
                    parseUrl(tokens.get(++idx), req);
                }
            } else if ("-H".equals(tok) || "--header".equals(tok)) {
                if (idx + 1 < tokens.size()) {
                    addHeader(tokens.get(++idx), req);
                }
            } else if ("-A".equals(tok) || "--user-agent".equals(tok)) {
                if (idx + 1 < tokens.size()) {
                    req.headers.add(new ImportedRequest.Param("User-Agent", tokens.get(++idx)));
                }
            } else if ("-u".equals(tok) || "--user".equals(tok)) {
                if (idx + 1 < tokens.size()) {
                    String creds = tokens.get(++idx);
                    int colon = creds.indexOf(':');
                    req.authType = ImportedRequest.AuthType.BASIC;
                    req.authUsername = colon >= 0 ? creds.substring(0, colon) : creds;
                    req.authPassword = colon >= 0 ? creds.substring(colon + 1) : "";
                }
            } else if ("-d".equals(tok) || "--data".equals(tok) || "--data-raw".equals(tok)
                    || "--data-binary".equals(tok) || "--data-ascii".equals(tok)) {
                if (idx + 1 < tokens.size()) {
                    hasDataFlag = true;
                    String part = tokens.get(++idx);
                    if (rawDataBuilder.length() > 0) {
                        rawDataBuilder.append("&");
                    }
                    rawDataBuilder.append(part);
                }
            } else if ("--data-urlencode".equals(tok)) {
                if (idx + 1 < tokens.size()) {
                    hasDataFlag = true;
                    hasUrlEncodedFlag = true;
                    String part = tokens.get(++idx);
                    int eq = part.indexOf('=');
                    if (eq >= 0) {
                        req.urlEncodedParams.add(new ImportedRequest.Param(part.substring(0, eq), part.substring(eq + 1)));
                    } else {
                        req.urlEncodedParams.add(new ImportedRequest.Param(part, ""));
                    }
                }
            } else if ("-F".equals(tok) || "--form".equals(tok)) {
                if (idx + 1 < tokens.size()) {
                    req.bodyMode = ImportedRequest.BodyMode.FORM_DATA;
                    String part = tokens.get(++idx);
                    int eq = part.indexOf('=');
                    if (eq >= 0) {
                        String k = part.substring(0, eq);
                        String v = part.substring(eq + 1);
                        if (v.startsWith("@")) {
                            req.formParams.add(new ImportedRequest.Param(k, stripFileAttrs(v.substring(1)), "File", "", true));
                        } else {
                            req.formParams.add(new ImportedRequest.Param(k, v, "Text", "", true));
                        }
                    }
                }
            } else if ("--compressed".equals(tok) || "-L".equals(tok) || "--location".equals(tok)
                    || "-s".equals(tok) || "--silent".equals(tok) || "-i".equals(tok) || "-v".equals(tok)) {
                // Flags without value
            } else if (tok.startsWith("-")) {
                // Unknown flag with possible value if next token doesn't look like a flag or URL
                if (!tok.contains("=") && idx + 1 < tokens.size() && !tokens.get(idx + 1).startsWith("-")
                        && !looksLikeUrl(tokens.get(idx + 1))) {
                    idx++;
                }
            } else if (req.url.isEmpty()) {
                parseUrl(tok, req);
            }

            idx++;
        }

        if (req.url.isEmpty()) {
            throw new IllegalArgumentException("URL não encontrada no comando cURL.");
        }

        if (forceGet) {
            req.method = "GET";
        } else if (explicitMethod != null) {
            req.method = explicitMethod;
        } else if (hasDataFlag || req.bodyMode == ImportedRequest.BodyMode.FORM_DATA) {
            req.method = "POST";
        } else {
            req.method = "GET";
        }

        if (hasDataFlag && req.bodyMode != ImportedRequest.BodyMode.FORM_DATA) {
            String data = rawDataBuilder.toString();
            if (forceGet) {
                parseFormPairsInto(data, req.queryParams);
            } else if (hasUrlEncodedFlag || isUrlEncodedBody(req.headers, data)) {
                req.bodyMode = ImportedRequest.BodyMode.URL_ENCODE;
                if (req.urlEncodedParams.isEmpty()) {
                    parseFormPairsInto(data, req.urlEncodedParams);
                }
            } else {
                req.bodyMode = ImportedRequest.BodyMode.RAW;
                req.rawBody = data;
                req.rawLanguage = detectRawLanguage(req.headers, data);
            }
        }

        req.name = buildDefaultName(req.method, req.url);
        return req;
    }

    private static void parseUrl(String rawUrl, ImportedRequest req) {
        int qIdx = rawUrl.indexOf('?');
        if (qIdx >= 0) {
            req.url = rawUrl.substring(0, qIdx);
            String query = rawUrl.substring(qIdx + 1);
            int hashIdx = query.indexOf('#');
            if (hashIdx >= 0) {
                query = query.substring(0, hashIdx);
            }
            parseFormPairsInto(query, req.queryParams);
        } else {
            req.url = rawUrl;
        }
    }

    private static void addHeader(String headerLine, ImportedRequest req) {
        int colon = headerLine.indexOf(':');
        if (colon < 0) {
            return;
        }
        String name = headerLine.substring(0, colon).trim();
        String value = headerLine.substring(colon + 1).trim();
        if ("Authorization".equalsIgnoreCase(name)) {
            if (value.regionMatches(true, 0, "Bearer ", 0, 7)) {
                req.authType = ImportedRequest.AuthType.BEARER;
                req.bearerToken = value.substring(7).trim();
                return;
            }
        }
        req.headers.add(new ImportedRequest.Param(name, value));
    }

    private static boolean isUrlEncodedBody(List<ImportedRequest.Param> headers, String data) {
        for (ImportedRequest.Param h : headers) {
            if ("Content-Type".equalsIgnoreCase(h.key) && h.value.toLowerCase().contains("application/x-www-form-urlencoded")) {
                return true;
            }
        }
        return false;
    }

    private static String detectRawLanguage(List<ImportedRequest.Param> headers, String data) {
        for (ImportedRequest.Param h : headers) {
            if ("Content-Type".equalsIgnoreCase(h.key)) {
                String v = h.value.toLowerCase();
                if (v.contains("json")) return "json";
                if (v.contains("xml")) return "xml";
                if (v.contains("html")) return "html";
                if (v.contains("text/plain")) return "text";
            }
        }
        String trimmed = data.trim();
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) return "json";
        if (trimmed.startsWith("<")) return "xml";
        return "text";
    }

    private static void parseFormPairsInto(String query, List<ImportedRequest.Param> target) {
        for (String pair : query.split("&")) {
            if (pair.isEmpty()) continue;
            int eq = pair.indexOf('=');
            String k = eq >= 0 ? decodeQuietly(pair.substring(0, eq)) : decodeQuietly(pair);
            String v = eq >= 0 ? decodeQuietly(pair.substring(eq + 1)) : "";
            target.add(new ImportedRequest.Param(k, v));
        }
    }

    private static String stripFileAttrs(String s) {
        int semi = s.indexOf(';');
        return semi >= 0 ? s.substring(0, semi) : s;
    }

    private static boolean looksLikeUrl(String s) {
        String lower = s.toLowerCase();
        return lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("${");
    }

    private static String buildDefaultName(String method, String url) {
        String clean = url.replaceFirst("^https?://[^/]+", "");
        if (clean.isEmpty() || "/".equals(clean)) {
            return method + " API";
        }
        if (clean.length() > 40) {
            clean = clean.substring(0, 40);
        }
        return method + " " + clean;
    }

    private static String decodeQuietly(String s) {
        try {
            return URLDecoder.decode(s, StandardCharsets.UTF_8.name());
        } catch (Exception e) {
            return s;
        }
    }

    /**
     * Quote-aware shell tokenizer supporting single quotes, double quotes, $'...', and \ / ^ continuations.
     */
    static List<String> tokenize(String raw) {
        String normalized = raw
            .replaceAll("\\\\\\r?\\n", " ")
            .replaceAll("\\^\\r?\\n", " ");

        List<String> tokens = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inSingle = false;
        boolean inDouble = false;
        boolean hasToken = false;

        for (int i = 0; i < normalized.length(); i++) {
            char c = normalized.charAt(i);
            if (inSingle) {
                if (c == '\'') {
                    inSingle = false;
                } else {
                    current.append(c);
                }
                hasToken = true;
            } else if (inDouble) {
                if (c == '\\' && i + 1 < normalized.length()) {
                    char next = normalized.charAt(i + 1);
                    if (next == '"' || next == '\\' || next == '$') {
                        current.append(next);
                        i++;
                    } else {
                        current.append(c);
                    }
                } else if (c == '"') {
                    inDouble = false;
                } else {
                    current.append(c);
                }
                hasToken = true;
            } else {
                if (Character.isWhitespace(c)) {
                    if (hasToken) {
                        tokens.add(current.toString());
                        current.setLength(0);
                        hasToken = false;
                    }
                } else if (c == '\'' ) {
                    inSingle = true;
                    hasToken = true;
                } else if (c == '"') {
                    inDouble = true;
                    hasToken = true;
                } else if (c == '$' && i + 1 < normalized.length() && normalized.charAt(i + 1) == '\'') {
                    inSingle = true;
                    hasToken = true;
                    i++;
                } else if (c == '\\' && i + 1 < normalized.length()) {
                    current.append(normalized.charAt(++i));
                    hasToken = true;
                } else {
                    current.append(c);
                    hasToken = true;
                }
            }
        }
        if (hasToken) {
            tokens.add(current.toString());
        }
        return tokens;
    }
}
