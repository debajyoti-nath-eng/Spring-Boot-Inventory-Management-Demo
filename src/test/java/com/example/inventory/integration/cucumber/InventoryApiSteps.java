package com.example.inventory.integration.cucumber;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import io.restassured.response.Response;
import org.springframework.boot.test.web.server.LocalServerPort;

public class InventoryApiSteps {

    @LocalServerPort
    private int port;

    private Response response;

    @Given("the inventory API is running")
    public void theInventoryApiIsRunning() {
        assertThat(port).isPositive();
    }

    @When("I request the first page of products")
    public void iRequestTheFirstPageOfProducts() {
        response = given()
                .port(port)
                .queryParam("size", 1)
                .when()
                .get("http://localhost/api/v1/products");
    }

    @Then("the response contains one product")
    public void theResponseContainsOneProduct() {
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.jsonPath().getList("content")).hasSize(1);
        assertThat(response.jsonPath().getString("content[0].sku")).isNotBlank();
    }
}
