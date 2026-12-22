package dev.processplatform.process.adapters.out.persistence;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import dev.processplatform.process.adapters.in.rest.Documents;
import dev.processplatform.process.adapters.out.rest.AccessClient;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;
import io.smallrye.mutiny.Uni;

/**
 * O rascunho e a publicação gravando de verdade na tabela e no bucket do
 * Floci: duas revisões gravadas, a terceira sobre a revisão velha recusada, o
 * histórico listado, e as disputas pela mesma revisão resolvidas pelas
 * condições da transação (ADR 0039). Roda pela task {@code flociTest}, com o
 * Floci no ar.
 */
@QuarkusTest
@TestProfile(FlociProfile.class)
@Tag("floci")
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class FlociDraftTest {

  private static final String WS = "/v1/workspaces/w-floci";
  private static final ObjectMapper JSON = new ObjectMapper();

  @InjectMock
  @RestClient
  AccessClient access;

  @BeforeEach
  void grantEverything() {
    when(access.me(anyString())).thenReturn(Uni.createFrom()
        .item(new AccessClient.Me("p-ana", List.of(
            new AccessClient.JoinedWorkspace("w-floci", List.of(
                "processes:read", "processes:create", "processes:update",
                "processes:publish"))))));
  }

  private static String uniqueName() {
    return "Floci " + UUID.randomUUID();
  }

  private static Map<String, Object> document(String json) throws Exception {
    return Map.of("document", JSON.readTree(json));
  }

  private static String create() throws Exception {
    Map<String, Object> body = Map.of("name", uniqueName(), "document",
        JSON.readTree(Documents.VALID));
    return given().contentType(ContentType.JSON).body(body)
        .post(WS + "/processes").then().statusCode(201).extract().path("id");
  }

  private static String revisionOf(String id) {
    return given().get(WS + "/processes/" + id + "/draft").then()
        .statusCode(200).extract().path("revision.id");
  }

  private static int putDraft(String id, String revision, String json)
      throws Exception {
    return given().contentType(ContentType.JSON)
        .header("If-Match", "\"" + revision + "\"").body(document(json))
        .put(WS + "/processes/" + id + "/draft").then().extract()
        .statusCode();
  }

  private static int publish(String id, String revision, String key) {
    return given().header("Idempotency-Key", key)
        .header("If-Match", "\"" + revision + "\"")
        .post(WS + "/processes/" + id + "/versions").then().extract()
        .statusCode();
  }

  @Test
  void writesTwoRevisionsRefusesTheStaleOneAndListsTheHistory()
      throws Exception {
    String id = create();
    String first = revisionOf(id);

    putDraft(id, first, Documents.RENAMED);
    int third = putDraft(id, first, Documents.VALID);

    org.junit.jupiter.api.Assertions.assertEquals(412, third);
    given().get(WS + "/processes/" + id + "/draft/revisions").then()
        .statusCode(200).body("items", hasSize(2))
        .body("items[0].number", equalTo(2))
        .body("items[1].number", equalTo(1))
        .body("items[1].id", equalTo(first));
    given().get(WS + "/processes/" + id + "/draft").then().statusCode(200)
        .body("document.graph.nodes[1].data.label", equalTo("Triagem"));
  }

  @Test
  void letsOneOfTwoSimultaneousSavesWin() throws Exception {
    String id = create();
    String revision = revisionOf(id);

    List<Integer> statuses = concurrently(
        () -> putDraft(id, revision, Documents.RENAMED),
        () -> putDraft(id, revision, Documents.RENAMED));

    org.junit.jupiter.api.Assertions.assertEquals(List.of(200, 412),
        statuses.stream().sorted().toList());
  }

  @Test
  void publishesOneVersionWhenTwoPeoplePublishTheSameRevision()
      throws Exception {
    String id = create();
    String revision = revisionOf(id);

    List<Integer> statuses = concurrently(
        () -> publish(id, revision, "k-" + UUID.randomUUID()),
        () -> publish(id, revision, "k-" + UUID.randomUUID()));

    org.junit.jupiter.api.Assertions.assertEquals(List.of(201, 409),
        statuses.stream().sorted().toList());
    given().get(WS + "/processes/" + id + "/versions").then()
        .body("items", hasSize(1));
  }

  @Test
  void answersTheSameVersionToARepeatedPublicationAndReadsItsGraph()
      throws Exception {
    String id = create();
    String revision = revisionOf(id);
    String key = "k-" + UUID.randomUUID();

    org.junit.jupiter.api.Assertions.assertEquals(201,
        publish(id, revision, key));
    org.junit.jupiter.api.Assertions.assertEquals(201,
        publish(id, revision, key));

    given().get(WS + "/processes/" + id + "/versions/1").then()
        .statusCode(200).body("number", equalTo(1))
        .body("sourceRevision", equalTo(revision))
        .body("document.graph.nodes", hasSize(3));
  }

  @Test
  void duplicatesOnceForTheSameKeyAndRenamesTheCopy() throws Exception {
    String id = create();
    String key = "k-" + UUID.randomUUID();

    String copy = given().header("Idempotency-Key", key)
        .post(WS + "/processes/" + id + "/duplicates").then().statusCode(201)
        .extract().path("id");
    given().header("Idempotency-Key", key)
        .post(WS + "/processes/" + id + "/duplicates").then().statusCode(201)
        .body("id", equalTo(copy));

    given().get(WS + "/processes/" + copy + "/draft").then().statusCode(200)
        .body("revision.number", equalTo(1));
  }

  private static List<Integer> concurrently(
      java.util.concurrent.Callable<Integer> first,
      java.util.concurrent.Callable<Integer> second) throws Exception {
    ExecutorService pool = Executors.newFixedThreadPool(2);
    try {
      CompletableFuture<Void> go = new CompletableFuture<>();
      Future<Integer> one = pool.submit(() -> {
        go.join();
        return first.call();
      });
      Future<Integer> two = pool.submit(() -> {
        go.join();
        return second.call();
      });
      go.complete(null);
      return List.of(one.get(), two.get());
    } finally {
      pool.shutdownNow();
    }
  }
}
