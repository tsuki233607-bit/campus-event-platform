package com.campus.event.support;

import com.fasterxml.jackson.databind.JsonNode;

public record ApiResponse(int status, JsonNode body) {

    public String code() {
        return body == null ? "" : body.path("code").asText("");
    }
}
