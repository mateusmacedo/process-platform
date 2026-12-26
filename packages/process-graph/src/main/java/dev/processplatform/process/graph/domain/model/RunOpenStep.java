package dev.processplatform.process.graph.domain.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Uma ficha da execução em andamento, com a etapa em que ela está e o que dá
 * para fazer ali, como o {@code engine-active.ts} do painel: é o que a tela
 * mostra para a pessoa agir.
 *
 * <p>
 * NOTE: {@code within} são os nomes dos subprocessos que contêm a etapa, do
 * mais externo ao mais próximo. A ficha em espera numa junção não tem ação;
 * a de escopo só aceita exceção. {@code initialValues} são os valores com
 * que os campos começam, pelo id do campo; os prazos podem faltar.
 * {@code assignee} é o responsável da tarefa humana e da aprovação, e falta
 * ({@code null}) nas demais etapas e quando o desenho não traz um válido.
 * {@code item} é o item do "para cada" que a ficha conclui, e falta nas
 * demais fichas. {@code eventName} é o evento que a espera por evento
 * aguarda, e falta nas demais fichas e quando o desenho não o define.
 * {@code candidates} são os candidatos da tarefa humana e da aprovação, que
 * valem no lugar do {@code assignee}: vazio é ninguém, e falta
 * ({@code null}) quando o desenho não usa candidatos.
 * {@code boundaryTimers} são os relógios armados das bordas da etapa, que
 * vencem sozinhos e por isso ficam fora das {@code exceptions}.
 */
public record RunOpenStep(String token, String step, NodeKind kind,
    String name, List<String> within, RunToken.State state,
    RunStep.Waiting waiting, RunStep.Resolution resolution,
    List<Choice> choices, boolean multiple,
    List<RunStep.Boundary> exceptions, List<StepField> fields,
    Map<String, Object> initialValues, String role, StepAssignee assignee,
    Times times, Item item, String eventName, StepCandidates candidates,
    StepInstance repetition, List<BoundaryTimer> boundaryTimers) {

  /** Uma borda da etapa com o relógio armado e o tempo dele. */
  public record BoundaryTimer(String exception, String name,
      boolean interrupting, RunTimer timer) {

    public BoundaryTimer {
      Objects.requireNonNull(exception, "exception");
      Objects.requireNonNull(timer, "timer");
    }
  }

  /**
   * O item de um "para cada": a posição dele na lista da fonte, a partir de
   * zero, e o valor (texto ou número).
   */
  public record Item(int index, Object value) {

    public Item {
      Objects.requireNonNull(value, "value");
    }
  }

  /** Uma saída que a escolha aceita, com o nome da tela. */
  public record Choice(String id, String name) {

    public Choice {
      Objects.requireNonNull(id, "id");
      Objects.requireNonNull(name, "name");
    }
  }

  /**
   * Os prazos da etapa, todos relativos à chegada: o de atendimento, o da
   * espera por evento e a espera do temporizador (duração ou data).
   * {@code timer} é o relógio armado da etapa que espera o tempo da definição
   * de evento dela, e falta ({@code null}) nas demais.
   */
  public record Times(Duration dueIn, Duration deadline, Duration duration,
      String until, RunTimer timer) {

    public static final Times NONE = new Times(null, null, null, null);

    /** Os prazos da etapa sem o tempo de uma definição de evento. */
    public Times(Duration dueIn, Duration deadline, Duration duration,
        String until) {
      this(dueIn, deadline, duration, until, null);
    }
  }

  public RunOpenStep {
    within = List.copyOf(within);
    choices = List.copyOf(choices);
    exceptions = List.copyOf(exceptions);
    fields = List.copyOf(fields);
    initialValues = Collections
        .unmodifiableMap(new LinkedHashMap<>(initialValues));
    boundaryTimers = List.copyOf(boundaryTimers);
  }

  /** A ficha sem relógio de borda armado. */
  public RunOpenStep(String token, String step, NodeKind kind, String name,
      List<String> within, RunToken.State state, RunStep.Waiting waiting,
      RunStep.Resolution resolution, List<Choice> choices, boolean multiple,
      List<RunStep.Boundary> exceptions, List<StepField> fields,
      Map<String, Object> initialValues, String role, StepAssignee assignee,
      Times times, Item item, String eventName, StepCandidates candidates,
      StepInstance repetition) {
    this(token, step, kind, name, within, state, waiting, resolution, choices,
        multiple, exceptions, fields, initialValues, role, assignee, times,
        item, eventName, candidates, repetition, List.of());
  }

  /** A etapa sem responsável, na forma de antes do {@code assignee}. */
  public RunOpenStep(String token, String step, NodeKind kind, String name,
      List<String> within, RunToken.State state, RunStep.Waiting waiting,
      RunStep.Resolution resolution, List<Choice> choices, boolean multiple,
      List<RunStep.Boundary> exceptions, List<StepField> fields,
      Map<String, Object> initialValues, String role, Times times) {
    this(token, step, kind, name, within, state, waiting, resolution, choices,
        multiple, exceptions, fields, initialValues, role, null, times);
  }

  /** A ficha que não aguarda evento. */
  public RunOpenStep(String token, String step, NodeKind kind, String name,
      List<String> within, RunToken.State state, RunStep.Waiting waiting,
      RunStep.Resolution resolution, List<Choice> choices, boolean multiple,
      List<RunStep.Boundary> exceptions, List<StepField> fields,
      Map<String, Object> initialValues, String role, StepAssignee assignee,
      Times times, Item item) {
    this(token, step, kind, name, within, state, waiting, resolution, choices,
        multiple, exceptions, fields, initialValues, role, assignee, times,
        item, null);
  }

  /** A ficha que não é de item de um "para cada". */
  public RunOpenStep(String token, String step, NodeKind kind, String name,
      List<String> within, RunToken.State state, RunStep.Waiting waiting,
      RunStep.Resolution resolution, List<Choice> choices, boolean multiple,
      List<RunStep.Boundary> exceptions, List<StepField> fields,
      Map<String, Object> initialValues, String role, StepAssignee assignee,
      Times times) {
    this(token, step, kind, name, within, state, waiting, resolution, choices,
        multiple, exceptions, fields, initialValues, role, assignee, times,
        null);
  }

  /** A ficha que não é instância de uma etapa que se repete. */
  public RunOpenStep(String token, String step, NodeKind kind, String name,
      List<String> within, RunToken.State state, RunStep.Waiting waiting,
      RunStep.Resolution resolution, List<Choice> choices, boolean multiple,
      List<RunStep.Boundary> exceptions, List<StepField> fields,
      Map<String, Object> initialValues, String role, StepAssignee assignee,
      Times times, Item item, String eventName, StepCandidates candidates) {
    this(token, step, kind, name, within, state, waiting, resolution, choices,
        multiple, exceptions, fields, initialValues, role, assignee, times,
        item, eventName, candidates, null);
  }

  /** A etapa que não usa candidatos. */
  public RunOpenStep(String token, String step, NodeKind kind, String name,
      List<String> within, RunToken.State state, RunStep.Waiting waiting,
      RunStep.Resolution resolution, List<Choice> choices, boolean multiple,
      List<RunStep.Boundary> exceptions, List<StepField> fields,
      Map<String, Object> initialValues, String role, StepAssignee assignee,
      Times times, Item item, String eventName) {
    this(token, step, kind, name, within, state, waiting, resolution, choices,
        multiple, exceptions, fields, initialValues, role, assignee, times,
        item, eventName, null);
  }
}
