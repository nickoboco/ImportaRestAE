package com.automationedge.ps.plugins.importarestae;

import java.util.ArrayList;
import java.util.List;

/**
 * Normalized representation of an HTTP request parsed from Postman or cURL.
 */
public class ImportedRequest {

    public enum AuthType {
        NONE,
        BASIC,
        BEARER,
        OAUTH2,
        API_KEY
    }

    public enum BodyMode {
        NONE,
        RAW,
        URL_ENCODE,
        FORM_DATA,
        GRAPHQL,
        BINARY
    }

    public static final class Param {
        public String key;
        public String value;
        public String type = "Text";
        public String description = "";
        public boolean enabled = true;

        public Param(String key, String value) {
            this.key = key != null ? key : "";
            this.value = value != null ? value : "";
        }

        public Param(String key, String value, String type, String description, boolean enabled) {
            this(key, value);
            this.type = type != null && !type.isEmpty() ? type : "Text";
            this.description = description != null ? description : "";
            this.enabled = enabled;
        }
    }

    public String name = "Imported Request";
    public String folderPath = "";
    public String description = "";
    public String method = "GET";
    public String url = "";
    public boolean ignoreSslVerification = false;

    public AuthType authType = AuthType.NONE;
    public String authUsername = "";
    public String authPassword = "";
    public String bearerToken = "";

    public String oauthGrantType = "CLIENT_CRED";
    public String oauthTokenUrl = "";
    public String oauthClientId = "";
    public String oauthClientSecret = "";
    public String oauthUsername = "";
    public String oauthPassword = "";
    public String oauthScope = "";
    public String oauthAudience = "";
    public String oauthResource = "";
    public String oauthClientAuth = "SEND_AS_BASIC_AUTH_HEADER";

    public String apiKeyName = "";
    public String apiKeyValue = "";
    public String apiKeyIn = "header";

    public final List<Param> queryParams = new ArrayList<>();
    public final List<Param> headers = new ArrayList<>();

    public BodyMode bodyMode = BodyMode.NONE;
    public String rawLanguage = "json";
    public String rawBody = "";
    public final List<Param> formParams = new ArrayList<>();
    public final List<Param> urlEncodedParams = new ArrayList<>();
    public String graphQlQuery = "";
    public String graphQlVariables = "";
    public String binaryFilePath = "";

    public final List<String> warnings = new ArrayList<>();

    public String getDisplayName() {
        if (folderPath != null && !folderPath.isEmpty()) {
            return folderPath + " / " + name;
        }
        return name;
    }
}
