package dev.processplatform.process.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.core.domain.model.DraftRevision;
import dev.processplatform.process.core.domain.model.DraftRevisionId;
import dev.processplatform.process.core.domain.model.GraphHash;
import dev.processplatform.process.core.domain.model.PersonId;
import dev.processplatform.process.core.domain.model.ProcessDefinition;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessSummary;
import dev.processplatform.process.core.domain.model.Revision;
import dev.processplatform.process.core.domain.model.StoredVersion;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.process.graph.domain.model.Graph;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;

/**
 * O client de máquina do {@code run} (ADR 0033): lê as versões publicadas com
 * o escopo de leitura, sem consultar o {@code access}, e recusa com 403 nas
 * outras rotas.
 */
@QuarkusTest
class MachineCallersTest extends ResourceTestBase {

  private static final String PROCESS = "p-buy";
  private static final String VERSIONS = PROCESSES + "/" + PROCESS
      + "/versions";
  private static final String CONNECTIONS = PROCESSES.replace("/processes",
      "/connections");
  private static final String CONNECTION = CONNECTIONS + "/c-absent";
  private static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");

  @BeforeEach
  void publishedVersion() throws Exception {
    WorkspaceId workspace = new WorkspaceId("w-1");
    ProcessId id = new ProcessId(PROCESS);
    PersonId ana = new PersonId("p-ana");
    Graph graph = ProcessDocuments
        .graphOf(new ObjectMapper().readTree(Documents.VALID));
    DraftRevision draft = new DraftRevision(new DraftRevisionId("r-1"), 1,
        ana, NOW, GraphHash.of(graph));
    ProcessDefinition definition = new ProcessDefinition(id, workspace,
        "Compras", null, false, 1, 0, new Revision(1));
    ProcessDefinition.Published published = definition.publish(draft, graph,
        Optional.empty(), ana, NOW);
    definitions.put(new ProcessSummary(published.definition(), draft, NOW));
    versions.put(workspace, id, new StoredVersion(published.version(),
        draft.id(), Documents.VALID));
  }

  @Test
  @TestSecurity(user = "run-client")
  @OidcSecurity(claims = {@Claim(key = "client_id", value = "machine-test"),
      @Claim(key = "scope",
          value = "process-platform-services/processes.read")})
  void readsAPublishedVersionWithoutAskingTheAccessService() {
    given().get(VERSIONS + "/1").then().statusCode(200)
        .body("number", equalTo(1)).body("active", equalTo(true))
        .body("processName", equalTo("Compras"))
        .body("document.version", equalTo(2));
    given().get(VERSIONS).then().statusCode(200).body("items", hasSize(1));

    verify(access, never()).me(anyString());
  }

  @Test
  @TestSecurity(user = "run-client")
  @OidcSecurity(claims = {@Claim(key = "client_id", value = "machine-test"),
      @Claim(key = "scope",
          value = "process-platform-services/processes.read")})
  void refusesTheMachineClientOnEveryOtherRoute() {
    given().header("Idempotency-Key", "k-1").header("If-Match", "\"r-1\"")
        .post(VERSIONS).then().statusCode(403)
        .body("error.code", equalTo("forbidden"));
    given().post(VERSIONS + "/1/deactivation").then().statusCode(403);
    given().get(PROCESSES + "/" + PROCESS).then().statusCode(403);
    given().contentType(ContentType.JSON)
        .body(Map.of("name", "Outro", "document",
            ProcessDocuments.toJson(Documents.VALID)))
        .post(PROCESSES).then().statusCode(403)
        .body("error.code", equalTo("forbidden"));

    verify(access, never()).me(anyString());
  }

  @Test
  @TestSecurity(user = "worker-client")
  @OidcSecurity(claims = {@Claim(key = "client_id", value = "worker-test"),
      @Claim(key = "scope",
          value = "process-platform-services/processes.read")})
  void letsTheActivityWorkerReadOnlyAConnection() {
    given().get(CONNECTION).then().statusCode(404)
        .body("error.code", equalTo("connection_not_found"));
    given().get(CONNECTIONS).then().statusCode(403);
    given().get(VERSIONS).then().statusCode(403);
    given().get(VERSIONS + "/1").then().statusCode(403)
        .body("error.code", equalTo("forbidden"));

    verify(access, never()).me(anyString());
  }

  @Test
  @TestSecurity(user = "run-client")
  @OidcSecurity(claims = {@Claim(key = "client_id", value = "machine-test"),
      @Claim(key = "scope", value = "process-platform-services/other.read")})
  void refusesTheMachineClientWithoutTheReadingScope() {
    given().get(VERSIONS + "/1").then().statusCode(403)
        .body("error.code", equalTo("forbidden"));
  }

  @Test
  @TestSecurity(user = "sub-ana")
  @OidcSecurity(claims = {@Claim(key = "client_id", value = "client-test")})
  void thePersonStillReadsThroughTheAccessService() {
    given().get(VERSIONS + "/1").then().statusCode(200)
        .body("processName", equalTo("Compras"));

    verify(access).me(anyString());
  }
}
