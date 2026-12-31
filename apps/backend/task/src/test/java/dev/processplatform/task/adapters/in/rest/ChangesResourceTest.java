package dev.processplatform.task.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasKey;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.outbox.ChangeFeed;
import dev.processplatform.outbox.ChangeLog;
import dev.processplatform.task.adapters.out.persistence.InMemoryChanges;
import dev.processplatform.task.adapters.out.rest.AccessClient;
import dev.processplatform.task.core.domain.model.ChangeScope;
import dev.processplatform.task.core.domain.model.ResourceChange;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import io.quarkus.test.InjectMock;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;

/**
 * O registro de mudanças do workspace w-1: com o relógio de verdade, as
 * mudanças gravadas há um minuto já passaram da margem, e a de agora não.
 */
@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class ChangesResourceTest {

  private static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  private static final String CHANGES = "/v1/workspaces/w-1/changes";
  private static final ChangeScope SCOPE = new ChangeScope(Optional.empty(),
      Optional.of("c-1"),
      Optional.of("r-1"), Optional.of("r-1.token-1"));

  @Inject
  InMemoryChanges changes;

  @InjectMock
  @RestClient
  AccessClient access;

  @BeforeEach
  void startEmpty() {
    changes.clear();
    grant("tasks:read", "tasks:assign");
  }

  private void grant(String... permissions) {
    AccessClient.Me ana = new AccessClient.Me("p-ana", List.of(
        new AccessClient.JoinedWorkspace("w-1", List.of(permissions))));
    when(access.me(anyString())).thenReturn(Uni.createFrom().item(ana));
  }

  private static ResourceChange changed(String id, long revision,
      Instant at) {
    return new ResourceChange("task", id, revision, SCOPE,
        "task.claimed.v1", at);
  }

  private static String cursorAt(Instant at) {
    return ChangeFeed.cursorOf(new ChangeLog.Position(at, ""));
  }

  @Test
  void startsAtTheCurrentPositionWithoutChanges() {
    Instant before = Instant.now().minusSeconds(1);
    changes.add(WORKSPACE, "e-1",
        changed("x-1", 2, Instant.now().minusSeconds(60)));

    String cursor = given().when().get(CHANGES).then().statusCode(200)
        .body("items", empty()).body("hasMore", is(false)).extract()
        .path("cursor");

    Instant position = ChangeFeed.positionOf(cursor).orElseThrow().at();
    assertTrue(!position.isBefore(before)
        && position.isBefore(Instant.now()));
  }

  @Test
  void answersTheChangesAfterTheCursorInOrderWithTheCursorOfTheLast() {
    Instant minuteAgo = Instant.now().minusSeconds(60);
    changes.add(WORKSPACE, "e-2", changed("x-2", 7, minuteAgo.plusSeconds(2)));
    changes.add(WORKSPACE, "e-1", changed("x-1", 3, minuteAgo.plusSeconds(1)));
    changes.add(WORKSPACE, "e-0", changed("x-0", 1, minuteAgo));

    String cursor = given().queryParam("after", cursorAt(minuteAgo))
        .when().get(CHANGES).then().statusCode(200)
        .body("items.resource.id", contains("x-0", "x-1", "x-2"))
        .body("items[1].resource.type", is("task"))
        .body("items[1].resource.revision", is(3))
        .body("items[1].type", is("task.claimed.v1"))
        .body("items[1].occurredAt", is(minuteAgo.plusSeconds(1).toString()))
        .body("items[1].scope.taskId", is("r-1.token-1"))
        .body("items[1].scope.runId", is("r-1"))
        .body("items[1].scope.cardId", is("c-1"))
        .body("hasMore", is(false)).extract().path("cursor");

    assertEquals(
        Optional.of(new ChangeLog.Position(minuteAgo.plusSeconds(2), "e-2")),
        ChangeFeed.positionOf(cursor));
  }

  @Test
  void leavesTheChangeInsideTheMarginForTheNextRead() {
    String after = cursorAt(Instant.now().minusSeconds(60));
    changes.add(WORKSPACE, "e-1",
        changed("x-1", 2, Instant.now().plusSeconds(5)));

    given().queryParam("after", after).when().get(CHANGES).then()
        .statusCode(200).body("items", empty()).body("cursor", is(after));
  }

  @Test
  void tellsThereIsMoreAfterAFullPage() {
    Instant minuteAgo = Instant.now().minusSeconds(60);
    for (int index = 0; index < 101; index++) {
      changes.add(WORKSPACE, String.format("e-%03d", index),
          changed("x-" + index, index, minuteAgo.plusMillis(index)));
    }

    given().queryParam("after", cursorAt(minuteAgo.minusSeconds(1))).when()
        .get(CHANGES).then().statusCode(200).body("items", hasSize(100))
        .body("hasMore", is(true));
  }

  @Test
  void answersGoneForACursorOlderThanTheRetention() {
    String old = cursorAt(Instant.now().minus(Duration.ofDays(8)));

    given().queryParam("after", old).when().get(CHANGES).then()
        .statusCode(410).body("error.code", is("changes_cursor_expired"));
  }

  @Test
  void refusesACursorItCannotRead() {
    given().queryParam("after", "not-a-cursor").when().get(CHANGES).then()
        .statusCode(400).body("error.code", is("invalid_input"));
  }

  @Test
  void treatsAnEmptyCursorAsAbsent() {
    given().queryParam("after", " ").when().get(CHANGES).then()
        .statusCode(200).body("items", empty());
  }

  @Test
  void refusesWithoutThePermissionToRead() {
    grant("tasks:complete");

    given().when().get(CHANGES).then().statusCode(403)
        .body("error.code", is("forbidden"));
  }

  @Test
  void refusesTheWorkspaceThePersonIsNotIn() {
    given().when().get("/v1/workspaces/w-9/changes").then().statusCode(403)
        .body("error.code", is("forbidden"));
  }

  @Test
  void leavesOutOfTheScopeWhatTheFactDoesNotKnow() {
    Instant minuteAgo = Instant.now().minusSeconds(60);
    changes.add(WORKSPACE, "e-1", changed("x-1", 1, minuteAgo));

    given().queryParam("after", cursorAt(minuteAgo.minusSeconds(1))).when()
        .get(CHANGES).then().statusCode(200)
        .body("items[0].scope", not(hasKey("boardId")));
  }
}
