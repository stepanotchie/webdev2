package com.clinic.dto.response;

/** What the browser needs to send a state-changing request: which header to use and the token value. */
public class CsrfTokenDTO {
    private final String headerName;
    private final String parameterName;
    private final String token;

    public CsrfTokenDTO(String headerName, String parameterName, String token) {
        this.headerName = headerName;
        this.parameterName = parameterName;
        this.token = token;
    }

    public String getHeaderName() { return headerName; }
    public String getParameterName() { return parameterName; }
    public String getToken() { return token; }
}
