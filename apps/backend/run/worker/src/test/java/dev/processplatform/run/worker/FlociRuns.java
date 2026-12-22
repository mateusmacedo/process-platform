package dev.processplatform.run.worker;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.Supplier;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import dev.processplatform.run.core.domain.model.Activation;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.PersonId;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.TimelineEntry;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.RunTimeline;
import dev.processplatform.run.core.domain.port.out.Runs;
import dev.processplatform.run.worker.adapters.in.queue.InboxMessage;
import io.smallrye.mutiny.Uni;

/**
 * O que as provas contra o Floci e o Temporal local dividem: o workspace e os
 * processos que o {@code scripts/prove-start.sh} criou, as mensagens da fila
 * de entrada e a espera pela projeção.
 */
public final class FlociRuns {

  public static final Duration WAIT = Duration.ofSeconds(30);
  private static final Duration POLL = Duration.ofMillis(500);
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
    return startOf(System.getenv("PROVE_PROCESS_ID"), runId, milestones);
  }

  /**
   * O início da versão 1 do processo de prazo curto
   * ({@code PROVE_EXPIRY_PROCESS_ID}): uma tarefa humana com prazo de 1 min,
   * cujo vencimento leva à etapa {@code late}.
   */
  public static InboxMessage expiringStart(String runId) {
    return startOf(System.getenv("PROVE_EXPIRY_PROCESS_ID"), runId,
        List.of());
  }

  /**
   * O início da versão 1 do processo do "para cada"
   * ({@code PROVE_FOR_EACH_PROCESS_ID}): a etapa {@code pedido}, com a lista
   * de itens, o "para cada" {@code fe} de teto 2 sobre ela e a etapa
   * {@code conferir}.
   */
  public static InboxMessage forEachStart(String runId) {
    return startOf(System.getenv("PROVE_FOR_EACH_PROCESS_ID"), runId,
        List.of());
  }

  /**
   * O início da versão 1 do processo do sinal ({@code PROVE_SIGNAL_PROCESS_ID}):
   * a espera pelo evento {@code pagamento-confirmado}, e depois a etapa
   * {@code after}.
   */
  public static InboxMessage signalStart(String runId) {
    return startOf(System.getenv("PROVE_SIGNAL_PROCESS_ID"), runId, List.of());
  }

  /**
   * O início do processo com duas esperas em paralelo pelo mesmo evento
   * ({@code PROVE_PAIR_PROCESS_ID}): duas ativações que esperam o sinal.
   */
  public static InboxMessage pairStart(String runId) {
    return startOf(System.getenv("PROVE_PAIR_PROCESS_ID"), runId, List.of());
  }

  /**
   * A mensagem que o integration publica para um sinal de fora, com o envelope
   * e o corpo do esquema {@code run.external-signal-requested.v1}; o
   * {@code workspaceId} vale no envelope e no corpo.
   */
  public static InboxMessage externalSignal(String workspaceId, String runId,
      String senderKey, String eventName) {
    String eventId = UUID.randomUUID().toString();
    ObjectNode body = JSON.createObjectNode().put("workspaceId", workspaceId)
        .put("integrationId", "prove-int").put("integrationName", "Prova")
        .put("senderKey", senderKey).put("runId", runId)
        .put("eventName", eventName);
    return new InboxMessage(eventId, "run.external-signal-requested.v1",
        workspaceId, body, new CommandContext(Actor.system(),
            new IdempotencyKey(eventId), "prove-hash-" + eventId,
            "prove-" + eventId));
  }

  private static InboxMessage startOf(String processId, String runId,
      List<String> milestones) {
    ObjectNode body = JSON.createObjectNode().put("runId", runId)
        .put("cardId", "prove-card").put("boardId", "prove-board")
        .put("bindingKey", "prove").put("bindingVersion", 1)
        .put("processId", processId).put("processVersion", 1)
        .put("trigger", "manual");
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
    return waitFor(runs, run, condition, WAIT);
  }

  /** Espera a projeção chegar à condição, até {@code within}. */
  public static ProcessRun waitFor(Runs runs, RunId run,
      Predicate<ProcessRun> condition, Duration within) {
    return polled(
        () -> Optional
            .ofNullable(runs.find(workspace(), run).await().atMost(WAIT)),
        found -> found.filter(condition).isPresent(), within).orElse(null);
  }

  /**
   * Lê de novo, a cada {@link #POLL}, até a leitura passar em {@code done} ou
   * o prazo acabar, e devolve a última leitura, que o teste confere.
   */
  public static <T> T polled(Supplier<T> read, Predicate<T> done,
      Duration within) {
    return Uni.createFrom().item(read).repeat().withDelay(POLL)
        .whilst(value -> !done.test(value)).select().first(within).collect()
        .last().await().indefinitely();
  }

  /** Os tipos da linha do tempo, do mais recente ao mais antigo. */
  public static List<String> timelineOf(RunTimeline timeline, RunId run) {
    return timeline.list(workspace(), new RunTimeline.Listing(run, null, 50))
        .await().atMost(WAIT).entries().stream().map(TimelineEntry::type)
        .toList();
  }
}
