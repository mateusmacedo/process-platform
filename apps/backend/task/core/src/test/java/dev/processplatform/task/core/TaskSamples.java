package dev.processplatform.task.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.cel.CelExpressionEngine;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.process.graph.domain.model.FileRules;
import dev.processplatform.task.core.domain.model.ActivationId;
import dev.processplatform.task.core.domain.model.Actor;
import dev.processplatform.task.core.domain.model.Authorship;
import dev.processplatform.task.core.domain.model.BoardId;
import dev.processplatform.task.core.domain.model.Caller;
import dev.processplatform.task.core.domain.model.CardId;
import dev.processplatform.task.core.domain.model.CommandContext;
import dev.processplatform.task.core.domain.model.GroupId;
import dev.processplatform.task.core.domain.model.GroupKind;
import dev.processplatform.task.core.domain.model.GroupRef;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.IdempotencyKey;
import dev.processplatform.task.core.domain.model.Occurrence;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.ProcessData;
import dev.processplatform.task.core.domain.model.ProcessRef;
import dev.processplatform.task.core.domain.model.RoleId;
import dev.processplatform.task.core.domain.model.RunId;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskCandidates;
import dev.processplatform.task.core.domain.model.TaskClaim;
import dev.processplatform.task.core.domain.model.TaskDecision;
import dev.processplatform.task.core.domain.model.TaskDecision.Action;
import dev.processplatform.task.core.domain.model.TaskDispatch;
import dev.processplatform.task.core.domain.model.TaskForm;
import dev.processplatform.task.core.domain.model.TaskForm.ExceptionOption;
import dev.processplatform.task.core.domain.model.TaskForm.FieldType;
import dev.processplatform.task.core.domain.model.TaskForm.FormField;
import dev.processplatform.task.core.domain.model.TaskForm.Option;
import dev.processplatform.task.core.domain.model.TaskForm.Resolution;
import dev.processplatform.task.core.domain.model.TaskForm.StepKind;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.TaskPriority;
import dev.processplatform.task.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/** A tarefa de aprovar uma compra e o que os testes do núcleo usam em comum. */
public final class TaskSamples {

  public static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");
  public static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
  public static final WorkspaceId WORKSPACE = new WorkspaceId("w-1");
  public static final RunId RUN = new RunId("r-1");
  public static final ActivationId TOKEN_1 = new ActivationId("token-1");
  public static final ActivationId TOKEN_2 = new ActivationId("token-2");
  public static final TaskId TASK = TaskId.of(RUN, TOKEN_1);
  public static final CardId CARD = new CardId("c-1");
  public static final BoardId BOARD = new BoardId("b-1");
  public static final ProcessRef PROCESS = new ProcessRef("p-buy", 2);
  public static final PersonId ANA = new PersonId("p-ana");
  public static final PersonId BRUNO = new PersonId("p-bruno");
  public static final RoleId BUYERS = new RoleId("role-buyers");
  public static final RoleId LAWYERS = new RoleId("role-lawyers");
  /** Um grupo, um cargo e uma unidade do diretório do workspace. */
  public static final GroupRef LEGAL = new GroupRef(GroupKind.GROUP,
      new GroupId("g-legal"));
  public static final GroupRef MANAGER = new GroupRef(GroupKind.POSITION,
      new GroupId("pos-manager"));
  public static final GroupRef SOUTH = new GroupRef(GroupKind.UNIT,
      new GroupId("u-south"));
  /** O CEL de verdade, que avalia as regras de exibição dos campos. */
  public static final ExpressionEngine EXPRESSIONS = new CelExpressionEngine();

  private TaskSamples() {
  }

  /** A aprovação: escolhe entre aprovar e recusar, com nota obrigatória. */
  public static TaskForm approvalForm() {
    return new TaskForm(StepKind.APPROVAL, Resolution.CHOOSE,
        List.of(new Option("x-ok", "Aprovar"),
            new Option("x-no", "Recusar")),
        List.of(new ExceptionOption("e-late", "Atrasou", true)),
        List.of(
            new FormField("f-note", "Nota", FieldType.TEXT, true, List.of()),
            new FormField("f-cc", "", FieldType.TEXT, false, List.of())),
        Map.of());
  }

  /** A etapa simples: conclui e segue, com um campo obrigatório sem rótulo. */
  public static TaskForm simpleForm() {
    return new TaskForm(StepKind.TASK, Resolution.COMPLETE, List.of(),
        List.of(), List.of(
            new FormField("f-1", "", FieldType.NUMBER, true, List.of())),
        Map.of());
  }

