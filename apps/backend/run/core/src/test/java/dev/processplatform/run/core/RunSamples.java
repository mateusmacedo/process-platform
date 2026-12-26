package dev.processplatform.run.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.Actor;
import dev.processplatform.run.core.domain.model.Authorship;
import dev.processplatform.run.core.domain.model.BindingRef;
import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.CardId;
import dev.processplatform.run.core.domain.model.CommandContext;
import dev.processplatform.run.core.domain.model.IdempotencyKey;
import dev.processplatform.run.core.domain.model.Occurrence;
import dev.processplatform.run.core.domain.model.PersonId;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.PublishedVersion;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.StartRequest;
import dev.processplatform.run.core.domain.model.TaskForm;
import dev.processplatform.run.core.domain.model.TaskForm.ExceptionOption;
import dev.processplatform.run.core.domain.model.TaskForm.FieldType;
import dev.processplatform.run.core.domain.model.TaskForm.FormField;
import dev.processplatform.run.core.domain.model.TaskForm.Option;
import dev.processplatform.run.core.domain.model.TaskForm.Resolution;
import dev.processplatform.run.core.domain.model.TaskForm.StepKind;
import dev.processplatform.run.core.domain.model.Trigger;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/** Uma execução de compras e o que os testes do núcleo usam em comum. */
public final class RunSamples {

  public static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");
  public static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
  public static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  public static final RunId RUN = new RunId("r-1");
  public static final CardId CARD = new CardId("c-1");
  public static final BoardId BOARD = new BoardId("b-1");
  public static final ProcessRef PROCESS = new ProcessRef("p-buy", 2);
  public static final BindingRef BINDING = new BindingRef("k-buy", 3);
  public static final PublishedVersion VERSION = new PublishedVersion(PROCESS,
      "Compras", true);
  public static final PersonId BRUNO = new PersonId("p-bruno");
  public static final PersonId ANA = new PersonId("p-ana");
  public static final String APPROVED = "approved";
  public static final String DELIVERED = "delivered";
  public static final String START_EVENT = "evt-start";
  public static final ActivationId TOKEN_1 = new ActivationId("token-1");
  public static final ActivationId TOKEN_2 = new ActivationId("token-2");

  private RunSamples() {
  }

  public static StartRequest startRequest() {
    return new StartRequest(WORKSPACE, RUN, CARD, BOARD, BINDING, PROCESS,
        List.of(APPROVED, DELIVERED, APPROVED), Trigger.COLUMN,
        Optional.empty());
  }

  public static CommandContext context(Actor actor, String key) {
    return new CommandContext(actor, new IdempotencyKey(key), "hash-" + key,
        "corr-1");
  }

  public static Authorship by(Actor actor, String key) {
    return new Authorship(WORKSPACE, actor, new IdempotencyKey(key), NOW);
  }

  public static Authorship bySystem(String key) {
    return by(Actor.system(), key);
  }

  public static Authorship byAna(String key) {
    return by(Actor.of(ANA), key);
  }

  public static Occurrence occurrence(String actor, String cause) {
    return new Occurrence(WORKSPACE.value(), RUN.value(), actor, cause,
        NOW.toString());
  }

  /** A execução registrada e ainda não gravada, ativa e sem etapas. */
  public static ProcessRun activeRun() {
    return ProcessRun.start(startRequest(), Optional.of(VERSION),
        by(Actor.of(BRUNO), START_EVENT)).state();
  }

  /** A aprovação: escolhe entre aprovar e recusar, com uma exceção. */
  public static TaskForm approvalForm() {
    return new TaskForm(StepKind.APPROVAL, Resolution.CHOOSE,
        List.of(new Option("x-ok", "Aprovar"),
            new Option("x-no", "Recusar")),
        List.of(new ExceptionOption("e-late", "Atrasou", true)),
        List.of(new FormField("f-note", "Nota", FieldType.TEXT, true,
            List.of())),
        Map.of());
  }

  /** A etapa simples: conclui e segue, sem campos. */
  public static TaskForm simpleForm() {
    return new TaskForm(StepKind.TASK, Resolution.COMPLETE, List.of(),
        List.of(), List.of(), Map.of());
  }

  /** A tarefa avulsa: conclui, com uma resposta que não é obrigatória. */
  public static TaskForm adHocForm() {
    return new TaskForm(StepKind.AD_HOC, Resolution.COMPLETE, List.of(),
        List.of(), List.of(new FormField("answer", "Resposta",
            FieldType.LONG_TEXT, false, List.of())),
        Map.of());
  }

  public static <T> T await(Uni<T> uni) {
    return uni.await().indefinitely();
  }

  public static RunError assertFails(RunError.Code code, Uni<?> uni) {
    RunError error = assertThrows(RunError.class,
        () -> uni.await().indefinitely());
    assertEquals(code, error.code());
    return error;
  }

  public static RunError assertRefused(RunError.Code code, Runnable action) {
    RunError error = assertThrows(RunError.class, action::run);
    assertEquals(code, error.code());
    return error;
  }
}
