package dev.processplatform.run.persistence;

import static dev.processplatform.run.persistence.RunTable.number;
import static dev.processplatform.run.persistence.RunTable.text;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.CardId;
import dev.processplatform.run.core.domain.model.CausalChain;
import dev.processplatform.run.core.domain.model.Lifecycle;
import dev.processplatform.run.core.domain.model.MessageListening;
import dev.processplatform.run.core.domain.model.ParentRun;
import dev.processplatform.run.core.domain.model.PersonId;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.Revision;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.SignalListening;
import dev.processplatform.run.core.domain.model.Trigger;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * NOTE: o item da execução, com as chaves do {@code gsi1} e do {@code gsi2};
 * as etapas em curso, os incidentes, o estado de cada etapa, o pedido
 * pendente e o encerramento vão em texto JSON ({@link RunParts}), os quatro
 * últimos fora do item quando ausentes (os incidentes, quando não há
 * nenhum), como o responsável do cartão e a mãe da execução filha
 * ({@code parentRunId} e {@code parentActivationId}). Os valores das chaves de
 * correlação ({@link CorrelationEntries}) faltam na execução sem nenhuma, como
 * os eventos de borda armados ({@link BoundaryEntries}) e o Início usado
 * ({@link StartEntries}), quando ninguém o escolheu.
 */
final class RunItem {

  private static final String WORKSPACE = "workspaceId";
  private static final String RUN = "runId";
  private static final String CARD = "cardId";
  private static final String BOARD = "boardId";
  private static final String PROCESS = "processId";
  private static final String PROCESS_VERSION = "processVersion";
  private static final String PROCESS_NAME = "processName";
  private static final String BINDING = "bindingKey";
  private static final String BINDING_VERSION = "bindingVersion";
  private static final String MILESTONES = "milestones";
  private static final String TRIGGER = "trigger";
  private static final String CARD_ASSIGNEE = "cardAssignee";
  private static final String STARTED_BY = "startedBy";
  private static final String STARTED_AT = "startedAt";
  private static final String LIFECYCLE = "lifecycle";
  private static final String ACTIVATIONS = "activations";
  private static final String INCIDENTS = "incidents";
  private static final String STEPS = "steps";
  private static final String PENDING = "pending";
  private static final String CLOSING = "closing";
  private static final String REVISION = "revision";
  private static final String PARENT_RUN = "parentRunId";
  private static final String PARENT_ACTIVATION = "parentActivationId";
  private static final String CHAIN_DEPTH = "chainDepth";
  private static final String AUTOMATION_ID = "automationId";
  private static final String MIGRATED_FROM = "migratedFrom";
  private static final String MIGRATED_TO = "migratedTo";
  private static final String SIGNALS = "signals";
  private static final String MESSAGES = "messages";
  private static final String CORRELATION_KEYS = "correlationKeys";
  private static final String BOUNDARIES = "boundaries";
  private static final String START = "start";

  private RunItem() {
  }

  /** A execução como fica gravada, com a revisão que a gravação cria. */
  static Map<String, AttributeValue> of(WorkspaceId workspace, ProcessRun run,
      Revision stored) {
    String runId = run.id().value();
    String startedAt = RunTable.sortable(run.startedAt());
    Map<String, AttributeValue> item = new HashMap<>(RunTable.keyOf(
        RunTable.run(workspace, run.id()), RunTable.RUN_SORT_KEY));
    item.put("gsi1pk", text(RunTable.runs(workspace)));
    item.put("gsi1sk", text(run.lifecycle().value() + RunTable.SEPARATOR
        + startedAt + RunTable.SEPARATOR + runId));
    item.put("gsi2pk", text(RunTable.runsOfCard(workspace, run.card())));
    item.put("gsi2sk", text(startedAt + RunTable.SEPARATOR + runId));
    item.put(WORKSPACE, text(workspace.value()));
    item.put(RUN, text(runId));
    item.put(CARD, text(run.card().value()));
    item.put(BOARD, text(run.board().value()));
    item.put(PROCESS, text(run.process().processId()));
    item.put(PROCESS_VERSION, number(run.process().version()));
    run.processName().ifPresent(name -> item.put(PROCESS_NAME, text(name)));
    item.put(BINDING, text(run.binding().key()));
    item.put(BINDING_VERSION, number(run.binding().version()));
    item.put(MILESTONES, milestones(run.milestones()));
    item.put(TRIGGER, text(run.trigger().value()));
    run.cardAssignee().ifPresent(
        person -> item.put(CARD_ASSIGNEE, text(person.value())));
    item.put(STARTED_BY, text(run.startedBy().value()));
    item.put(STARTED_AT, text(run.startedAt().toString()));
    item.put(LIFECYCLE, text(run.lifecycle().value()));
    item.put(ACTIVATIONS, text(RunParts.activations(run.activations())));
    if (!run.incidents().isEmpty()) {
      item.put(INCIDENTS, text(RunParts.incidents(run.incidents())));
    }
    run.steps().ifPresent(
        steps -> item.put(STEPS, text(RunParts.steps(steps))));
    run.pending().ifPresent(
        pending -> item.put(PENDING, text(RunParts.intervention(pending))));
    run.closing().ifPresent(
        closing -> item.put(CLOSING, text(RunParts.closing(closing))));
    item.put(REVISION, number(stored.value()));
    run.parent().ifPresent(parent -> {
      item.put(PARENT_RUN, text(parent.run().value()));
      item.put(PARENT_ACTIVATION, text(parent.activation().value()));
    });
    item.put(CHAIN_DEPTH, number(run.chain().depth()));
    if (run.chain().automationId() != null) {
      item.put(AUTOMATION_ID, text(run.chain().automationId()));
    }
    run.migratedFrom().ifPresent(
        from -> item.put(MIGRATED_FROM, text(from.value())));
    run.migratedTo().ifPresent(to -> item.put(MIGRATED_TO, text(to.value())));
    if (!run.listening().current().isEmpty()) {
      item.put(SIGNALS,
          text(RunParts.signals(run.listening().current())));
    }
    if (!run.messages().current().isEmpty()) {
      item.put(MESSAGES,
          text(RunParts.messages(run.messages().current())));
    }
    if (!run.correlationKeys().isEmpty()) {
      item.put(CORRELATION_KEYS,
          text(CorrelationEntries.keyValues(run.correlationKeys())));
    }
    if (!run.boundaries().isEmpty()) {
      item.put(BOUNDARIES,
          text(BoundaryEntries.boundaries(run.boundaries())));
    }
    run.start().ifPresent(
        start -> item.put(START, text(StartEntries.start(start))));
    return item;
  }

