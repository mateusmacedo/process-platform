package dev.processplatform.task.adapters.in.rest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import com.fasterxml.jackson.annotation.JsonInclude;

import dev.processplatform.task.core.domain.model.Decided;
import dev.processplatform.task.core.domain.model.GroupId;
import dev.processplatform.task.core.domain.model.GroupKind;
import dev.processplatform.task.core.domain.model.GroupRef;
import dev.processplatform.task.core.domain.model.HumanTask;
import dev.processplatform.task.core.domain.model.PersonId;
import dev.processplatform.task.core.domain.model.ProcessData;
import dev.processplatform.task.core.domain.model.TaskAssignee;
import dev.processplatform.task.core.domain.model.TaskCandidates;
import dev.processplatform.task.core.domain.model.TaskClaim;
import dev.processplatform.task.core.domain.model.TaskForm;
import dev.processplatform.task.core.domain.model.TaskId;
import dev.processplatform.task.core.domain.model.TaskPresentation;

/**
 * A tarefa humana de uma etapa, como a pessoa a vê: a execução, o cartão e o
 * quadro a que pertence, a etapa com o que dá para fazer nela e os valores
 * com que os campos começam ({@code initialValues}, pelo id do campo: o texto
 * do campo, a marca da caixa ou a lista dos textos dos itens, calculados pelo
 * interpretador), a última
 * decisão, quando houver, por que o processo a recusou ({@code rejection}),
 * até a pessoa decidir de novo, quem pode assumi-la ({@code candidates}, até
 * 20, e nenhum na que ainda espera uma indicação), se quem pede responde por
 * ela ({@code eligible}, pela regra que assume
 * e decide, sem dizer se ela está livre nem se a pessoa tem a permissão), quem
 * a assumiu ({@code claim}), quando ela vence ({@code dueAt}), na tarefa
 * de um item de um "para cada", o item ({@code item}), na da etapa que se
 * repete, a instância ({@code repetition}) e, na tarefa com
 * descrição, como a de compensação (ADR 0043), o texto ({@code description}).
 * O assunto ({@code subject}) é o que a execução calculou na abertura ou, sem
 * ele, o nome da etapa; as instruções ({@code instructions}) e o resultado
 * esperado ({@code expectedResult}) são os do desenho.
 * Os atributos de instância da User Task do BPMN são a prioridade
 * ({@code priority}, de 0, a mais alta, a 10), o estado no ciclo de vida de
 * Activity ({@code activityState}, derivado de {@code state}) e o dono efetivo
 * ({@code actualOwner}, o ID interno de quem assumiu a tarefa).
 *
 * <p>
 * NOTE: sem dado técnico do motor: a ficha da ativação e a pausa da execução
 * com a versão dela ficam fora; o estado {@code blocked} já diz que a execução
 * está pausada. A revisão ({@code revision}) é a que volta no
 * {@code If-Match} de quem muda a tarefa.
 *
 * <p>
 * NOTE: os dados do processo ({@code processData}) só vêm no detalhe da tarefa,
 * e só quando ela os tem; as listas e as respostas dos comandos não os trazem.
 */
