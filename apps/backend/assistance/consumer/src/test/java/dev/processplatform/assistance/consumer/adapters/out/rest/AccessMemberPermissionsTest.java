package dev.processplatform.assistance.consumer.adapters.out.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import jakarta.ws.rs.WebApplicationException;

import org.junit.jupiter.api.Test;

import dev.processplatform.assistance.core.domain.model.MemberAccess;
import dev.processplatform.assistance.core.domain.model.PersonId;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.outbox.MetricLines;
import io.smallrye.mutiny.Uni;

class AccessMemberPermissionsTest {

  private final List<String> measures = new ArrayList<>();

  @Test
  void countsAnAccessThatDoesNotAnswerWithTheStatus() {
    MemberAccess access = askingAnAccessThatFails(
        new WebApplicationException(503));

    assertEquals(new MemberAccess.Unavailable(), access);
    assertEquals(1, measures.size());
    assertTrue(measures.get(0).contains("\"AccessUnavailable\":1"),
        measures.get(0));
    assertTrue(measures.get(0).contains("\"reason\":\"status_503\""),
        measures.get(0));
  }

  @Test
  void countsAnUnreachableAccessWithTheKindOfFailure() {
    askingAnAccessThatFails(new IllegalStateException("segredo"));

    assertTrue(
        measures.get(0).contains("\"reason\":\"IllegalStateException\""),
        measures.get(0));
  }

  private MemberAccess askingAnAccessThatFails(RuntimeException failure) {
    MemberPermissionsClient client = (workspace, person,
        requestId) -> Uni.createFrom().failure(failure);
    MetricLines metrics = new MetricLines("assistance-consumer",
        Clock.systemUTC(), measures::add);
    return new AccessMemberPermissions(client, metrics)
        .of(new WorkspaceId("w-1"), new PersonId("p-1")).await()
        .atMost(Duration.ofSeconds(5));
  }
}
