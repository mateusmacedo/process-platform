package dev.processplatform.task.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.tracing.fixtures.MeasureLines;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.ValidatableResponse;
import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.WebApplicationException;

/**
 * Atribuir a tarefa quando o {@code access} não diz se a pessoa participa do
 * workspace (entrada 59).
 */
@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class TaskAssignmentAccessFailureTest extends ResourceTestBase {

  @BeforeEach
  void storeATaskAndAllowAssigning() {
    tasks.put(WORKSPACE, claimedBy(store("token-1", "b-1", approvalForm(), 0),
        "p-ana"));
    grant(List.of("tasks:read", "tasks:assign"));
  }

  @Test
  void answersUnavailableWhenTheMembershipCannotBeAsked() {
    membershipFails(503);

    try (MeasureLines measures = MeasureLines.capture()) {
      assignToBruno().statusCode(503)
          .body("error.code", equalTo("access_unavailable"));

      assertEquals(1, measures.of("AccessUnavailable").size());
    }
    verify(access, times(2)).member(anyString(), eq("w-1"), eq("p-bruno"));
  }

  @Test
  void answersUnauthenticatedWhenTheAccessRefusesTheSession() {
    membershipFails(401);

    assignToBruno().statusCode(401)
        .body("error.code", equalTo("unauthenticated"));

    verify(access, times(1)).member(anyString(), eq("w-1"), eq("p-bruno"));
  }

  private void membershipFails(int status) {
    when(access.member(anyString(), eq("w-1"), eq("p-bruno"))).thenReturn(
        Uni.createFrom().failure(new WebApplicationException(status)));
  }

  private static ValidatableResponse assignToBruno() {
    return given().header("Idempotency-Key", "k-326").header("If-Match", "0")
        .contentType(ContentType.JSON)
        .body("{\"candidates\":[{\"kind\":\"person\",\"id\":\"p-bruno\"}]}")
        .when().post(TASKS + "/r-1.token-1/assignments").then();
  }
}
