package dev.processplatform.process.core;

import java.util.List;
import java.util.Objects;

import dev.processplatform.process.core.domain.model.ValidationIssue;

/**
 * NOTE: o código é estável e é o que o entrypoint traduz para a fronteira; a
 * mensagem é segura para exibir a quem chama. {@code fields} lista os campos
 * recusados de um {@code invalid_input} que aponta o campo; nos outros erros,
 * fica vazio.
 */
public final class ProcessError extends RuntimeException {

  public enum Code {
    INVALID_INPUT("invalid_input"),
    FORBIDDEN("forbidden"),
    NOT_FOUND("not_found"),
    CONFLICT("conflict"),
    NAME_TAKEN("name_taken"),
    PRECONDITION_FAILED("precondition_failed"),
    REVISION_ALREADY_PUBLISHED("revision_already_published"),
    PRECONDITION_REQUIRED("precondition_required"),
    IDEMPOTENCY_KEY_REUSED("idempotency_key_reused"),
    INVALID_GRAPH("invalid_graph"),
    CONNECTION_NOT_FOUND("connection_not_found"),
    CONNECTION_NAME_TAKEN("connection_name_taken"),
    CONNECTION_IN_USE("connection_in_use"),
    PARTNER_IN_USE("partner_in_use"),
    INVALID_DESTINATION("invalid_destination"),
    SAMPLE_SET_NAME_TAKEN("sample_set_name_taken"),
    SAMPLE_SET_LIMIT_REACHED("sample_set_limit_reached"),
    SAMPLE_SET_TOO_LARGE("sample_set_too_large");

    private final String value;

    Code(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  /** Um campo recusado: o nome dele e o motivo, seguro para exibir. */
  public record FieldRefusal(String name, String message) {
    public FieldRefusal {
      Objects.requireNonNull(name, "name");
      Objects.requireNonNull(message, "message");
    }
  }

  private final Code code;

  /**
   * WHY: o erro nunca é serializado, porque o entrypoint o traduz na resposta
   * dentro do processo; {@code transient}, aqui e em {@code fields}, cumpre o
   * {@code Serializable} herdado de {@code Throwable} sem exigir que
   * {@link ValidationIssue} e {@link FieldRefusal} sejam serializáveis.
   */
  private final transient List<ValidationIssue> issues;
  private final transient List<FieldRefusal> fields;

  private ProcessError(Code code, String message) {
    this(code, message, List.of(), List.of());
  }

  private ProcessError(Code code, String message,
      List<ValidationIssue> issues, List<FieldRefusal> fields) {
    super(message);
    this.code = Objects.requireNonNull(code, "code");
    this.issues = List.copyOf(issues);
    this.fields = List.copyOf(fields);
  }

  public static ProcessError invalidInput(String message) {
    return new ProcessError(Code.INVALID_INPUT, message);
  }

  /** A entrada inválida que aponta os campos recusados em {@code fields}. */
  public static ProcessError invalidInput(String message,
      List<FieldRefusal> fields) {
    return new ProcessError(Code.INVALID_INPUT, message, List.of(), fields);
  }

  public static ProcessError forbidden(String message) {
    return new ProcessError(Code.FORBIDDEN, message);
  }

  public static ProcessError notFound(String message) {
    return new ProcessError(Code.NOT_FOUND, message);
  }

  public static ProcessError conflict(String message) {
    return new ProcessError(Code.CONFLICT, message);
  }

  /** Outro processo do workspace, arquivado ou não, já tem o nome. */
  public static ProcessError nameTaken(String message) {
    return new ProcessError(Code.NAME_TAKEN, message);
  }

  /** A mudança foi feita sobre uma revisão que já não é a gravada. */
  public static ProcessError preconditionFailed(String message) {
    return new ProcessError(Code.PRECONDITION_FAILED, message);
  }

  /** A revisão do rascunho já virou a última versão publicada. */
  public static ProcessError revisionAlreadyPublished(String message) {
    return new ProcessError(Code.REVISION_ALREADY_PUBLISHED, message);
  }

  /** A mudança precisa dizer sobre qual revisão foi feita ({@code If-Match}). */
  public static ProcessError preconditionRequired(String message) {
    return new ProcessError(Code.PRECONDITION_REQUIRED, message);
  }

  /** A chave de idempotência já foi usada em outro pedido. */
  public static ProcessError idempotencyKeyReused(String message) {
    return new ProcessError(Code.IDEMPOTENCY_KEY_REUSED, message);
  }

  /** O grafo tem erros que impedem a publicação; {@code issues} os lista. */
  public static ProcessError invalidGraph(String message,
      List<ValidationIssue> issues) {
    return new ProcessError(Code.INVALID_GRAPH, message, issues, List.of());
  }

  /** A conexão não existe no workspace. */
  public static ProcessError connectionNotFound(String message) {
    return new ProcessError(Code.CONNECTION_NOT_FOUND, message);
  }

  /** Outra conexão do workspace já tem o nome. */
  public static ProcessError connectionNameTaken(String message) {
    return new ProcessError(Code.CONNECTION_NAME_TAKEN, message);
  }

  /** Uma versão publicada usa a conexão, que por isso não sai. */
  public static ProcessError connectionInUse(String message) {
    return new ProcessError(Code.CONNECTION_IN_USE, message);
  }

  /** Uma versão publicada cita o parceiro, que por isso não sai. */
  public static ProcessError partnerInUse(String message) {
    return new ProcessError(Code.PARTNER_IN_USE, message);
  }

  /** O destino da conexão não serve ao tipo dela. */
  public static ProcessError invalidDestination(String message) {
    return new ProcessError(Code.INVALID_DESTINATION, message);
  }

  /** Outro conjunto de exemplo do processo já tem o nome. */
  public static ProcessError sampleSetNameTaken(String message) {
    return new ProcessError(Code.SAMPLE_SET_NAME_TAKEN, message);
  }

  /** O processo já tem o máximo de conjuntos de exemplo. */
  public static ProcessError sampleSetLimitReached(String message) {
    return new ProcessError(Code.SAMPLE_SET_LIMIT_REACHED, message);
  }

  /** O conjunto de exemplo passa do tamanho aceito. */
  public static ProcessError sampleSetTooLarge(String message) {
    return new ProcessError(Code.SAMPLE_SET_TOO_LARGE, message);
  }

  public Code code() {
    return code;
  }

  /** Os problemas do grafo, só no {@code invalid_graph}; vazia nos outros. */
  public List<ValidationIssue> issues() {
    return issues;
  }

  /** Os campos recusados, só no {@code invalid_input} que os aponta. */
  public List<FieldRefusal> fields() {
    return fields;
  }
}
