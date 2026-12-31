package dev.processplatform.task.adapters.in.rest;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.eclipse.microprofile.rest.client.inject.RestClient;
import org.junit.jupiter.api.BeforeEach;

import dev.processplatform.process.graph.domain.model.FieldCheck;
import dev.processplatform.task.adapters.out.persistence.InMemoryFieldCheckReceipts;
import dev.processplatform.task.adapters.out.persistence.InMemoryReceipts;
import dev.processplatform.task.adapters.out.persistence.InMemoryTasks;
import dev.processplatform.task.adapters.out.rest.AccessClient;
import dev.processplatform.task.core.domain.model.ActivationId;
import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.Authorship;
import dev.processplatform.task.core.domain.model.BoardId;
import dev.processplatform.task.core.domain.model.CardId;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.IdempotencyKey;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.ProcessRef;
import dev.processplatform.task.core.domain.model.RunId;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskCandidates;
import dev.processplatform.task.core.domain.model.TaskClaim;
import dev.processplatform.task.core.domain.model.TaskDispatch;
import dev.processplatform.task.core.domain.model.TaskForm;
import dev.processplatform.task.core.domain.model.TaskForm.ExceptionOption;
import dev.processplatform.task.core.domain.model.TaskForm.FieldType;
import dev.processplatform.task.core.domain.model.TaskForm.FormField;
import dev.processplatform.task.core.domain.model.TaskForm.Option;
import dev.processplatform.task.core.domain.model.TaskForm.Resolution;
import dev.processplatform.task.core.domain.model.TaskForm.StepKind;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import io.quarkus.test.InjectMock;
import io.smallrye.mutiny.Uni;
import jakarta.inject.Inject;
import jakarta.ws.rs.WebApplicationException;

/**
 * O que os testes das rotas dividem: a pessoa logada, as permissões, os papéis
 * e os agrupamentos que o {@code access} responde (por padrão, toda pessoa é
 * membro sem nenhum), as tarefas guardadas e os fakes em memória, esvaziados a
 * cada teste.
 */
abstract class ResourceTestBase {

  static final String TASKS = "/v1/workspaces/w-1/tasks";
  static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  static final RunId RUN = new RunId("r-1");
  static final List<String> ALL = List.of("tasks:read", "tasks:complete");
  static final Instant OPENED = Instant.parse("2026-12-10T12:00:00Z");
  static final String CHECK_MESSAGE = "CNPJ não encontrado";

  @InjectMock
  @RestClient
  AccessClient access;

  @Inject
  InMemoryTasks tasks;

  @Inject
  InMemoryReceipts receipts;

  @Inject
  InMemoryFieldCheckReceipts fieldCheckReceipts;

  private String person = "p-ana";

  @BeforeEach
  void startEmpty() {
    tasks.clear();
    receipts.clear();
    fieldCheckReceipts.clear();
    person = "p-ana";
    grant(ALL);
    when(access.member(anyString(), anyString(), anyString()))
        .thenAnswer(call -> Uni.createFrom()
            .item(member(call.getArgument(2), List.of(), List.of())));
  }

  void grant(List<String> permissions) {
    when(access.me(anyString())).thenReturn(Uni.createFrom()
        .item(new AccessClient.Me(person, List.of(
            new AccessClient.JoinedWorkspace("w-1", permissions)))));
  }

  /** A pessoa logada passa a ser outra, com essas permissões. */
  void actAs(String someone, List<String> permissions) {
    person = someone;
    grant(permissions);
  }

  /** A pessoa participa do workspace só com esses papéis. */
  void roles(String someone, String... roles) {
    when(access.member(anyString(), eq("w-1"), eq(someone)))
        .thenReturn(Uni.createFrom()
            .item(member(someone, List.of(roles), List.of())));
  }

  /** A pessoa participa do workspace só com esse agrupamento, sem papel. */
  void group(String someone, String kind, String id) {
    when(access.member(anyString(), eq("w-1"), eq(someone)))
        .thenReturn(Uni.createFrom().item(member(someone, List.of(),
            List.of(new AccessClient.MemberGroup(kind, id)))));
  }

  private static AccessClient.Member member(String someone,
      List<String> roles, List<AccessClient.MemberGroup> groups) {
    return new AccessClient.Member(someone, roles, groups);
  }

  /** A pessoa não participa do workspace: o access responde 404. */
  void outsider(String someone) {
    when(access.member(anyString(), eq("w-1"), eq(someone))).thenReturn(
        Uni.createFrom().failure(new WebApplicationException(404)));
  }

  /** A revisão gravada da tarefa, como o {@code If-Match} a leva. */
  String revisionOf(String task) {
    HumanTask stored = tasks.find(WORKSPACE, new TaskId(task)).await()
        .indefinitely();
    if (stored == null) {
      return "0";
    }
    return "\"" + stored.revision().value() + "\"";
  }

