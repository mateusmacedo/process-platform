package dev.processplatform.process.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInfo;

import dev.processplatform.process.adapters.out.contract.ContractFiles;
import dev.processplatform.process.adapters.out.persistence.InMemoryPartners;
import dev.processplatform.process.core.domain.model.ContractFile;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import jakarta.inject.Inject;

/**
 * Cada resposta de sucesso (34 com corpo, 4 de 204) e uma amostra por status
 * de erro, conferidas contra o contrato versionado fechado em memória
 * ({@link OpenApiContract}). O {@link Covers} diz a operação de cada teste de
 * sucesso, e o {@code OpenApiContractTest} confere que nenhuma ficou de fora.
 */
@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class OpenApiResponsesTest extends ResourceTestBase {

  /** A operação do contrato que o teste de sucesso confere. */
  @Retention(RetentionPolicy.RUNTIME)
  @Target(ElementType.METHOD)
  @interface Covers {

    String value();
  }

  private static final String CONNECTIONS = ConnectionsResourceTest.CONNECTIONS;

  private static OpenApiContract contract;

  @Inject
  InMemoryPartners partners;

  private String operation;

  @BeforeAll
  static void readTheVersionedContract() throws IOException {
    contract = OpenApiContract.versioned();
  }

  @BeforeEach
  void rememberTheOperationAndManageTheWorkspace(TestInfo info) {
    operation = info.getTestMethod().map(method -> method.getAnnotation(
        Covers.class)).map(Covers::value).orElse(null);
    List<String> managing = new ArrayList<>(ALL);
    managing.add("workspace:manage");
    grant(managing);
    partners.clear();
  }

  private static String process(String id) {
    return PROCESSES + "/" + id;
  }

  private static Map<String, Object> draftBody(String document) {
    return Map.of("document", ProcessDocuments.toJson(document));
  }

  private static Response saveDraft(String id, String revision,
      String document) {
    return given().contentType(ContentType.JSON)
        .header("If-Match", "\"" + revision + "\"").body(draftBody(document))
        .put(process(id) + "/draft");
  }

  private static Response simulate(String id, List<?> answers) {
    return given().contentType(ContentType.JSON)
        .body(Map.of("document", ProcessDocuments.toJson(Documents.VALID),
            "input", Map.of(), "answers", answers))
        .post(process(id) + "/simulations");
  }

  private static Map<String, Object> sampleSetBody() {
    return Map.of("name", "Contrato", "input", Map.of(), "answers", List.of());
  }

  private static Response createSampleSet(String id) {
    return given().contentType(ContentType.JSON).body(sampleSetBody())
        .post(process(id) + "/sample-sets");
  }

  private static void assertSimulationIs(Response response, String status,
      boolean finished) {
    assertEquals(status, response.jsonPath().getString("status"),
        response.asString());
    assertEquals(finished, response.jsonPath().getBoolean("finished"),
        response.asString());
  }

  private void succeeds(Response response) throws IOException {
    assertEquals(2, response.statusCode() / 100, response.asString());
    conforms(operation, response.statusCode(), response);
  }

  private void conforms(String covered, int status, Response response)
      throws IOException {
    assertEquals(status, response.statusCode(), response.asString());
    assertTrue(contract.declares(covered, status),
        () -> covered + " does not declare " + status);
    if (!contract.declaresBody(covered, status)) {
      assertEquals("", response.asString());
      return;
    }
    assertTrue(response.contentType().startsWith("application/json"),
        () -> covered + " " + status + " answered " + response.contentType());
    List<String> refusals = contract.refusals(covered, status,
        response.asString());
    assertTrue(refusals.isEmpty(), () -> covered + " " + status
        + " diverges from the contract: " + refusals + " in "
        + response.asString());
  }

  @Test
  @Covers("GET /v1/workspaces/{workspaceId}/activity-types")
  void answersTheActivityTypesAsTheContractDeclares() throws IOException {
    succeeds(given().get(WS + "/activity-types"));
  }

  @Test
  @Covers("GET /v1/workspaces/{workspaceId}/node-types")
  void answersTheNodeTypesAsTheContractDeclares() throws IOException {
    succeeds(given().get(WS + "/node-types"));
  }

  @Test
  @Covers("POST /v1/workspaces/{workspaceId}/schema-conversions")
  void answersTheConvertedSchemaAsTheContractDeclares() throws IOException {
    succeeds(SchemaConversionsResourceTest
        .convert(SchemaConversionsResourceTest.ORDER));
  }

  @Test
  @Covers("POST /v1/workspaces/{workspaceId}/connections")
  void answersTheCreatedConnectionAsTheContractDeclares()
      throws IOException {
    succeeds(ConnectionsResourceTest
        .post(ConnectionsResourceTest.authenticated("Pedidos")));
  }

  @Test
  @Covers("GET /v1/workspaces/{workspaceId}/connections")
  void answersTheConnectionsAsTheContractDeclares() throws IOException {
    ConnectionsResourceTest.createdId(
        ConnectionsResourceTest.authenticated("Pedidos"));

    succeeds(given().get(CONNECTIONS));
  }

  @Test
  @Covers("GET /v1/workspaces/{workspaceId}/connections/{connectionId}")
  void answersTheConnectionAsTheContractDeclares() throws IOException {
    String id = ConnectionsResourceTest.createdId(
        ConnectionsResourceTest.authenticated("Pedidos"));

    succeeds(given().get(CONNECTIONS + "/" + id));
  }

  @Test
  @Covers("PATCH /v1/workspaces/{workspaceId}/connections/{connectionId}")
  void answersTheChangedConnectionAsTheContractDeclares()
      throws IOException {
    String id = ConnectionsResourceTest.createdId(
        ConnectionsResourceTest.authenticated("Pedidos"));

    succeeds(ConnectionsResourceTest.patch(id,
        Map.of("name", "Pedidos novos", "capacity", 9)));
  }

  @Test
  @Covers("DELETE /v1/workspaces/{workspaceId}/connections/{connectionId}")
  void answersTheRemovedConnectionWithoutABody() throws IOException {
    String id = ConnectionsResourceTest
        .createdId(ConnectionsResourceTest.http("Pedidos"));

    succeeds(ConnectionsResourceTest.delete(id));
  }

  @Test
  @Covers("POST /v1/workspaces/{workspaceId}/partners")
  void answersTheCreatedPartnerAsTheContractDeclares() throws IOException {
    succeeds(PartnersResourceTest
        .post(PartnersResourceTest.complete("entity", "Acme")));
  }

  @Test
  @Covers("GET /v1/workspaces/{workspaceId}/partners")
  void answersThePartnersAsTheContractDeclares() throws IOException {
    PartnersResourceTest
        .createdId(PartnersResourceTest.complete("role", "Banco"));

    succeeds(given().get(PartnersResourceTest.PARTNERS));
  }

  @Test
  @Covers("GET /v1/workspaces/{workspaceId}/partners/{partnerId}")
  void answersThePartnerAsTheContractDeclares() throws IOException {
    String id = PartnersResourceTest
        .createdId(PartnersResourceTest.partner("role", "Banco"));

    succeeds(given().get(PartnersResourceTest.PARTNERS + "/" + id));
  }

  @Test
  @Covers("PATCH /v1/workspaces/{workspaceId}/partners/{partnerId}")
  void answersTheChangedPartnerAsTheContractDeclares() throws IOException {
    String id = PartnersResourceTest
        .createdId(PartnersResourceTest.partner("entity", "Acme"));

    succeeds(PartnersResourceTest.patch(id, 1,
        Map.of("name", "Acme Papéis", "description", "Imprime")));
  }

  @Test
  @Covers("DELETE /v1/workspaces/{workspaceId}/partners/{partnerId}")
  void answersTheRemovedPartnerWithoutABody() throws IOException {
    String id = PartnersResourceTest
        .createdId(PartnersResourceTest.partner("entity", "Acme"));

    succeeds(PartnersResourceTest.delete(id, 1));
  }

  @Test
  @Covers("POST /v1/workspaces/{workspaceId}/processes")
  void answersTheCreatedProcessAsTheContractDeclares() throws IOException {
    succeeds(create("Admissão", Documents.VALID));
  }

  @Test
  @Covers("GET /v1/workspaces/{workspaceId}/processes")
  void answersTheProcessesAsTheContractDeclares() throws IOException {
    createdId("Admissão");

    succeeds(given().get(PROCESSES));
  }

  @Test
  @Covers("GET /v1/workspaces/{workspaceId}/processes/{processId}")
  void answersTheProcessAsTheContractDeclares() throws IOException {
    String id = createdId("Admissão");

    succeeds(given().get(process(id)));
  }

  @Test
  @Covers("PATCH /v1/workspaces/{workspaceId}/processes/{processId}")
  void answersTheChangedProcessAsTheContractDeclares() throws IOException {
    String id = createdId("Admissão");

    succeeds(given().contentType(ContentType.JSON).header("If-Match", "\"1\"")
        .body(Map.of("name", "Contratação", "description", "Novo"))
        .patch(process(id)));
  }

  @Test
  @Covers("POST /v1/workspaces/{workspaceId}/processes/{processId}/archive")
  void answersTheArchivedProcessAsTheContractDeclares() throws IOException {
    String id = createdId("Admissão");

    succeeds(given().header("If-Match", "\"1\"")
        .post(process(id) + "/archive"));
  }

  @Test
  @Covers("POST /v1/workspaces/{workspaceId}/processes/{processId}/restore")
  void answersTheRestoredProcessAsTheContractDeclares() throws IOException {
    String id = createdId("Admissão");
    given().header("If-Match", "\"1\"").post(process(id) + "/archive").then()
        .statusCode(200);

    succeeds(given().header("If-Match", "\"2\"")
        .post(process(id) + "/restore"));
  }

  @Test
  @Covers("POST /v1/workspaces/{workspaceId}/processes/{processId}/duplicates")
  void answersTheDuplicatedProcessAsTheContractDeclares()
      throws IOException {
    String id = createdId("Admissão");

    succeeds(given().header("Idempotency-Key", "k-1")
        .post(process(id) + "/duplicates"));
  }

  @Test
  @Covers("GET /v1/workspaces/{workspaceId}/processes/{processId}/draft")
  void answersTheDraftAsTheContractDeclares() throws IOException {
    String id = createdId("Admissão");

    succeeds(given().get(process(id) + "/draft"));
  }

  @Test
  @Covers("PUT /v1/workspaces/{workspaceId}/processes/{processId}/draft")
  void answersTheSavedDraftAsTheContractDeclares() throws IOException {
    String id = createdId("Admissão");

    succeeds(saveDraft(id, draftRevisionOf(id), Documents.RENAMED));
  }

  @Test
  @Covers("GET /v1/workspaces/{workspaceId}/processes/{processId}/draft/revisions")
  void answersTheRevisionsAsTheContractDeclares() throws IOException {
    String id = createdId("Admissão");
    saveDraft(id, draftRevisionOf(id), Documents.RENAMED).then()
        .statusCode(200);

    succeeds(given().get(process(id) + "/draft/revisions"));
  }

  @Test
  @Covers("GET /v1/workspaces/{workspaceId}/processes/{processId}/draft/revisions/{number}")
  void answersTheRevisionAsTheContractDeclares() throws IOException {
    String id = createdId("Admissão");

    succeeds(given().get(process(id) + "/draft/revisions/1"));
  }

  @Test
  @Covers("POST /v1/workspaces/{workspaceId}/processes/{processId}/draft/revisions/{number}/restore")
  void answersTheRestoredRevisionAsTheContractDeclares() throws IOException {
    String id = createdId("Admissão");

    succeeds(given().header("If-Match", "\"" + draftRevisionOf(id) + "\"")
        .post(process(id) + "/draft/revisions/1/restore"));
  }

  @Test
  @Covers("GET /v1/workspaces/{workspaceId}/processes/{processId}/sample-sets")
  void answersTheSampleSetsAsTheContractDeclares() throws IOException {
    String id = createdId("Admissão");
    createSampleSet(id).then().statusCode(201);

    succeeds(given().get(process(id) + "/sample-sets"));
  }

  @Test
  @Covers("POST /v1/workspaces/{workspaceId}/processes/{processId}/sample-sets")
  void answersTheCreatedSampleSetAsTheContractDeclares() throws IOException {
    String id = createdId("Admissão");

    succeeds(createSampleSet(id));
  }

  @Test
  @Covers("GET /v1/workspaces/{workspaceId}/processes/{processId}/sample-sets/{sampleSetId}")
  void answersTheSampleSetAsTheContractDeclares() throws IOException {
    String id = createdId("Admissão");
    String set = createSampleSet(id).jsonPath().getString("sampleSetId");

    succeeds(given().get(process(id) + "/sample-sets/" + set));
  }

  @Test
  @Covers("PUT /v1/workspaces/{workspaceId}/processes/{processId}/sample-sets/{sampleSetId}")
  void answersTheChangedSampleSetAsTheContractDeclares() throws IOException {
    String id = createdId("Admissão");
    String set = createSampleSet(id).jsonPath().getString("sampleSetId");

    succeeds(given().contentType(ContentType.JSON)
        .header("If-Match", "\"1\"").body(sampleSetBody())
        .put(process(id) + "/sample-sets/" + set));
  }

  @Test
  @Covers("DELETE /v1/workspaces/{workspaceId}/processes/{processId}/sample-sets/{sampleSetId}")
  void answersTheRemovedSampleSetWithoutABody() throws IOException {
    String id = createdId("Admissão");
    String set = createSampleSet(id).jsonPath().getString("sampleSetId");

    succeeds(given().header("If-Match", "\"1\"")
        .delete(process(id) + "/sample-sets/" + set));
  }

  @Test
  @Covers("POST /v1/workspaces/{workspaceId}/processes/{processId}/validations")
  void answersTheValidationAsTheContractDeclares() throws IOException {
    String id = createdId("Admissão");

    succeeds(given().contentType(ContentType.JSON)
        .body(draftBody(Documents.INVALID))
        .post(process(id) + "/validations"));
  }

  @Test
  @Covers("POST /v1/workspaces/{workspaceId}/processes/{processId}/contract-readings")
  void answersTheContractAsTheContractDeclares() throws IOException {
    String id = createdId("Admissão");

    succeeds(ContractReadingsResourceTest.read(id, "contract",
        ContractFiles.YAML_30, List.of()));
    succeeds(ContractReadingsResourceTest.read(id, "contract",
        ContractFiles.YAML_30, List.of(ContractFiles.RESERVE)));
  }

  @Test
  void answersTheFileThatIsTooLargeAsTheContractDeclares()
      throws IOException {
    String content = "a".repeat(ContractFile.MAX_BYTES + 1);

    conforms(
        "POST /v1/workspaces/{workspaceId}/processes/{processId}/contract-readings",
        413, ContractReadingsResourceTest.read(createdId("Admissão"),
            "contract", content, List.of()));
  }

  @Test
  @Covers("GET /v1/workspaces/{workspaceId}/processes/{processId}/comparisons")
  void answersTheComparisonAsTheContractDeclares() throws IOException {
    String id = createdId("Admissão");
    String first = draftRevisionOf(id);
    publish(id, first, "k-1").then().statusCode(201);
    saveDraft(id, first, Documents.RENAMED).then().statusCode(200);

    succeeds(given().queryParam("from", "1").queryParam("to", "draft")
        .get(process(id) + "/comparisons"));
  }

  @Test
  @Covers("POST /v1/workspaces/{workspaceId}/processes/{processId}/simulations")
  void answersTheSimulationStoppedAtAStepAsTheContractDeclares()
      throws IOException {
    String id = createdId("Admissão");
    Response stopped = simulate(id, List.of());

    assertSimulationIs(stopped, "running", false);
    succeeds(stopped);
  }

  @Test
  @Covers("POST /v1/workspaces/{workspaceId}/processes/{processId}/simulations")
  void answersTheFinishedSimulationAsTheContractDeclares()
      throws IOException {
    String id = createdId("Admissão");
    Map<String, Object> complete = Map.of("type", "complete", "step",
        "task-1", "values", Map.of(), "note", "ok");
    Response finished = simulate(id, List.of(complete));

    assertSimulationIs(finished, "completed", true);
    succeeds(finished);
  }

  @Test
  @Covers("POST /v1/workspaces/{workspaceId}/processes/{processId}/versions")
  void answersThePublishedVersionAsTheContractDeclares() throws IOException {
    String id = createdId("Admissão");

    succeeds(publish(id, draftRevisionOf(id), "k-1"));
  }

  @Test
  @Covers("GET /v1/workspaces/{workspaceId}/processes/{processId}/versions")
  void answersTheVersionsAsTheContractDeclares() throws IOException {
    String id = createdId("Admissão");
    publish(id, draftRevisionOf(id), "k-1").then().statusCode(201);

    succeeds(given().get(process(id) + "/versions"));
  }

  @Test
  @Covers("GET /v1/workspaces/{workspaceId}/processes/{processId}/versions/{number}")
  void answersTheVersionAsTheContractDeclares() throws IOException {
    String id = createdId("Admissão");
    publish(id, draftRevisionOf(id), "k-1").then().statusCode(201);

    succeeds(given().get(process(id) + "/versions/1"));
  }

  @Test
  @Covers("POST /v1/workspaces/{workspaceId}/processes/{processId}/versions/{number}/deactivation")
  void answersTheDeactivatedVersionWithoutABody() throws IOException {
    String id = createdId("Admissão");
    publish(id, draftRevisionOf(id), "k-1").then().statusCode(201);

    succeeds(given().post(process(id) + "/versions/1/deactivation"));
  }

  @Test
  void answersTheInvalidInputAsTheContractDeclares() throws IOException {
    Response refused = given().contentType(ContentType.JSON)
        .body(Map.of("name", "Admissão")).post(PROCESSES);

    conforms("POST /v1/workspaces/{workspaceId}/processes", 400, refused);
  }

  @Test
  void answersTheMissingPermissionAsTheContractDeclares()
      throws IOException {
    String id = createdId("Admissão");
    String revision = draftRevisionOf(id);
    grant(List.of("processes:read"));

    conforms("PUT /v1/workspaces/{workspaceId}/processes/{processId}/draft",
        403, saveDraft(id, revision, Documents.RENAMED));
  }

  @Test
  void answersTheMissingProcessAsTheContractDeclares() throws IOException {
    conforms("GET /v1/workspaces/{workspaceId}/processes/{processId}", 404,
        given().get(process("p-9")));
  }

  @Test
  void answersTheReusedKeyAsTheContractDeclares() throws IOException {
    String id = createdId("Admissão");
    String other = createdId("Contratação");
    given().header("Idempotency-Key", "k-1")
        .post(process(id) + "/duplicates").then().statusCode(201);

    conforms(
        "POST /v1/workspaces/{workspaceId}/processes/{processId}/duplicates",
        409, given().header("Idempotency-Key", "k-1")
            .post(process(other) + "/duplicates"));
  }

  @Test
  void answersThePartnerInUseAsTheContractDeclares() throws IOException {
    String company = PartnersResourceTest
        .createdId(PartnersResourceTest.partner("entity", "Acme"));
    String role = PartnersResourceTest
        .createdId(PartnersResourceTest.partner("role", "Fornecedor"));
    String id = create("Comprar",
        Documents.collaborating(company, role, "task-1")).then()
        .statusCode(201).extract().path("id");
    publish(id, draftRevisionOf(id), "k-1").then().statusCode(201);

    conforms("GET /v1/workspaces/{workspaceId}/partners/{partnerId}", 200,
        given().get(PartnersResourceTest.PARTNERS + "/" + company));
    conforms("DELETE /v1/workspaces/{workspaceId}/partners/{partnerId}", 409,
        PartnersResourceTest.delete(company, 1));
  }

  @Test
  void answersTheStaleRevisionAsTheContractDeclares() throws IOException {
    String id = createdId("Admissão");
    String first = draftRevisionOf(id);
    saveDraft(id, first, Documents.RENAMED).then().statusCode(200);

    conforms("PUT /v1/workspaces/{workspaceId}/processes/{processId}/draft",
        412, saveDraft(id, first, Documents.VALID));
  }

  @Test
  void answersTheGraphWithErrorsAsTheContractDeclares() throws IOException {
    String id = create("Solta", Documents.INVALID).then().statusCode(201)
        .extract().path("id");

    conforms(
        "POST /v1/workspaces/{workspaceId}/processes/{processId}/versions",
        422, publish(id, draftRevisionOf(id), "k-1"));
  }

  @Test
  void answersTheDestinationThatDoesNotServeTheTypeAsTheContractDeclares()
      throws IOException {
    Map<String, Object> local = ConnectionsResourceTest.http("Local");
    local.put("destination", "ftp://example.com");

    conforms("POST /v1/workspaces/{workspaceId}/connections", 422,
        ConnectionsResourceTest.post(local));
  }

  @Test
  void answersTheMissingPreconditionAsTheContractDeclares()
      throws IOException {
    String id = createdId("Admissão");

    conforms("PUT /v1/workspaces/{workspaceId}/processes/{processId}/draft",
        428, given().contentType(ContentType.JSON)
            .body(draftBody(Documents.RENAMED)).put(process(id) + "/draft"));
  }

  @Test
  void answersTheUnexpectedFailureAsTheContractDeclares()
      throws IOException {
    partners.failNextList();

    conforms("GET /v1/workspaces/{workspaceId}/partners", 500,
        given().get(WS + "/partners"));
  }
}
