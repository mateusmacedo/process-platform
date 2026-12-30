package dev.processplatform.process.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.BeforeEach;

import dev.processplatform.process.adapters.out.persistence.InMemoryConnectionSecrets;
import dev.processplatform.process.adapters.out.persistence.InMemoryConnections;
import dev.processplatform.process.adapters.out.persistence.InMemoryDefinitions;
import dev.processplatform.process.adapters.out.persistence.InMemoryDraftDocuments;
import dev.processplatform.process.adapters.out.persistence.InMemoryReceipts;
import dev.processplatform.process.adapters.out.persistence.InMemorySampleSets;
import dev.processplatform.process.adapters.out.persistence.InMemoryVersions;
import dev.processplatform.process.adapters.out.rest.AccessClient;
import io.quarkus.test.InjectMock;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;

/**
 * O que os testes das rotas dividem: a pessoa logada, as permissões que o
 * {@code access} responde e os fakes em memória, esvaziados a cada teste.
 */
abstract class ResourceTestBase {

  static final String WS = "/v1/workspaces/w-1";
  static final String PROCESSES = WS + "/processes";
  static final List<String> ALL = List.of("processes:read",
      "processes:create", "processes:update", "processes:publish");

  @InjectMock
  @RestClient
  AccessClient access;

  @Inject
  InMemoryDefinitions definitions;

  @Inject
  InMemoryDraftDocuments drafts;

  @Inject
  InMemoryVersions versions;

  @Inject
  InMemoryReceipts receipts;

  @Inject
  InMemoryConnections connections;

  @Inject
  InMemoryConnectionSecrets secrets;

  @Inject
  InMemorySampleSets sampleSets;

  @BeforeEach
  void startEmpty() {
    definitions.clear();
    drafts.clear();
    versions.clear();
    receipts.clear();
    connections.clear();
    secrets.clear();
    sampleSets.clear();
    grant(ALL);
  }

  void grant(List<String> permissions) {
    when(access.me(anyString())).thenReturn(Uni.createFrom()
        .item(new AccessClient.Me("p-ana", List.of(
            new AccessClient.JoinedWorkspace("w-1", permissions)))));
  }

  Response create(String name, String document) {
    return given().contentType(ContentType.JSON)
        .body(Map.of("name", name, "document",
            ProcessDocuments.toJson(document)))
        .post(PROCESSES);
  }

  String createdId(String name) {
    return create(name, Documents.VALID).then().statusCode(201).extract()
        .path("id");
  }

  String draftRevisionOf(String processId) {
    return given().get(PROCESSES + "/" + processId + "/draft").then()
        .statusCode(200).extract().path("revision.id");
  }

  Response publish(String processId, String revisionId, String key) {
    return given().header("Idempotency-Key", key)
        .header("If-Match", "\"" + revisionId + "\"")
        .post(PROCESSES + "/" + processId + "/versions");
  }
}