  /**
   * O cadastro de fornecedor: o CNPJ, obrigatório, só aparece para a pessoa
   * jurídica, o porte, só com o CNPJ, e o último campo não tem rótulo.
   */
  public static TaskForm supplierForm() {
    return new TaskForm(StepKind.TASK, Resolution.COMPLETE, List.of(),
        List.of(),
        List.of(
            supplierField("f-type", "Tipo", true, "tipo", null),
            supplierField("f-cnpj", "CNPJ", true, "cnpj",
                "formulario.tipo == \"PJ\""),
            supplierField("f-size", "Porte", false, "porte",
                "formulario.cnpj != \"\""),
            supplierField("f-name", "", true, "nome", null)),
        Map.of("f-cnpj", "00.000.000/0001-00"));
  }

  private static FormField supplierField(String id, String label,
      boolean required, String key, String visibleWhen) {
    return new FormField(id, label, FieldType.TEXT, required, List.of(),
        Optional.empty(), Optional.of(key), Optional.ofNullable(visibleWhen));
  }

  /** Um contrato obrigatório em PDF e um anexo que só o "sim" mostra. */
  public static TaskForm contractForm() {
    return new TaskForm(StepKind.TASK, Resolution.COMPLETE, List.of(),
        List.of(),
        List.of(
            new FormField("f-has", "Tem anexo", FieldType.CHECKBOX, false,
                List.of(), Optional.empty(), Optional.of("temAnexo"),
                Optional.empty()),
            fileField("f-contract", "Contrato", true, "contrato", null),
            fileField("f-extra", "Anexo", false, "anexo",
                "formulario.temAnexo == true")),
        Map.of());
  }

  private static FormField fileField(String id, String label,
      boolean required, String key, String visibleWhen) {
    return new FormField(id, label, FieldType.FILE, required, List.of(),
        Optional.empty(), Optional.of(key), Optional.ofNullable(visibleWhen),
        List.of(), Optional.of(new FileRules(List.of("pdf"), 1_000)));
  }

  /** Os sócios de um cadastro: uma linha com nome, cota e assinatura. */
  public static TaskForm partnersForm() {
    return new TaskForm(StepKind.TASK, Resolution.COMPLETE, List.of(),
        List.of(), List.of(partnersField(true, Optional.empty())),
        Map.of());
  }

  public static FormField partnersField(boolean required,
      Optional<String> visibleWhen) {
    return new FormField("f-partners", "Sócios", FieldType.GROUP, required,
        List.of(), Optional.empty(), Optional.of("socios"), visibleWhen,
        List.of(
            new FormField("s-name", "", FieldType.TEXT, true, List.of()),
            new FormField("s-share", "Cota", FieldType.NUMBER, false,
                List.of()),
            new FormField("s-signs", "Assina", FieldType.CHECKBOX, false,
                List.of())));
  }

  /** A decisão inclusiva: aceita mais de uma saída. */
  public static TaskForm splitForm() {
    return new TaskForm(StepKind.INCLUSIVE_SPLIT, Resolution.CHOOSE,
        List.of(new Option("x-a", "A"), new Option("x-b", "B")), List.of(),
        List.of(), Map.of());
  }

  public static TaskDispatch dispatch(ActivationId activation,
      TaskForm form) {
    return new TaskDispatch(WORKSPACE, TaskId.of(RUN, activation), RUN,
        activation, CARD, BOARD, PROCESS, "n-approve", "Aprovar compra",
        form);
  }

  /** O pedido com a prioridade do desenho e os dados do processo. */
  public static TaskDispatch dispatch(TaskPriority priority,
      ProcessData data) {
    return new TaskDispatch(WORKSPACE, TASK, RUN, TOKEN_1, CARD, BOARD,
        PROCESS, "n-approve", "Aprovar compra", approvalForm(),
        TaskCandidates.anyone(), Optional.empty(), priority, data);
  }

  /** O pedido com os candidatos do desenho. */
  public static TaskDispatch dispatch(TaskCandidates candidates) {
    return new TaskDispatch(WORKSPACE, TASK, RUN, TOKEN_1, CARD, BOARD,
        PROCESS, "n-approve", "Aprovar compra", approvalForm(), candidates,
        Optional.empty(), TaskPriority.DEFAULT, ProcessData.NONE);
  }

  /** O que uma etapa de pedido deixou para a aprovação. */
  public static ProcessData orderData() {
    ProcessData.Field item = new ProcessData.Field("f-item", "Item", "text",
        Optional.empty(), List.of(), "Notebook");
    return new ProcessData(List.of(),
        List.of(new ProcessData.Step("n-order", "Registrar pedido",
            List.of(item))),
        0);
  }

