package dev.processplatform.run.worker.adapters.out.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;

import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.PublishedVersion;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.worker.FlociProfile;
import io.quarkus.oidc.client.OidcClient;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;

/**
 * O token do client de máquina do {@code run}, com o segredo lido do Secrets
 * Manager, lê as versões no {@code process} do Floci, e a rota de escrita o
 * recusa (ADR 0033). O token nunca vai para o log.
 */
@QuarkusTest
@TestProfile(FlociProfile.class)
@Tag("floci")
class FlociMachineTokenTest {

  private static final Duration WAIT = Duration.ofSeconds(30);

  @Inject
  ProcessApi process;

  @Inject
  OidcClient oidc;

  @ConfigProperty(name = "quarkus.rest-client.process.url")
  String processUrl;

  private static String workspace() {
    return System.getenv("PROVE_WORKSPACE_ID");
  }

  private static String processId() {
    return System.getenv("PROVE_PROCESS_ID");
  }

  @Test
  void readsThePublishedVersionsWithTheMachineCredential() {
    PublishedVersion active = process.find(new WorkspaceId(workspace()),
        new ProcessRef(processId(), 1), "corr-1").await().atMost(WAIT);
    PublishedVersion deactivated = process.find(new WorkspaceId(workspace()),
        new ProcessRef(processId(), 2), "corr-1").await().atMost(WAIT);

    assertTrue(active.active());
    assertEquals("Prova do run", active.processName());
    assertFalse(deactivated.active());
  }

  @Test
  void aWriteRouteOfTheProcessRefusesTheMachineToken() {
    String token = oidc.getTokens().await().atMost(WAIT).getAccessToken();
    String versions = processUrl + "/v1/workspaces/" + workspace()
        + "/processes/" + processId() + "/versions";

    given().header("Authorization", "Bearer " + token).get(versions + "/1")
        .then().statusCode(200).body("number", equalTo(1));
    given().header("Authorization", "Bearer " + token)
        .header("Idempotency-Key", "prove-machine-write")
        .header("If-Match", "\"r-1\"").post(versions).then().statusCode(403)
        .body("error.code", equalTo("forbidden"));
    given().header("Authorization", "Bearer " + token)
        .post(versions + "/1/deactivation").then().statusCode(403);
  }
}
