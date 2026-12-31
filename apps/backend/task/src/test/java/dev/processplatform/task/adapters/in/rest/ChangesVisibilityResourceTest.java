package dev.processplatform.task.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.outbox.ChangeFeed;
import dev.processplatform.outbox.ChangeLog;
import dev.processplatform.task.adapters.out.persistence.InMemoryChanges;
import dev.processplatform.task.adapters.out.persistence.InMemoryFormerCandidates;
import dev.processplatform.task.core.domain.model.ChangeScope;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.ResourceChange;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskCandidates;
import dev.processplatform.task.core.domain.model.TaskId;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import jakarta.inject.Inject;

@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class ChangesVisibilityResourceTest extends ResourceTestBase {

  private static final String CHANGES = "/v1/workspaces/w-1/changes";

  @Inject
  InMemoryChanges changes;

  @Inject
  InMemoryFormerCandidates formerCandidates;

  @BeforeEach
  void storeATaskOfAnotherPersonAndOneOfAna() {
    changes.clear();
    formerCandidates.clear();
    grant(List.of("tasks:read"));
    storeFor("token-1", TaskAssignee.person(new PersonId("p-bia")));
    storeFor("token-2", TaskAssignee.person(new PersonId("p-ana")));
  }

  private void changed(String eventId, String task, int secondsAgo) {
    changed(eventId, task, "task.claimed.v1", secondsAgo);
  }

  private void changed(String eventId, String task, String type,
      int secondsAgo) {
    changes.add(WORKSPACE, eventId,
        new ResourceChange("task", task, 2,
            new ChangeScope(Optional.empty(), Optional.of("c-1"),
                Optional.of("r-1"), Optional.of(task)),
            type, Instant.now().minusSeconds(secondsAgo)));
  }

  private static String startingCursor() {
    return ChangeFeed.cursorOf(
        new ChangeLog.Position(Instant.now().minusSeconds(600), ""));
  }

  @Test
  void leavesOutTheTaskThePersonCannotRead() {
    changed("e-1", "r-1.token-1", 60);
    changed("e-2", "r-1.token-2", 50);

    given().queryParam("after", startingCursor()).when().get(CHANGES).then()
        .statusCode(200)
        .body("items.resource.id", contains("r-1.token-2"));
  }

  @Test
  void tellsWhoLostTheTaskAboutTheReassignment() {
    formerCandidates.add(new TaskId("r-1.token-1"),
        TaskCandidates.of(TaskAssignee.person(new PersonId("p-ana"))));
    changed("e-1", "r-1.token-1", "task.assigned.v1", 60);
    changed("e-2", "r-1.token-1", 50);

    given().queryParam("after", startingCursor()).when().get(CHANGES).then()
        .statusCode(200).body("items.type", contains("task.assigned.v1"));
  }

  @Test
  void answersNothingAboutATaskThatNoLongerExists() {
    changed("e-1", "r-1.gone", 60);

    given().queryParam("after", startingCursor()).when().get(CHANGES).then()
        .statusCode(200).body("items", empty());
  }
}