  public static HumanTask openTask(TaskForm form) {
    return HumanTask.open(dispatch(TOKEN_1, form), bySystem("evt-dispatch"))
        .state();
  }

  /** A mesma tarefa, gravada de novo por outro pedido. */
  public static HumanTask nextRevision(HumanTask task) {
    return new HumanTask(task.id(), task.workspace(), task.run(),
        task.activation(), task.card(), task.board(), task.process(),
        task.step(), task.stepName(), task.form(), task.state(),
        task.runPause(), task.decided(), task.openedAt(),
        task.revision().next(), task.rejection(), task.candidates(),
        task.claim(), task.dueAt());
  }

  /** A aprovação aberta, de um responsável e com o prazo, quando há. */
  public static HumanTask openTask(TaskAssignee assignee,
      Optional<Instant> dueAt) {
    TaskDispatch base = dispatch(TOKEN_1, approvalForm());
    TaskDispatch dispatched = new TaskDispatch(base.workspace(), base.task(),
        base.run(), base.activation(), base.card(), base.board(),
        base.process(), base.step(), base.stepName(), base.form(), assignee,
        dueAt);
    return HumanTask.open(dispatched, bySystem("evt-dispatch")).state();
  }

  /** A tarefa avulsa: só conclui, com a resposta opcional, e tem prazo. */
  public static HumanTask openAdHocTask(Instant dueAt) {
    TaskForm form = new TaskForm(StepKind.AD_HOC, Resolution.COMPLETE,
        List.of(), List.of(), List.of(new FormField("answer", "Resposta",
            FieldType.LONG_TEXT, false, List.of())),
        Map.of());
    TaskDispatch base = dispatch(TOKEN_1, form);
    return HumanTask.open(new TaskDispatch(base.workspace(), base.task(),
        base.run(), base.activation(), base.card(), base.board(),
        base.process(), base.step(), base.stepName(), base.form(),
        TaskAssignee.anyone(), Optional.of(dueAt)),
        bySystem("evt-dispatch")).state();
  }

  /** A aprovação aberta, com esses candidatos indicados por quem distribui. */
  public static HumanTask openTaskFor(TaskAssignee... candidates) {
    return openTask(approvalForm())
        .reassign(new TaskCandidates(List.of(candidates)), byAna("k-assign"))
        .state();
  }

  /** A tarefa assumida pela pessoa, no instante dos testes. */
  public static HumanTask claimedBy(HumanTask task, PersonId person) {
    return new HumanTask(task.id(), task.workspace(), task.run(),
        task.activation(), task.card(), task.board(), task.process(),
        task.step(), task.stepName(), task.form(), task.state(),
        task.runPause(), task.decided(), task.openedAt(), task.revision(),
        task.rejection(), task.candidates(),
        Optional.of(new TaskClaim(person, NOW)), task.dueAt());
  }

  /** Quem pede sem distribuir as tarefas, com esses papéis. */
  public static Caller caller(PersonId person, RoleId... roles) {
    return new Caller(person, Set.of(roles), Set.of(), false);
  }

  /** Quem pede sem distribuir as tarefas, com esses agrupamentos. */
  public static Caller callerIn(PersonId person, GroupRef... groups) {
    return new Caller(person, Set.of(), Set.of(groups), false);
  }

  public static TaskDecision choose(String... exits) {
    return new TaskDecision(Action.CHOOSE, List.of(exits),
        Map.of("f-note", "ok"), Optional.of("Pode comprar"),
        Optional.empty());
  }

  public static TaskDecision complete(Map<String, Object> values) {
    return new TaskDecision(Action.COMPLETE, List.of(), values,
        Optional.empty(), Optional.empty());
  }

  public static TaskDecision raise(String exception) {
    return new TaskDecision(Action.RAISE, List.of(), Map.of(),
        Optional.empty(), Optional.of(exception));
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
    return new Occurrence(WORKSPACE.value(), TASK.value(), actor, cause,
        NOW.toString());
  }

  public static <T> T await(Uni<T> uni) {
    return uni.await().indefinitely();
  }

  public static TaskError assertFails(TaskError.Code code, Uni<?> uni) {
    TaskError error = assertThrows(TaskError.class,
        () -> uni.await().indefinitely());
    assertEquals(code, error.code());
    return error;
  }

  public static TaskError assertRefused(TaskError.Code code,
      Runnable action) {
    TaskError error = assertThrows(TaskError.class, action::run);
    assertEquals(code, error.code());
    return error;
  }
}
