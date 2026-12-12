package com.example.fitnessclub.e2e;

import com.example.fitnessclub.exception.ApiMessages;
import com.example.fitnessclub.integration.PostgreSqlTestContainerConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.autoconfigure.AutoConfigureRestTestClient;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.client.RestTestClient;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureRestTestClient
@Import(PostgreSqlTestContainerConfiguration.class)
class WebErrorHandlingE2EIT {

    @Autowired
    private RestTestClient restTestClient;

    @Test
    void invalidPaginationReturnsBadRequestProblemDetail() {
        // Given
        // When
        restTestClient.get()
                .uri("/api/trainers?page=-1")
                .exchange()
                // Then
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.title").isEqualTo(ApiMessages.BAD_REQUEST_TITLE)
                .jsonPath("$.detail").isEqualTo(ApiMessages.INVALID_PAGINATION);

        restTestClient.get()
                .uri("/api/trainers?size=51")
                .exchange()
                .expectStatus().isBadRequest();
    }

    @Test
    void sortableTrainerPageUsesPageResponseDto() {
        // Given
        // When
        restTestClient.get()
                .uri("/api/trainers?sort=fullName,desc")
                .exchange()
                // Then
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.page").isEqualTo(0)
                .jsonPath("$.size").isEqualTo(20)
                .jsonPath("$.content").isArray();
    }

    @Test
    void invalidSortReturnsBadRequest() {
        // Given
        // When
        restTestClient.get()
                .uri("/api/trainers?sort=email,sideways")
                .exchange()
                // Then
                .expectStatus().isBadRequest();
    }

    @Test
    void invalidTrainerRequestReturnsFieldErrors() {
        // Given
        // When
        restTestClient.post()
                .uri("/api/trainers")
                .contentType(MediaType.APPLICATION_JSON)
                .body("""
                        {
                          "fullName": "",
                          "email": "not-an-email"
                        }
                        """)
                .exchange()
                // Then
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.title").isEqualTo(ApiMessages.VALIDATION_TITLE)
                .jsonPath("$.errors").isArray();
    }

    @Test
    void malformedJsonAndQueryTypeMismatchReturnBadRequest() {
        // Given
        // When
        restTestClient.post()
                .uri("/api/trainers")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{")
                .exchange()
                // Then
                .expectStatus().isBadRequest();

        restTestClient.get()
                .uri("/api/sessions?date=not-a-date")
                .exchange()
                .expectStatus().isBadRequest();
    }

    @Test
    void unknownRouteReturnsNotFoundProblemDetail() {
        // Given
        // When
        restTestClient.get()
                .uri("/api/unknown")
                .exchange()
                // Then
                .expectStatus().isNotFound()
                .expectBody()
                .jsonPath("$.title").isEqualTo(ApiMessages.NOT_FOUND_TITLE);
    }
}