package dev.playground.task.adapters.in.rest;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

import dev.playground.task.adapters.out.persistence.InMemoryReceipts;
import dev.playground.task.adapters.out.persistence.InMemoryTasks;
import dev.playground.task.adapters.out.rest.AccessClient;
import dev.playground.task.core.domain.model.ActivationId;
import dev.playground.task.core.domain.model.Actor;
import dev.playground.task.core.domain.model.Authorship;
import dev.playground.task.core.domain.model.BoardId;
import dev.playground.task.core.domain.model.CardId;
import dev.playground.task.core.domain.model.HumanTask;
import dev.playground.task.core.domain.model.IdempotencyKey;
import dev.playground.task.core.domain.model.ProcessRef;
import dev.playground.task.core.domain.model.RunId;
import dev.playground.task.core.domain.model.TaskDispatch;
import dev.playground.task.core.domain.model.TaskForm;
import dev.playground.task.core.domain.model.TaskForm.FieldType;
import dev.playground.task.core.domain.model.TaskForm.FormField;
import dev.playground.task.core.domain.model.TaskForm.ExceptionOption;
import dev.playground.task.core.domain.model.TaskForm.Option;
import dev.playground.task.core.domain.model.TaskForm.Resolution;
import dev.playground.task.core.domain.model.TaskForm.StepKind;
import dev.playground.task.core.domain.model.TaskId;
import dev.playground.task.core.domain.model.WorkspaceId;
import io.quarkus.test.InjectMock;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.BeforeEach;

/**
 * O que os testes das rotas dividem: a pessoa logada, as permissões que o
 * {@code access} responde, as tarefas guardadas e os fakes em memória,
 * esvaziados a cada teste.
 */
abstract class ResourceTestBase {

  static final String TASKS = "/v1/workspaces/w-1/tasks";
  static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  static final RunId RUN = new RunId("r-1");
  static final List<String> ALL = List.of("tasks:read", "tasks:complete");
  static final Instant OPENED = Instant.parse("2026-12-10T12:00:00Z");

  @InjectMock
  @RestClient
  AccessClient access;

  @Inject
  InMemoryTasks tasks;

  @Inject
  InMemoryReceipts receipts;

  @BeforeEach
  void startEmpty() {
    tasks.clear();
    receipts.clear();
    grant(ALL);
  }

  void grant(List<String> permissions) {
    when(access.me(anyString())).thenReturn(Uni.createFrom()
        .item(new AccessClient.Me("p-ana", List.of(
            new AccessClient.JoinedWorkspace("w-1", permissions)))));
  }

  static TaskForm approvalForm() {
    return new TaskForm(StepKind.APPROVAL, Resolution.CHOOSE,
        List.of(new Option("x-ok", "Aprovar"), new Option("x-no", "Recusar")),
        List.of(new ExceptionOption("e-late", "Atrasou", true)),
        List.of(
            new FormField("f-note", "Nota", FieldType.TEXT, true, List.of()),
            new FormField("f-kind", "Tipo", FieldType.CHOICE, false,
                List.of("Compra", "Serviço"))),
        Map.of("f-kind", "Compra"));
  }

  static TaskForm simpleForm() {
    return new TaskForm(StepKind.TASK, Resolution.COMPLETE, List.of(),
        List.of(), List.of(new FormField("f-amount", "Valor",
            FieldType.NUMBER, true, List.of())),
        Map.of());
  }

  /** A tarefa aberta da ficha, no quadro, aberta minutos depois da base. */
  HumanTask store(String token, String board, TaskForm form,
      long minutesAfter) {
    ActivationId activation = new ActivationId(token);
    TaskDispatch dispatch = new TaskDispatch(WORKSPACE,
        TaskId.of(RUN, activation), RUN, activation, new CardId("c-1"),
        new BoardId(board), new ProcessRef("p-buy", 2), "n-approve",
        "Aprovar compra", form);
    Authorship by = new Authorship(WORKSPACE, Actor.system(),
        new IdempotencyKey("evt-" + token),
        OPENED.plusSeconds(minutesAfter * 60));
    HumanTask opened = HumanTask.open(dispatch, by).state();
    tasks.put(WORKSPACE, opened);
    return opened;
  }
}
