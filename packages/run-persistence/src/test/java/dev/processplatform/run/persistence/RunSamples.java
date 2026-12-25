package dev.processplatform.run.persistence;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.Activation;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.CardId;
import dev.processplatform.run.core.domain.model.Closing;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.Intervention;
import dev.processplatform.run.core.domain.model.Lifecycle;
import dev.processplatform.run.core.domain.model.Occurrence;
import dev.processplatform.run.core.domain.model.Outcome;
import dev.processplatform.run.core.domain.model.PersonId;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.Revision;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.StepStates;
import dev.processplatform.run.core.domain.model.Trigger;
import dev.processplatform.run.core.domain.model.WorkspaceId;

/** Execuções de compras em cada forma que o item precisa guardar. */
final class RunSamples {

  static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  static final RunId RUN = new RunId("r-1");
  static final CardId CARD = new CardId("c-1");
  static final BoardId BOARD = new BoardId("b-1");
  static final Actor ANA = Actor.of(new PersonId("p-ana"));
  static final Instant STARTED = Instant.parse("2026-12-10T09:30:00.5Z");
  static final Revision READ = new Revision(4);
  static final Revision STORED = new Revision(5);
  static final StepStates STEPS = steps();

  private RunSamples() {
  }

  /**
   * Ativa, esperando uma pessoa e um marco, com a pausa pedida por Ana e
   * ainda não cumprida, num cartão de que Bia é a responsável.
   */
  static ProcessRun activeRun() {
    Intervention pause = new Intervention(Intervention.Kind.PAUSE, ANA,
        Optional.of("Aguardar o fornecedor"), new IdempotencyKey("k-pause"),
        Instant.parse("2026-12-10T11:00:00Z"));
    return new ProcessRun(RUN, WORKSPACE, CARD, BOARD,
        new ProcessRef("p-buy", 2), Optional.of("Compras"),
        new BindingRef("k-buy", 3), List.of("approved", "delivered"),
        Trigger.COLUMN, Optional.of(new PersonId("p-bia")), ANA, STARTED,
        Lifecycle.ACTIVE,
        List.of(
            new Activation(new ActivationId("token-1"), "approve",
                "Aprovar", Activation.Waiting.PERSON, Optional.empty()),
            new Activation(new ActivationId("token-2"), "deliver",
                "Entregar", Activation.Waiting.MILESTONE,
                Optional.of("delivered"))),
        Optional.of(STEPS), Optional.of(pause), Optional.empty(), READ);
  }

  /**
   * O início resolvido, a aprovação em curso, a junção esperando o outro
   * caminho, e a saída do início percorrida, nessa ordem; o pedido deixou o
   * valor, a urgência e o caminho, e o subprocesso recebeu o valor.
   */
  private static StepStates steps() {
    Map<String, StepStates.State> states = new LinkedHashMap<>();
    states.put("start", StepStates.State.DONE);
    states.put("approve", StepStates.State.ACTIVE);
    states.put("sub/join", StepStates.State.WAITING);
    Map<String, Object> values = new LinkedHashMap<>();
    values.put("valor", 500.0);
    values.put("urgente", true);
    values.put("motivo", "Reposição");
    Map<String, StepStates.StepData> data = new LinkedHashMap<>();
    data.put("order", new StepStates.StepData(values, Optional.of("Baixo"),
        Optional.of("Sem pressa"), Map.of()));
    data.put("sub", new StepStates.StepData(Map.of(), Optional.empty(),
        Optional.empty(), Map.of("valor", 500.0)));
    return new StepStates(states, List.of("start:out", "split:a"), data);
  }

  /** Concluída pelo fim, com o desfecho, iniciada à mão pelo sistema. */
  static ProcessRun completedRun() {
    Closing closing = new Closing(Closing.Cause.COMPLETED,
        Optional.of(new Outcome(Outcome.Kind.OTHER, "Devolvido")),
        Optional.empty(), Instant.parse("2026-12-10T11:30:00Z"));
    return closed(closing);
  }

  /** Encerrada com falha, sem desfecho e com o motivo. */
  static ProcessRun failedRun() {
    Closing closing = new Closing(Closing.Cause.FAILED, Optional.empty(),
        Optional.of("A versão publicada do processo não foi encontrada."),
        Instant.parse("2026-12-10T09:30:01Z"));
    return closed(closing);
  }

  /** A mesma execução, com outra revisão. */
  static ProcessRun revised(ProcessRun run, Revision revision) {
    return new ProcessRun(run.id(), run.workspace(), run.card(), run.board(),
        run.process(), run.processName(), run.binding(), run.milestones(),
        run.trigger(), run.cardAssignee(), run.startedBy(), run.startedAt(),
        run.lifecycle(), run.activations(), run.incidents(), run.steps(),
        run.pending(), run.closing(), revision, run.parent(), run.chain(),
        run.migratedFrom(), run.migratedTo(), run.listening(),
        run.messages());
  }

  static CommandContext context(Actor actor, String key) {
    return new CommandContext(actor, new IdempotencyKey(key), "hash-" + key,
        "corr-1");
  }

  static Occurrence occurrence(String actor, String cause) {
    return new Occurrence(WORKSPACE.value(), RUN.value(), actor, cause,
        "2026-12-10T12:00:00Z");
  }

  private static ProcessRun closed(Closing closing) {
    return new ProcessRun(RUN, WORKSPACE, CARD, BOARD,
        new ProcessRef("p-buy", 2), Optional.empty(),
        new BindingRef("k-buy", 3), List.of(), Trigger.MANUAL,
        Optional.empty(), Actor.system(), STARTED, Lifecycle.CLOSED, List.of(),
        Optional.empty(), Optional.empty(), Optional.of(closing), READ);
  }
}
