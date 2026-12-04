package com.chubb.apac.policy;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class PolicyOverviewBffApplicationIT {

    @Autowired
    private TestRestTemplate restTemplate;

    @Test
    void should_reportHealthUp_when_applicationStarts() {
        ResponseEntity<String> response = restTemplate.getForEntity("/actuator/health", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).contains("\"status\":\"UP\"");
    }

    @Test
    void should_serveStaticOpenApiContract() {
        ResponseEntity<String> response = restTemplate.getForEntity("/openapi/policies-api.yaml", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).contains("openapi: 3.0.3", "/api/v1/policies/summary");
    }

    @Test
    void should_serveSwaggerUi() {
        ResponseEntity<String> response = restTemplate.getForEntity("/swagger-ui/index.html", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    }

    @Test
    void should_pointSwaggerUiAtStaticContract() {
        ResponseEntity<String> response = restTemplate.getForEntity("/v3/api-docs/swagger-config", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).contains("\"url\":\"/openapi/policies-api.yaml\"");
    }
}
