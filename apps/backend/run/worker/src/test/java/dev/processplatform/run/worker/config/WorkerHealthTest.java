package dev.processplatform.run.worker.config;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class WorkerHealthTest {

  @Test
  void answersHealthWithTheWorkerReady() {
    given().when().get("/health").then().statusCode(200)
        .body("status", equalTo("UP"))
        .body("checks.find { it.name == 'worker' }.status", equalTo("UP"));
  }
}
