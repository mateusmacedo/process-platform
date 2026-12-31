package dev.processplatform.assistance.core.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;

import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * A explicação do caminho de um cartão, em dado estruturado; a frase é do
 * painel. Ela só mostra o que está registrado: não reavalia condição nem deduz
 * causa, e o que os registros não demonstram sai em {@code limitations}.
 */
public record PathExplanation(String cardId, Optional<String> runId,
    Optional<String> processId, OptionalInt processVersion,
    Instant generatedAt, List<Statement> statements,
    List<Limitation> limitations, List<LinkedRun> linkedRuns,
    List<Unreadable> unreadable, List<Action> actions) {

  private static final String RUN_ID = "runId";

  public enum StatementKind {
    CARD("card"),
    START("start"),
    DECISION("decision"),
    STEP_COMPLETED("step_completed"),
    WAITING("waiting"),
    CLOSING("closing");

    private final String value;

    StatementKind(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  public enum ReferenceKind {
    CARD("card"),
    RUN("run"),
    VERSION("version"),
    EVENT("event"),
    ACTIVATION("activation"),
    TASK("task");

    private final String value;

    ReferenceKind(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  public enum RuleMode {
    AUTOMATIC("automatic"),
    MANUAL("manual");

    private final String value;

    RuleMode(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  /** A lista fechada do que a explicação não pode afirmar. */
  public enum LimitationCode {
    VALUE_MAY_HAVE_CHANGED("value_may_have_changed",
        "O valor mostrado pode não ser o da hora da decisão."),
    REPEATED_STEP("repeated_step",
        "A etapa decidiu mais de uma vez; o dado aparece só como último "
            + "registro."),
    CONDITION_NOT_RECORDED("condition_not_recorded",
        "Os registros guardam a saída seguida, e não a avaliação da condição."),
    DECISION_REASON_NOT_RECORDED("decision_reason_not_recorded",
        "Os registros não dizem por que a decisão ficou com uma pessoa."),
    MANUAL_CHOICE("manual_choice",
        "A saída foi escolha de uma pessoa."),
    DATA_MISSING("data_missing",
        "A regra lê um dado que não está registrado."),
    UNCHECKED_FIELD("unchecked_field",
        "O dado passou sem conferência."),
    DEFINITION_UNAVAILABLE("definition_unavailable",
        "A definição do processo não pôde ser lida; faltam a regra e os "
            + "rótulos."),
    REFERENCES_UNKNOWN("references_unknown",
        "Não foi possível saber quais dados a expressão lê."),
    TASKS_TRUNCATED("tasks_truncated",
        "Há tarefas abertas no quadro que não foram consultadas."),
    TIMELINE_TRUNCATED("timeline_truncated",
        "A linha do tempo não foi lida por inteiro."),
    MIGRATED_RUN("migrated_run",
        "A execução foi migrada; o que veio antes está na execução anterior."),
    CHILD_RUN_NOT_EXPLAINED("child_run_not_explained",
        "O subprocesso chamado tem execução própria, que não entra nesta "
            + "explicação."),
    INCIDENT_OPEN("incident_open",
        "Há um incidente aberto; a causa não é deduzida aqui."),
    CANDIDATE_REASON_NOT_RECORDED("candidate_reason_not_recorded",
        "Os registros não dizem por que o responsável ou os candidatos "
            + "foram escolhidos."),
    SOURCE_UNAVAILABLE("source_unavailable",
        "Uma das fontes não respondeu.");

    private final String value;
    private final String text;

    LimitationCode(String value, String text) {
      this.value = value;
      this.text = text;
    }

    public String value() {
      return value;
    }

    public String text() {
      return text;
    }
  }

  public enum Source {
    EXECUTION("execution", "A leitura da execução não se completou."),
    DEFINITION("definition",
        "A leitura da definição do processo não se completou."),
    TASKS("tasks", "A leitura das tarefas não se completou.");

    private final String value;
    private final String silence;

    Source(String value, String silence) {
      this.value = value;
      this.silence = silence;
    }

    public String value() {
      return value;
    }

    public String silence() {
      return silence;
    }
  }

  public enum LinkKind {
    PARENT("parent"),
    MIGRATED_FROM("migratedFrom"),
    CHILD("child");

    private final String value;

    LinkKind(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  public enum ActionKind {
    OPEN_TASK("openTask"),
    PROPOSE_ADJUSTMENT("proposeAdjustment"),
    EXPLAIN_RUN("explainRun");

    private final String value;

    ActionKind(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  public record Reference(ReferenceKind kind, String id) {

    public Reference {
      Objects.requireNonNull(kind, "kind");
      Objects.requireNonNull(id, "id");
    }
  }

  /**
   * Uma afirmação, sempre com ao menos uma referência: sem ela, não é emitida.
   *
   * @param data
   *          o valor registrado dos dados que a regra lê ou que a etapa gravou
   * @param takenExits
   *          os ids das saídas do registro que a afirmação cita
   */
  public record Statement(StatementKind kind, Optional<String> step,
      Optional<String> stepName, Optional<Rule> rule, List<Datum> data,
      List<String> takenExits, Optional<String> note,
      Optional<CardPlace> card, Optional<Waiting> waiting,
      Optional<String> closingCause, List<Reference> references) {

    public Statement {
      Objects.requireNonNull(kind, "kind");
      Objects.requireNonNull(step, "step");
      Objects.requireNonNull(stepName, "stepName");
      Objects.requireNonNull(rule, "rule");
      data = List.copyOf(data);
      takenExits = List.copyOf(takenExits);
      Objects.requireNonNull(note, "note");
      Objects.requireNonNull(card, "card");
      Objects.requireNonNull(waiting, "waiting");
      Objects.requireNonNull(closingCause, "closingCause");
      references = List.copyOf(references);
      if (references.isEmpty()) {
        throw new IllegalArgumentException("a afirmação exige referência");
      }
    }
  }

  /** A regra da etapa na versão executada. */
  public record Rule(RuleMode mode, List<Exit> exits) {

    public Rule {
      Objects.requireNonNull(mode, "mode");
      exits = List.copyOf(exits);
    }
  }

  /** A saída padrão e a da escolha manual não têm condição. */
  public record Exit(String id, String name, Optional<String> condition,
      boolean isDefault) {

    public Exit {
      Objects.requireNonNull(id, "id");
      Objects.requireNonNull(name, "name");
      Objects.requireNonNull(condition, "condition");
    }
  }

  /**
   * Um valor registrado.
   *
   * @param step
   *          o {@code dataKey} da etapa que forneceu o dado
   * @param lastRecord
   *          a etapa decidiu mais de uma vez, e este é só o último registro
   */
  public record Datum(String step, String key, String label, Object value,
      boolean lastRecord) {

    public Datum {
      Objects.requireNonNull(step, "step");
      Objects.requireNonNull(key, "key");
      Objects.requireNonNull(label, "label");
    }
  }

  public record CardPlace(String columnId, Optional<String> typeId) {

    public CardPlace {
      Objects.requireNonNull(columnId, "columnId");
      Objects.requireNonNull(typeId, "typeId");
    }
  }

  /**
   * O que a tarefa em espera mostra, quando ela pôde ser lida.
   *
   * @param eligible
   *          se quem pede pode responder hoje
   * @param candidates
   *          os registrados na abertura
   */
  public record Waiting(Optional<String> taskId, boolean eligible,
      List<PathExplanationTask.Candidate> candidates,
      Optional<String> claimedBy) {

    public Waiting {
      Objects.requireNonNull(taskId, "taskId");
      candidates = List.copyOf(candidates);
      Objects.requireNonNull(claimedBy, "claimedBy");
    }
  }

  public record Limitation(LimitationCode code, Optional<String> step,
      Optional<Reference> reference, Optional<Source> source) {

    public Limitation {
      Objects.requireNonNull(code, "code");
      Objects.requireNonNull(step, "step");
      Objects.requireNonNull(reference, "reference");
      Objects.requireNonNull(source, "source");
    }

    public Limitation(LimitationCode code, Optional<String> step,
        Optional<Reference> reference) {
      this(code, step, reference, Optional.empty());
    }

    public static Limitation silent(Source source) {
      return new Limitation(LimitationCode.SOURCE_UNAVAILABLE,
          Optional.empty(), Optional.empty(), Optional.of(source));
    }

    public String text() {
      return source.map(Source::silence).orElseGet(code::text);
    }
  }

  /** Outra execução ligada a esta, que a explicação só cita. */
  public record LinkedRun(LinkKind kind, String runId, Optional<String> step) {

    public LinkedRun {
      Objects.requireNonNull(kind, "kind");
      Objects.requireNonNull(runId, RUN_ID);
      Objects.requireNonNull(step, "step");
    }
  }

  /** A fonte que a pessoa não pode ler e a permissão que falta. */
  public record Unreadable(Source source, AssistancePermission permission) {

    public Unreadable {
      Objects.requireNonNull(source, "source");
      Objects.requireNonNull(permission, "permission");
    }
  }

  public record Action(ActionKind kind, Optional<String> taskId,
      Optional<String> processId, Optional<String> stepId,
      Optional<String> runId) {

    public Action {
      Objects.requireNonNull(kind, "kind");
      Objects.requireNonNull(taskId, "taskId");
      Objects.requireNonNull(processId, "processId");
      Objects.requireNonNull(stepId, "stepId");
      Objects.requireNonNull(runId, RUN_ID);
    }
  }

  public PathExplanation {
    Objects.requireNonNull(cardId, "cardId");
    Objects.requireNonNull(runId, RUN_ID);
    Objects.requireNonNull(processId, "processId");
    Objects.requireNonNull(processVersion, "processVersion");
    Objects.requireNonNull(generatedAt, "generatedAt");
    statements = List.copyOf(statements);
    limitations = List.copyOf(limitations);
    linkedRuns = List.copyOf(linkedRuns);
    unreadable = List.copyOf(unreadable);
    actions = List.copyOf(actions);
  }

  /**
   * Monta a explicação só com o que foi lido, sem I/O. A porta de expressões
   * serve para saber que dados cada condição lê, nunca para avaliá-la.
   */
  public static PathExplanation of(PathExplanationSources sources,
      ExpressionEngine expressions, Instant generatedAt) {
    return new PathExplanationWriter(sources, expressions).write(generatedAt);
  }

  /** A mesma explicação sem as ações do tipo dado. */
  public PathExplanation without(ActionKind kind) {
    return new PathExplanation(cardId, runId, processId, processVersion,
        generatedAt, statements, limitations, linkedRuns, unreadable,
        actions.stream().filter(action -> action.kind() != kind).toList());
  }
}
