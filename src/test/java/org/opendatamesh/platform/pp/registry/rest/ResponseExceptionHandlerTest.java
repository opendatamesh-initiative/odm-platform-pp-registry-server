package org.opendatamesh.platform.pp.registry.rest;

import org.junit.jupiter.api.Test;
import org.opendatamesh.platform.git.exceptions.GitProviderAuthenticationException;
import org.opendatamesh.platform.pp.registry.exceptions.ResourceConflictException;
import org.opendatamesh.platform.pp.registry.rest.v2.resources.ErrorRes;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.ServletWebRequest;

import static org.assertj.core.api.Assertions.assertThat;

class ResponseExceptionHandlerTest {

    private final ResponseExceptionHandler handler = new ResponseExceptionHandler();

    @Test
    void whenErrorResIsBuiltWithConstructorThenTimestampIsSet() {
        // When
        ErrorRes error = new ErrorRes(400, "BadRequest", "message", "/path");

        // Then
        assertThat(error.getTimestamp()).isNotNull();
    }

    @Test
    void whenGitProviderAuthenticationFailsThenPathIsThePlainRequestUri() {
        // Given
        MockHttpServletRequest servletRequest = new MockHttpServletRequest("GET", "/api/v2/pp/registry/products/1/descriptor");
        servletRequest.setRemoteAddr("10.0.0.1");

        // When
        ResponseEntity<ErrorRes> response = handler.handleGitProviderAuthenticationException(
                new GitProviderAuthenticationException("bad credentials"), new ServletWebRequest(servletRequest));

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getPath()).isEqualTo("/api/v2/pp/registry/products/1/descriptor");
        assertThat(response.getBody().getTimestamp()).isNotNull();
    }

    @Test
    void whenRegistryApiExceptionIsHandledThenTimestampIsSet() {
        // Given
        MockHttpServletRequest servletRequest = new MockHttpServletRequest("PUT", "/api/v2/pp/registry/products/1/descriptor");

        // When
        ResponseEntity<Object> response = handler.handleRegistryApiException(
                new ResourceConflictException("conflict"), new ServletWebRequest(servletRequest));

        // Then
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody()).isInstanceOf(ErrorRes.class);
        ErrorRes body = (ErrorRes) response.getBody();
        assertThat(body.getTimestamp()).isNotNull();
        assertThat(body.getPath()).isEqualTo("/api/v2/pp/registry/products/1/descriptor");
    }
}
