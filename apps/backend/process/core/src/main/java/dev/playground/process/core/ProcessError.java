package dev.playground.process.core;

import dev.playground.process.core.domain.model.ValidationIssue;
import java.util.List;
import java.util.Objects;

/**
 * NOTE: o código é estável e é o que o entrypoint traduz para a fronteira; a
 * mensagem é segura para exibir a quem chama.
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
    INVALID_GRAPH("invalid_graph");

    private final String value;

    Code(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  private final Code code;

  /**
   * WHY: o erro nunca é serializado, porque o entrypoint o traduz na resposta
   * dentro do processo; {@code transient} cumpre o {@code Serializable}
   * herdado de {@code Throwable} sem exigir que {@link ValidationIssue} seja
   * serializável.
   */
  private final transient List<ValidationIssue> issues;

  private ProcessError(Code code, String message) {
    this(code, message, List.of());
  }

  private ProcessError(Code code, String message,
      List<ValidationIssue> issues) {
    super(message);
    this.code = Objects.requireNonNull(code, "code");
    this.issues = List.copyOf(issues);
  }

  public static ProcessError invalidInput(String message) {
    return new ProcessError(Code.INVALID_INPUT, message);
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
    return new ProcessError(Code.INVALID_GRAPH, message, issues);
  }

  public Code code() {
    return code;
  }

  /** Os problemas do grafo, só no {@code invalid_graph}; vazia nos outros. */
  public List<ValidationIssue> issues() {
    return issues;
  }
}
