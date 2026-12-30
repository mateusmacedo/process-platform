package dev.processplatform.process.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

import jakarta.inject.Inject;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import io.smallrye.mutiny.Uni;

import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.process.adapters.out.persistence.InMemoryPartners;
import dev.processplatform.process.adapters.out.rest.AccessClient;
import dev.processplatform.process.core.domain.model.PersonId;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.ProcessNames;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import dev.processplatform.tracing.fixtures.MeasureLines;

/** A chave de repetição em cada rota que grava (ADR 0032). */
@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class KeyedRequestsTest extends ResourceTestBase {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final String CONNECTIONS = WS + "/connections";
  private static final String PARTNERS = WS + "/partners";

  private final String key = "key-" + UUID.randomUUID();

  @Inject
  InMemoryPartners partners;

  @BeforeEach
  void manageTheWorkspace() {
    partners.clear();
    grant(managing());
  }

  private static List<String> managing() {
    List<String> permissions = new ArrayList<>(ALL);
    permissions.add("workspace:manage");
    return permissions;
  }

  /** Um pedido de gravação, sem a chave. */
  private record Call(String method, String path, Object body,
      String ifMatch) {

    Response send(String key) {
      RequestSpecification request = given()
          .noFiltersOfType(IdempotencyKeys.Header.class);
      if (key != null) {
        request.header(IdempotencyKeys.HEADER, key);
      }
      if (ifMatch != null) {
        request.header("If-Match", "\"" + ifMatch + "\"");
      }
      if (body != null) {
        request.contentType(ContentType.JSON).body(body);
      }
      return request.when().request(method, path);
    }
  }

  /**
   * O pedido, o mesmo pedido com outro corpo ou outro caminho e o status da
   * primeira resposta.
   */
  private record Scene(Call call, Call other, int status) {
  }

  private enum Write {
    CREATE_CONNECTION(test -> new Scene(
        new Call("POST", CONNECTIONS, connection("Pedidos"), null),
        new Call("POST", CONNECTIONS, connection("Clientes"), null), 201)),
    CHANGE_CONNECTION(test -> {
      String path = CONNECTIONS + "/" + connectionId("Pedidos");
      return new Scene(
          new Call("PATCH", path, Map.of("name", "Compras"), "1"),
          new Call("PATCH", path, Map.of("name", "Vendas"), "1"), 200);
    }),
    REMOVE_CONNECTION(test -> {
      String path = CONNECTIONS + "/" + connectionId("Pedidos");
      String other = CONNECTIONS + "/" + connectionId("Clientes");
      return new Scene(new Call("DELETE", path, null, "1"),
          new Call("DELETE", other, null, "1"), 204);
    }),
    CREATE_PARTNER(test -> new Scene(
        new Call("POST", PARTNERS, partner("Acme"), null),
        new Call("POST", PARTNERS, partner("Globex"), null), 201)),
    CHANGE_PARTNER(test -> {
      String path = PARTNERS + "/" + partnerId("Acme");
      return new Scene(new Call("PATCH", path, partner("Initech"), "1"),
          new Call("PATCH", path, partner("Umbrella"), "1"), 200);
    }),
    REMOVE_PARTNER(test -> {
      String path = PARTNERS + "/" + partnerId("Acme");
      String other = PARTNERS + "/" + partnerId("Globex");
      return new Scene(new Call("DELETE", path, null, "1"),
          new Call("DELETE", other, null, "1"), 204);
    }),
    CREATE_PROCESS(test -> new Scene(
        new Call("POST", PROCESSES, process("Admissão"), null),
        new Call("POST", PROCESSES, process("Contratação"), null), 201)),
    CHANGE_PROCESS(test -> {
      String path = PROCESSES + "/" + test.createdId("Admissão");
      return new Scene(
          new Call("PATCH", path, Map.of("name", "Compras"), "1"),
          new Call("PATCH", path, Map.of("name", "Vendas"), "1"), 200);
    }),
    ARCHIVE_PROCESS(test -> {
      String id = test.createdId("Admissão");
      String other = test.createdId("Contratação");
      return new Scene(
          new Call("POST", PROCESSES + "/" + id + "/archive", null, "1"),
          new Call("POST", PROCESSES + "/" + other + "/archive", null, "1"),
          200);
    }),
    RESTORE_PROCESS(test -> {
      String id = test.archivedId("Admissão");
      String other = test.archivedId("Contratação");
      return new Scene(
          new Call("POST", PROCESSES + "/" + id + "/restore", null, "2"),
          new Call("POST", PROCESSES + "/" + other + "/restore", null, "2"),
          200);
    }),
    DUPLICATE_PROCESS(test -> {
      String id = test.createdId("Admissão");
      String other = test.createdId("Contratação");
      return new Scene(
          new Call("POST", PROCESSES + "/" + id + "/duplicates", null, null),
          new Call("POST", PROCESSES + "/" + other + "/duplicates", null,
              null),
          201);
    }),
    SAVE_DRAFT(test -> {
      String id = test.createdId("Admissão");
      String path = PROCESSES + "/" + id + "/draft";
      String revision = test.draftRevisionOf(id);
      return new Scene(
          new Call("PUT", path, document(Documents.RENAMED), revision),
          new Call("PUT", path, document(Documents.VALID), revision), 200);
    }),
    PUBLISH_VERSION(test -> {
      String id = test.createdId("Admissão");
      String other = test.createdId("Contratação");
      return new Scene(
          new Call("POST", PROCESSES + "/" + id + "/versions", null,
              test.draftRevisionOf(id)),
          new Call("POST", PROCESSES + "/" + other + "/versions", null,
              test.draftRevisionOf(other)),
          201);
    }),
    DEACTIVATE_VERSION(test -> {
      String id = test.publishedId("Admissão");
      String other = test.publishedId("Contratação");
      return new Scene(
          new Call("POST",
              PROCESSES + "/" + id + "/versions/1/deactivation", null, null),
          new Call("POST",
              PROCESSES + "/" + other + "/versions/1/deactivation", null,
              null),
          204);
    });

    private final Function<KeyedRequestsTest, Scene> setUp;

    Write(Function<KeyedRequestsTest, Scene> setUp) {
      this.setUp = setUp;
    }
  }

  @ParameterizedTest
  @EnumSource(Write.class)
  void refusesTheWriteWithoutTheKeyAndChangesNothing(Write write) {
    Scene scene = write.setUp.apply(this);
    String before = state();

    scene.call().send(null).then().statusCode(400);

    assertEquals(before, state());
  }

  @ParameterizedTest
  @EnumSource(Write.class)
  void answersTheFirstResponseAgainWithoutASecondEffect(Write write) {
    Scene scene = write.setUp.apply(this);
    Response first = scene.call().send(key);
    first.then().statusCode(scene.status());
    String after = state();

    Response repeated = scene.call().send(key);

    assertAll(
        () -> assertEquals(first.statusCode(), repeated.statusCode()),
        () -> assertEquals(first.asString(), repeated.asString()),
        () -> assertEquals(first.header("ETag"), repeated.header("ETag")),
        () -> assertEquals(first.header("Location"),
            repeated.header("Location")),
        () -> assertEquals(after, state()));
  }

  @ParameterizedTest
  @EnumSource(Write.class)
  void refusesTheSameKeyForAnotherRequest(Write write) {
    Scene scene = write.setUp.apply(this);
    scene.call().send(key).then().statusCode(scene.status());
    String after = state();

    scene.other().send(key).then().statusCode(409).body("error.code",
        org.hamcrest.Matchers.equalTo("idempotency_key_reused"));

    assertEquals(after, state());
  }

  @ParameterizedTest
  @EnumSource(Write.class)
  void doesNotAnswerTheStoredResponseInAWorkspaceThatIsGone(Write write) {
    Scene scene = write.setUp.apply(this);
    scene.call().send(key).then().statusCode(scene.status());
    String after = state();
    leaveTheWorkspace();

    scene.call().send(key).then().statusCode(403);
    scene.call().send("new-" + key).then().statusCode(403);

    assertEquals(after, state());
  }

  @Test
  void createsAgainForAnotherPersonWithTheSameKey() {
    Call duplication = Write.DUPLICATE_PROCESS.setUp.apply(this).call();
    String first = duplication.send(key).then().statusCode(201).extract()
        .path("id");
    signInAs("p-bia");

    String second = duplication.send(key).then().statusCode(201).extract()
        .path("id");

    assertNotEquals(first, second);
  }

  @Test
  void runsTheRequestAgainAfterARefusalBecauseItLeftNoReceipt() {
    String id = createdId("Admissão");
    String path = PROCESSES + "/" + id;
    Map<String, Object> body = Map.of("name", "Compras");
    new Call("PATCH", path, body, "7").send(key).then().statusCode(412);

    new Call("PATCH", path, body, "1").send(key).then().statusCode(200);
  }

  @Test
  void answersTheReceiptSavedBeforeTheBodyWasPartOfTheHash() {
    String id = createdId("Admissão");
    String path = PROCESSES + "/" + id + "/duplicates";
    var copy = definitions.get(WORKSPACE, new ProcessId(id));
    receipts.storeLegacy(WORKSPACE, new PersonId("p-ana"),
        new IdempotencyKey(key), methodAndPathHash("POST", path), copy);

    new Call("POST", path, null, null).send(key).then().statusCode(201)
        .body("id", org.hamcrest.Matchers.equalTo(id));
  }

  @Test
  void keepsTheSecretOutOfTheStoredResultOfTheConnection() {
    Map<String, Object> body = ConnectionsResourceTest.authenticated("Pedidos");
    new Call("POST", CONNECTIONS, body, null).send(key).then()
        .statusCode(201);

    var receipt = receipts.stored(WORKSPACE, new PersonId("p-ana"),
        new IdempotencyKey(key));

    assertFalse(receipt.result().toString()
        .contains(ConnectionsResourceTest.TOKEN));
  }

  @Test
  void logsAndMeasuresTheRecognisedRepetition() {
    Call creation = Write.CREATE_PROCESS.setUp.apply(this).call();
    creation.send(key).then().statusCode(201);
    CapturedLog log = CapturedLog.start();
    try (MeasureLines measures = MeasureLines.capture()) {
      creation.send(key).then().statusCode(201);

      List<String> replayed = measures.of("ReplayedRequests");
      assertEquals(1, replayed.size());
      assertFalse(replayed.getFirst().contains(key), replayed.getFirst());
      assertTrue(log.text().contains("Request replayed operation="),
          log.text());
      assertFalse(log.text().contains(key) || log.text().contains("Admissão"),
          log.text());
    } finally {
      log.stop();
    }
  }

  private String archivedId(String name) {
    String id = createdId(name);
    given().header("If-Match", "\"1\"").post(PROCESSES + "/" + id + "/archive")
        .then().statusCode(200);
    return id;
  }

  private String publishedId(String name) {
    String id = createdId(name);
    publish(id, draftRevisionOf(id), "setup-" + UUID.randomUUID()).then()
        .statusCode(201);
    return id;
  }

  private void signInAs(String person) {
    when(access.me(anyString())).thenReturn(Uni.createFrom()
        .item(new AccessClient.Me(person, List.of(
            new AccessClient.JoinedWorkspace("w-1", managing())))));
  }

  private void leaveTheWorkspace() {
    when(access.me(anyString())).thenReturn(Uni.createFrom()
        .item(new AccessClient.Me("p-ana", List.of())));
  }

  /** Tudo o que uma gravação pode mudar, em texto. */
  private String state() {
    StringBuilder state = new StringBuilder();
    definitions.names(WORKSPACE).await().indefinitely().names()
        .stream().map(ProcessNames.Taken::id)
        .sorted(java.util.Comparator.comparing(ProcessId::value))
        .forEach(id -> state.append(definitions.get(WORKSPACE, id))
            .append(definitions.revisions(WORKSPACE, id).await()
                .indefinitely())
            .append(versions.list(WORKSPACE, id).await().indefinitely()));
    state.append(connections.list(WORKSPACE).await().indefinitely());
    state.append(partners.list(WORKSPACE).await().indefinitely());
    state.append("drafts=").append(drafts.size());
    state.append(" secrets=").append(secrets.size());
    return state.toString();
  }

  private static Map<String, Object> connection(String name) {
    return ConnectionsResourceTest.authenticated(name);
  }

  private static String connectionId(String name) {
    return ConnectionsResourceTest.createdId(connection(name));
  }

  private static Map<String, Object> partner(String name) {
    return PartnersResourceTest.partner("entity", name);
  }

  private static String partnerId(String name) {
    return PartnersResourceTest.createdId(partner(name));
  }

  private static Map<String, Object> document(String document) {
    return Map.of("document", ProcessDocuments.toJson(document));
  }

  private static Map<String, Object> process(String name) {
    return Map.of("name", name, "document",
        ProcessDocuments.toJson(Documents.VALID));
  }

  private static String methodAndPathHash(String method, String path) {
    try {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
          .digest((method + "\n" + path).getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException missing) {
      throw new IllegalStateException(missing);
    }
  }
}
