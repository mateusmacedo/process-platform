package dev.playground.run.worker;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.playground.run.core.domain.model.Activation;
import dev.playground.run.core.domain.model.Actor;
import dev.playground.run.core.domain.model.CommandContext;
import dev.playground.run.core.domain.model.IdempotencyKey;
import dev.playground.run.core.domain.model.PersonId;
import dev.playground.run.core.domain.model.ProcessRun;
import dev.playground.run.core.domain.model.RunId;
import dev.playground.run.core.domain.model.TimelineEntry;
import dev.playground.run.core.domain.model.WorkspaceId;
import dev.playground.run.core.domain.port.out.RunTimeline;
import dev.playground.run.core.domain.port.out.Runs;
import dev.playground.run.worker.adapters.in.queue.InboxMessage;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * O que as provas contra o Floci e o Temporal local dividem: o workspace e o
 * processo que o {@code scripts/prove-start.sh} criou, as mensagens da fila
 * de entrada e a espera pela projeção.
 */
public final class FlociRuns {

  public static final Duration WAIT = Duration.ofSeconds(30);
  public static final String PERSON = "prove-ana";
  public static final String MILESTONE = "Em conferência";
  private static final ObjectMapper JSON = new ObjectMapper();

  private FlociRuns() {
  }

  public static WorkspaceId workspace() {
    return new WorkspaceId(System.getenv("PROVE_WORKSPACE_ID"));
  }

  /** O início da versão 1 (duas etapas), como o {@code board} o publica. */
  public static InboxMessage start(String runId) {
    return start(runId, List.of());
  }

  /**
   * O início da versão 1 com os marcos que o vínculo liga a coluna: a segunda
   * etapa tem o marco {@link #MILESTONE}.
   */
  public static InboxMessage start(String runId, List<String> milestones) {
    ObjectNode body = JSON.createObjectNode().put("runId", runId)
        .put("cardId", "prove-card").put("boardId", "prove-board")
        .put("bindingKey", "prove").put("bindingVersion", 1)
        .put("processId", System.getenv("PROVE_PROCESS_ID"))
        .put("processVersion", 1).put("trigger", "manual");
    ArrayNode linked = body.putArray("milestones");
    milestones.forEach(linked::add);
    return message("run.start-requested.v1", body);
  }

  /** A resposta do {@code board} ao marco: o cartão foi para a coluna. */
  public static InboxMessage milestoneApplied(String runId, String milestone) {
    ObjectNode body = JSON.createObjectNode().put("runId", runId)
        .put("cardId", "prove-card").put("boardId", "prove-board")
        .put("milestone", milestone).put("result", "applied")
        .put("columnId", "prove-column");
    return message("card.milestone-applied.v1", body);
  }

  /** A decisão de concluir a etapa da ativação, como o {@code task} manda. */
  public static InboxMessage completion(String runId, Activation activation) {
    ObjectNode body = JSON.createObjectNode().put("runId", runId)
        .put("taskId", runId + "." + activation.id().value())
        .put("activationId", activation.id().value())
        .put("step", activation.step()).put("action", "complete");
    body.putArray("exits");
    body.putObject("values");
    return message("task.decided.v1", body);
  }

  /** O comando interno que a API do {@code run} grava para o worker. */
  public static InboxMessage command(String type, String runId) {
    return message(type, JSON.createObjectNode().put("runId", runId));
  }

  private static InboxMessage message(String type, ObjectNode body) {
    String eventId = UUID.randomUUID().toString();
    return new InboxMessage(eventId, type, workspace().value(), body,
        new CommandContext(Actor.of(new PersonId(PERSON)),
            new IdempotencyKey(eventId), "prove-hash-" + eventId,
            "prove-" + body.get("runId").asText()));
  }

  /** Espera a projeção chegar à condição, até {@link #WAIT}. */
  public static ProcessRun waitFor(Runs runs, RunId run,
      Predicate<ProcessRun> condition) {
    Instant limit = Instant.now().plus(WAIT);
    ProcessRun found = runs.find(workspace(), run).await().atMost(WAIT);
    while ((found == null || !condition.test(found))
        && Instant.now().isBefore(limit)) {
      pause();
      found = runs.find(workspace(), run).await().atMost(WAIT);
    }
    return found;
  }

  /** Os tipos da linha do tempo, do mais recente ao mais antigo. */
  public static List<String> timelineOf(RunTimeline timeline, RunId run) {
    return timeline.list(workspace(), new RunTimeline.Listing(run, null, 50))
        .await().atMost(WAIT).entries().stream().map(TimelineEntry::type)
        .toList();
  }

  public static void pause() {
    try {
      Thread.sleep(500);
    } catch (InterruptedException interrupted) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(interrupted);
    }
  }
}
