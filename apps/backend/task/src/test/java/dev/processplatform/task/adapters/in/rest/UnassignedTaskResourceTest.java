package dev.processplatform.task.adapters.in.rest;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import dev.processplatform.task.core.domain.model.ActivationId;
import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.Authorship;
import dev.processplatform.task.core.domain.model.BoardId;
import dev.processplatform.task.core.domain.model.CardId;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.IdempotencyKey;
import dev.processplatform.task.core.domain.model.ProcessData;
import dev.processplatform.task.core.domain.model.ProcessRef;
import dev.processplatform.task.core.domain.model.TaskCandidates;
import dev.processplatform.task.core.domain.model.TaskDispatch;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.TaskPriority;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.security.TestSecurity;
import io.quarkus.test.security.oidc.Claim;
import io.quarkus.test.security.oidc.OidcSecurity;
import io.restassured.http.ContentType;

/** A tarefa que abriu sem candidato, até alguém indicar um. */
@QuarkusTest
@TestSecurity(user = "sub-ana")
@OidcSecurity(claims = {@Claim(key = "iss", value = "https://issuer.test/pool"),
    @Claim(key = "sub", value = "sub-ana")})
class UnassignedTaskResourceTest extends ResourceTestBase {

  private static final String TASK = TASKS + "/r-1.token-1";
  private static final List<String> ASSIGNER = List.of("tasks:read",
      "tasks:complete", "tasks:assign");

  @BeforeEach
  void storeTheTaskOfNobody() {
    ActivationId activation = new ActivationId("token-1");
    TaskDispatch dispatch = new TaskDispatch(WORKSPACE,
        TaskId.of(RUN, activation), RUN, activation, new CardId("c-1"),
        new BoardId("b-1"), new ProcessRef("p-buy", 2), "n-approve",
        "Aprovar compra", approvalForm(), TaskCandidates.nobody(),
        Optional.empty(), TaskPriority.DEFAULT, ProcessData.NONE);
    tasks.put(WORKSPACE, HumanTask.open(dispatch, new Authorship(WORKSPACE,
        Actor.system(), new IdempotencyKey("evt-1"), OPENED)).state());
  }

  @Test
  void hidesTheTaskFromWhoDoesNotAssignTheTasks() {
    given().when().get(TASK).then().statusCode(404).body("error.code",
        equalTo("not_found"));
    given().when().get(TASKS).then().statusCode(200).body("items", empty());
  }

  @Test
  void showsTheTaskWithNoCandidateToWhoAssignsTheTasks() {
    grant(ASSIGNER);

    given().when().get(TASK).then().statusCode(200)
        .body("candidates", empty()).body("eligible", equalTo(false));
    given().when().get(TASKS).then().statusCode(200).body("items.taskId",
        contains("r-1.token-1"));
  }

  @Test
  void theIndicationGivesTheTaskToWhoWasChosen() {
    grant(ASSIGNER);

    given().header("Idempotency-Key", "k-1")
        .header("If-Match", revisionOf("r-1.token-1"))
        .contentType(ContentType.JSON)
        .body("{\"candidates\":[{\"kind\":\"person\",\"id\":\"p-ana\"}]}")
        .when().post(TASK + "/assignments").then().statusCode(200)
        .body("candidates.id", contains("p-ana"))
        .body("eligible", equalTo(true));
  }
}
