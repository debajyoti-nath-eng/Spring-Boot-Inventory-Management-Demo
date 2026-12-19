package com.example.inventory.integration;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.emptyOrNullString;

import io.restassured.http.ContentType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RestAssuredApiIT {

    @LocalServerPort
    private int port;

    @BeforeEach
    void setBaseUri() {
        io.restassured.RestAssured.baseURI = "http://localhost";
        io.restassured.RestAssured.port = port;
        io.restassured.RestAssured.basePath = "/api/v1";
    }

    @Test
    void listsProductsOverHttp() {
        given()
                .queryParam("size", 1)
        .when()
                .get("/products")
        .then()
                .statusCode(200)
                .contentType(ContentType.JSON)
                .header("X-Correlation-Id", not(emptyOrNullString()))
                .body("content.size()", org.hamcrest.Matchers.equalTo(1))
                .body("content[0].sku", not(emptyOrNullString()));
    }

    @Test
    void returnsProblemDetailForUnknownProduct() {
        given()
        .when()
                .get("/products/999999")
        .then()
                .statusCode(404)
                .contentType("application/problem+json")
                .body("type", org.hamcrest.Matchers.equalTo("urn:problem-type:not-found"));
    }
}
