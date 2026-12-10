package com.hostyourevent.exceptions;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class ErrorResponseWriterTest {

    private JsonMapper jsonMapper;
    private ErrorResponseWriter writer;

    @BeforeEach
    void setUp() {
        jsonMapper = new JsonMapper();
        writer = new ErrorResponseWriter(jsonMapper);
    }

    @Test
    void write_setsStatusContentTypeAndErrorResponseBodyWithPath() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/venues/1");
        request.setRequestURI("/venues/1");
        MockHttpServletResponse response = new MockHttpServletResponse();

        writer.write(request, response, 401, "Unauthorized", "Authentication required");

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentType()).isEqualTo(MediaType.APPLICATION_JSON_VALUE);

        JsonNode body = jsonMapper.readTree(response.getContentAsByteArray());
        assertThat(body.get("status").asInt()).isEqualTo(401);
        assertThat(body.get("error").asString()).isEqualTo("Unauthorized");
        assertThat(body.get("message").asString()).isEqualTo("Authentication required");
        assertThat(body.get("path").asString()).isEqualTo("/venues/1");
        assertThat(body.get("timestamp").asString()).isNotBlank();
    }

    @Test
    void write_forbidden_writesStatusAndPathFromRequest() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/venues");
        request.setRequestURI("/venues");
        MockHttpServletResponse response = new MockHttpServletResponse();

        writer.write(request, response, 403, "Forbidden", "Access denied");

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentType()).isEqualTo(MediaType.APPLICATION_JSON_VALUE);

        JsonNode body = jsonMapper.readTree(response.getContentAsByteArray());
        assertThat(body.get("status").asInt()).isEqualTo(403);
        assertThat(body.get("error").asString()).isEqualTo("Forbidden");
        assertThat(body.get("message").asString()).isEqualTo("Access denied");
        assertThat(body.get("path").asString()).isEqualTo("/venues");
    }
}
