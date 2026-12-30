package dev.processplatform.assistance.consumer.adapters.in.queue;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.assistance.core.application.service.FakeGrants;
import dev.processplatform.assistance.core.application.service.Scenario;
import dev.processplatform.assistance.core.domain.model.Purchase;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionFailure;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionStatus;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.idempotency.IdempotencyKey;
import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.TestProfile;
import jakarta.inject.Inject;

@QuarkusTest
@TestProfile(QueueProfile.Inbox.class)
class InboxFunctionTest {

  private static final Path DELETION = Path.of("../../../../packages/contracts"
      + "/examples/workspace.deleted.v1/valid/deleted-by-person.json");

  @Inject
  ConsumerWorld world;

  private final ObjectMapper json = new ObjectMapper();

  @BeforeEach
  void startEmpty() {
    world.clear();
  }

  @Test
  void endsTheOpenSuggestionsOfADeletedWorkspaceOnlyOnce() throws IOException {
    ObjectNode detail = (ObjectNode) json
        .readTree(Files.readString(DELETION));
    WorkspaceId workspace = new WorkspaceId(
        detail.path("workspaceId").asText());
    Suggestion open = pendingIn(workspace);
    world.seed(open);

    assertEquals(List.of(), SqsEvents.failuresOf(deletion(detail)));
    assertEquals(List.of(), SqsEvents.failuresOf(deletion(detail)));

    assertNotNull(world.closure(workspace));
    Suggestion ended = world.data().stored(workspace, open.id());
    assertEquals(SuggestionStatus.FAILED, ended.status());
    assertEquals(SuggestionFailure.WORKSPACE_DELETED, ended.failure());
  }

  @Test
  void measuresTheAgeOfTheDeletionWhenItArrives() throws IOException {
    ObjectNode detail = (ObjectNode) json
        .readTree(Files.readString(DELETION));

    try (CapturedLines measures = CapturedLines
        .of("dev.processplatform.metrics")) {
      assertEquals(List.of(), SqsEvents.failuresOf(deletion(detail)));

      assertEquals(1, measures.containing("\"MessageAge\":").size(),
          () -> measures.all().toString());
      assertEquals(1,
          measures.containing("\"messageType\":\"workspace.deleted.v1\"")
              .size(),
          () -> measures.all().toString());
    }
  }

  @Test
  void logsAndReturnsToTheQueueADeletionThatCouldNotBeApplied()
      throws IOException {
    ObjectNode detail = (ObjectNode) json
        .readTree(Files.readString(DELETION));
    world.breakWith(new IllegalStateException("tabela fora"));

    try (CapturedLines lines = CapturedLines.of("")) {
      assertEquals(List.of("m-1"), SqsEvents.failuresOf(deletion(detail)));

      assertEquals(1, lines.containing("Workspace not closed").size(),
          () -> lines.all().toString());
    }
  }

  @Test
  void sendsToTheDeadLetterQueueWhatIsNotADeletion() {
    assertEquals(List.of("m-1"), SqsEvents.failuresOf("{}"));
  }

  private String deletion(ObjectNode detail) throws IOException {
    ObjectNode event = json.createObjectNode();
    event.put("detail-type", "workspace.deleted.v1");
    event.set("detail", detail);
    return json.writeValueAsString(event);
  }

  private static Suggestion pendingIn(WorkspaceId workspace) {
    Suggestion.Origin origin = new Suggestion.Origin(
        SuggestionId.of(workspace, FakeGrants.ANA,
            new IdempotencyKey("key-1")),
        workspace, FakeGrants.ANA, "hash-1");
    return Suggestion.requested(origin, Scenario.branchRequest("Texto"),
        Purchase.graph(), Scenario.LIMITS, Instant.now());
  }
}