public record TaskResponse(String taskId, String runId, String cardId,
    String boardId, String processId, int processVersion, String step,
    String stepName,
    @Schema(enumeration = {
        "open", "blocked", "decided", "superseded", "closed",
        "expired"}) String state,
    @Schema(enumeration = {"task", "human-task", "approval", "decision",
        "inclusive-split", "subprocess", "automated-task", "send-message",
        "timer", "wait-event", "for-each", "compensation",
        "ad-hoc"}) String nodeKind,
    @Schema(enumeration = {"complete", "choose"}) String resolution,
    List<StepOption> choices, List<StepException> exceptions,
    List<StepField> fields, Map<String, Object> initialValues,
    @Schema(nullable = true) Decision decision,
    String openedAt, @Schema(nullable = true) String rejection,
    List<Candidate> candidates, boolean eligible,
    @Schema(nullable = true) Claim claim,
    @Schema(nullable = true) String dueAt,
    @Schema(nullable = true) String successor,
    @Schema(nullable = true) Item item,
    @Schema(nullable = true) String description, String subject,
    @Schema(nullable = true) String instructions,
    @Schema(nullable = true) String expectedResult,
    @Schema(minimum = "0", maximum = "10") int priority,
    @Schema(enumeration = {
        "active", "completed", "terminated"}) String activityState,
    @Schema(nullable = true) String actualOwner, long revision,
    @JsonInclude(JsonInclude.Include.NON_NULL) ProcessDataResponse processData,
    @JsonInclude(JsonInclude.Include.NON_NULL) TaskRepetitionResponse repetition) {

  /**
   * O item de um "para cada" que a tarefa conclui: a posição na lista da
   * fonte, a partir de zero, e o valor, texto ou número.
   */
  public record Item(int index, Object value) {
  }

  private static final String PERSON = "person";
  private static final String ROLE = "role";
  private static final String ANYONE = "anyone";

  /**
   * Quem pode assumir a tarefa: uma pessoa ({@code person}, pelo ID interno),
   * um papel do workspace ({@code role}, pelo ID), um agrupamento do diretório
   * ({@code group}, {@code position} ou {@code unit}, pelo ID) ou qualquer
   * membro com a permissão ({@code anyone}, sem {@code id}).
   */
  public record Candidate(
      @Schema(enumeration = {
          "person", "role", "group", "position", "unit",
          "anyone"}) String kind,
      @Schema(nullable = true) String id) {

    static Candidate of(TaskAssignee assignee) {
      return switch (assignee) {
        case TaskAssignee.Person person ->
          new Candidate(PERSON, person.person().value());
        case TaskAssignee.Role role ->
          new Candidate(ROLE, role.role().value());
        case TaskAssignee.Group(GroupRef(GroupKind kind, GroupId(String id))) ->
          new Candidate(kind.value(), id);
        case TaskAssignee.Anyone anyone -> new Candidate(ANYONE, null);
      };
    }
  }

  /** Quem assumiu a tarefa, pelo ID interno, e quando. */
  public record Claim(String personId, String claimedAt) {

    static Claim of(TaskClaim claim) {
      return new Claim(claim.person().value(), claim.at().toString());
    }
  }

  /** Uma saída que a escolha aceita. */
  public record StepOption(String id, String name) {
  }

  /**
   * Uma exceção que dá para acionar: a interruptiva encerra a etapa; a não
   * interruptiva abre o caminho dela e deixa a tarefa aberta.
   */
  public record StepException(String id, String name, boolean interrupting) {
  }

  /**
   * Um campo a preencher; {@code options} só aparece na lista de opções
   * ({@code choice}), o único campo que o núcleo deixa ter opções,
   * {@code itemType}, o tipo dos itens, só na lista ({@code list}),
   * {@code fields}, os subcampos que cada linha repete, só no grupo
   * ({@code group}, ADR 0041),
   * {@code visibleWhen}, a regra que mostra o campo, só no campo que tem uma,
   * {@code key}, o nome que as regras citam, só no formulário com alguma regra
   * (ADR 0019), e {@code file}, o que o campo aceita, só no de arquivo (ADR
   * 0053).
   */
  public record StepField(String id, String label,
      @Schema(enumeration = {
          "text", "long-text", "number", "date", "choice", "checkbox",
          "list", "group", "file"}) String type,
      boolean required,
      @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> options,
      @JsonInclude(JsonInclude.Include.NON_NULL) @Schema(enumeration = {
          "text", "number", "date"}) String itemType,
      @JsonInclude(JsonInclude.Include.NON_NULL) String key,
      @JsonInclude(JsonInclude.Include.NON_NULL) String visibleWhen,
      @JsonInclude(JsonInclude.Include.NON_EMPTY) List<StepField> fields,
      @JsonInclude(JsonInclude.Include.NON_NULL) FileLimits file,
      @JsonInclude(JsonInclude.Include.NON_NULL) Check check) {
  }

  /** A conferência do valor do campo numa API (ADR 0054). */
  public record Check(String connectionId, String path, String message,
      @Schema(enumeration = {
          "allow", "block"}) String whenUnavailable) {
  }

  /** O que o campo de arquivo aceita. */
  public record FileLimits(List<String> types, int maxBytes) {
  }

  /**
   * O que a pessoa decidiu: a ação, as saídas escolhidas, os valores pelo id
   * do campo, a nota e a exceção acionada, quem decidiu e quando.
   */
  public record Decision(
      @Schema(enumeration = {
          "complete", "choose", "raise"}) String action,
      List<String> exits,
      Map<String, Object> values, @Schema(nullable = true) String note,
      @Schema(nullable = true) String exception, String decidedBy,
      String decidedAt,
      @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> uncheckedFields) {

    static Decision of(Decided decided) {
      return new Decision(decided.decision().action().value(),
          decided.decision().exits(), decided.decision().values(),
          decided.decision().note().orElse(null),
          decided.decision().exception().orElse(null), decided.by().value(),
          decided.at().toString(), decided.uncheckedFields());
    }
  }

  /** A tarefa sem os dados do processo, como nas listas e nos comandos. */
  static TaskResponse of(HumanTask task, boolean eligible) {
    return of(task, eligible, ProcessData.NONE);
  }

  static TaskResponse of(HumanTask task, boolean eligible, ProcessData data) {
    TaskForm form = task.form();
    TaskPresentation presentation = form.presentation();
    return new TaskResponse(task.id().value(), task.run().value(),
        task.card().value(), task.board().value(), task.process().processId(),
        task.process().version(), task.step(), task.stepName(),
        task.state().value(), form.kind().value(), form.resolution().value(),
        options(form.choices()), exceptions(form.exceptions()),
        fields(form.fields()), form.initialValues(),
        task.decided().map(Decision::of).orElse(null),
        task.openedAt().toString(), task.rejection().orElse(null),
        candidates(task.candidates()), eligible,
        task.claim().map(Claim::of).orElse(null),
        task.dueAt().map(Object::toString).orElse(null),
        task.successor().map(TaskId::value).orElse(null),
        form.item().map(item -> new Item(item.index(), item.value()))
            .orElse(null),
        form.description().orElse(null), task.subject(),
        presentation.instructions().orElse(null),
        presentation.expectedResult().orElse(null), task.priority().value(),
        task.activityState().value(),
        task.actualOwner().map(PersonId::value).orElse(null),
        task.revision().value(),
        data.isEmpty() ? null : ProcessDataResponse.of(data),
        form.repetition().map(TaskRepetitionResponse::of).orElse(null));
  }

  private static List<Candidate> candidates(TaskCandidates candidates) {
    List<Candidate> shown = new ArrayList<>();
    for (TaskAssignee assignee : candidates.assignees()) {
      shown.add(Candidate.of(assignee));
    }
    return shown;
  }

  private static List<StepException> exceptions(
      List<TaskForm.ExceptionOption> exceptions) {
    List<StepException> shown = new ArrayList<>();
    for (TaskForm.ExceptionOption exception : exceptions) {
      shown.add(new StepException(exception.id(), exception.name(),
          exception.interrupting()));
    }
    return shown;
  }

  private static List<StepOption> options(List<TaskForm.Option> options) {
    List<StepOption> shown = new ArrayList<>();
    for (TaskForm.Option option : options) {
      shown.add(new StepOption(option.id(), option.name()));
    }
    return shown;
  }

  private static List<StepField> fields(List<TaskForm.FormField> fields) {
    List<StepField> shown = new ArrayList<>();
    for (TaskForm.FormField field : fields) {
      shown.add(new StepField(field.id(), field.label(), field.type().value(),
          field.required(), field.options(),
          field.itemType().map(TaskForm.ItemType::value).orElse(null),
          field.key().orElse(null), field.visibleWhen().orElse(null),
          fields(field.fields()),
          field.file()
              .map(file -> new FileLimits(file.types(), file.maxBytes()))
              .orElse(null),
          field.check()
              .map(check -> new Check(check.connectionId(), check.path(),
                  check.message(), check.whenUnavailable()))
              .orElse(null)));
    }
    return shown;
  }
}