  /** A mesma tarefa, assumida pela pessoa e gravada de novo. */
  static HumanTask claimedBy(HumanTask task, String someone) {
    return new HumanTask(task.id(), task.workspace(), task.run(),
        task.activation(), task.card(), task.board(), task.process(),
        task.step(), task.stepName(), task.form(), task.state(),
        task.runPause(), task.decided(), task.openedAt(),
        task.revision().next(), task.rejection(), task.candidates(),
        Optional.of(new TaskClaim(new PersonId(someone), OPENED)),
        task.dueAt());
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

  static TaskForm itemForm() {
    return new TaskForm(StepKind.FOR_EACH, Resolution.COMPLETE, List.of(),
        List.of(), List.of(new FormField("f-price", "Preço",
            FieldType.NUMBER, true, List.of())),
        Map.of(), Optional.of(new TaskForm.Item(1, "Gráfica Sul")));
  }

  static TaskForm listForm() {
    return new TaskForm(StepKind.TASK, Resolution.COMPLETE, List.of(),
        List.of(), List.of(new FormField("f-items", "Itens", FieldType.LIST,
            true, List.of(), Optional.of(TaskForm.ItemType.NUMBER))),
        Map.of("f-items", List.of("1500", "2.5")));
  }

  static TaskForm partnersForm() {
    return new TaskForm(StepKind.TASK, Resolution.COMPLETE, List.of(),
        List.of(), List.of(new FormField("f-partners", "Sócios",
            FieldType.GROUP, true, List.of(), Optional.empty(),
            Optional.empty(), Optional.empty(),
            List.of(
                new FormField("s-name", "Nome", FieldType.TEXT, true,
                    List.of()),
                new FormField("s-share", "Cota", FieldType.NUMBER, false,
                    List.of()),
                new FormField("s-role", "Papel", FieldType.CHOICE, false,
                    List.of("Administrador", "Cotista"))))),
        Map.of());
  }

  /** O CNPJ, obrigatório, só aparece para a pessoa jurídica. */
  static TaskForm conditionalForm() {
    return new TaskForm(StepKind.TASK, Resolution.COMPLETE, List.of(),
        List.of(),
        List.of(
            new FormField("f-type", "Tipo", FieldType.CHOICE, true,
                List.of("PF", "PJ"), Optional.empty(), Optional.of("tipo"),
                Optional.empty()),
            new FormField("f-cnpj", "CNPJ", FieldType.TEXT, true, List.of(),
                Optional.empty(), Optional.of("cnpj"),
                Optional.of("formulario.tipo == \"PJ\""))),
        Map.of("f-cnpj", "00.000.000/0001-00"));
  }

  /** O CNPJ conclui sem resposta da API; o código, não. */
  static TaskForm checkedForm() {
    return new TaskForm(StepKind.TASK, Resolution.COMPLETE, List.of(),
        List.of(),
        List.of(new FormField("f-cnpj", "CNPJ", FieldType.TEXT, true,
            List.of(), Optional.empty(), Optional.empty(), Optional.empty(),
            List.of(), Optional.empty(),
            Optional.of(new FieldCheck("c-1", "/v1/{valor}", CHECK_MESSAGE,
                FieldCheck.ALLOW))),
            new FormField("f-code", "Código", FieldType.TEXT, false, List.of(),
                Optional.empty(), Optional.empty(), Optional.empty(),
                List.of(), Optional.empty(), Optional.of(new FieldCheck("c-1",
                    "/v1/{valor}", "Código inexistente", FieldCheck.BLOCK)))),
        Map.of());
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
    return store(token, board, form, minutesAfter, TaskAssignee.anyone(),
        Optional.empty());
  }

  /** A aprovação aberta no quadro b-1, do responsável e com o prazo dados. */
  HumanTask store(String token, TaskAssignee assignee,
      Optional<Instant> dueAt) {
    return store(token, "b-1", approvalForm(), 0, assignee, dueAt);
  }

  /** A aprovação aberta no quadro b-1, com esses candidatos. */
  HumanTask storeFor(String token, TaskAssignee... candidates) {
    Authorship assigner = new Authorship(WORKSPACE,
        Actor.of(new PersonId("p-chefe")), new IdempotencyKey("k-" + token),
        OPENED);
    HumanTask shared = store(token, "b-1", approvalForm(), 0)
        .reassign(new TaskCandidates(List.of(candidates)), assigner).state();
    tasks.put(WORKSPACE, shared);
    return shared;
  }

  HumanTask store(String token, String board, TaskForm form,
      long minutesAfter, TaskAssignee assignee, Optional<Instant> dueAt) {
    ActivationId activation = new ActivationId(token);
    TaskDispatch dispatch = new TaskDispatch(WORKSPACE,
        TaskId.of(RUN, activation), RUN, activation, new CardId("c-1"),
        new BoardId(board), new ProcessRef("p-buy", 2), "n-approve",
        "Aprovar compra", form, assignee, dueAt);
    Authorship by = new Authorship(WORKSPACE, Actor.system(),
        new IdempotencyKey("evt-" + token),
        OPENED.plusSeconds(minutesAfter * 60));
    HumanTask opened = HumanTask.open(dispatch, by).state();
    tasks.put(WORKSPACE, opened);
    return opened;
  }
}