  static ProcessRun toRun(Map<String, AttributeValue> item) {
    ProcessRef process = new ProcessRef(item.get(PROCESS).s(),
        integer(item, PROCESS_VERSION));
    BindingRef binding = new BindingRef(item.get(BINDING).s(),
        integer(item, BINDING_VERSION));
    Trigger trigger = RunTable.stored(Trigger.values(), Trigger::value,
        item.get(TRIGGER).s());
    Lifecycle lifecycle = RunTable.stored(Lifecycle.values(),
        Lifecycle::value, item.get(LIFECYCLE).s());
    return new ProcessRun(new RunId(item.get(RUN).s()),
        new WorkspaceId(item.get(WORKSPACE).s()),
        new CardId(item.get(CARD).s()), new BoardId(item.get(BOARD).s()),
        process, optionalText(item, PROCESS_NAME), binding,
        milestonesOf(item.get(MILESTONES)), trigger,
        optionalText(item, CARD_ASSIGNEE).map(PersonId::new),
        RunTable.actor(item.get(STARTED_BY).s()),
        Instant.parse(item.get(STARTED_AT).s()), lifecycle,
        RunParts.activations(item.get(ACTIVATIONS).s()),
        optionalText(item, INCIDENTS).map(RunParts::incidents)
            .orElse(List.of()),
        optionalText(item, STEPS).map(RunParts::steps),
        optionalText(item, PENDING).map(RunParts::intervention),
        optionalText(item, CLOSING).map(RunParts::closing),
        new Revision(Long.parseLong(item.get(REVISION).n())),
        parentOf(item), chainOf(item),
        optionalText(item, MIGRATED_FROM).map(RunId::new),
        optionalText(item, MIGRATED_TO).map(RunId::new),
        SignalListening.of(optionalText(item, SIGNALS)
            .map(RunParts::signals).orElse(List.of())),
        MessageListening.of(optionalText(item, MESSAGES)
            .map(RunParts::messages).orElse(List.of())),
        optionalText(item, CORRELATION_KEYS)
            .map(CorrelationEntries::keyValues).orElse(List.of()),
        optionalText(item, BOUNDARIES).map(BoundaryEntries::boundaries)
            .orElse(List.of()),
        optionalText(item, START).map(StartEntries::start));
  }

  /** Execuções gravadas antes da cadeia de automações valem a da pessoa. */
  private static CausalChain chainOf(Map<String, AttributeValue> item) {
    if (!item.containsKey(CHAIN_DEPTH)) {
      return CausalChain.person();
    }
    return CausalChain.of(integer(item, CHAIN_DEPTH),
        optionalText(item, AUTOMATION_ID).orElse(null));
  }

  private static Optional<ParentRun> parentOf(
      Map<String, AttributeValue> item) {
    return optionalText(item, PARENT_RUN)
        .map(run -> new ParentRun(new RunId(run),
            new ActivationId(item.get(PARENT_ACTIVATION).s())));
  }

  private static AttributeValue milestones(List<String> milestones) {
    List<AttributeValue> values = new ArrayList<>();
    for (String milestone : milestones) {
      values.add(text(milestone));
    }
    return AttributeValue.fromL(values);
  }

  private static List<String> milestonesOf(AttributeValue stored) {
    List<String> milestones = new ArrayList<>();
    for (AttributeValue value : stored.l()) {
      milestones.add(value.s());
    }
    return milestones;
  }

  private static int integer(Map<String, AttributeValue> item, String name) {
    return Integer.parseInt(item.get(name).n());
  }

  private static Optional<String> optionalText(
      Map<String, AttributeValue> item, String name) {
    return Optional.ofNullable(item.get(name)).map(AttributeValue::s);
  }
}
