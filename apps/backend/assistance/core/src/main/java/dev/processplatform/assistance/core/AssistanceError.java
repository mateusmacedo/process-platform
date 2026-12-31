package dev.processplatform.assistance.core;

import java.util.List;
import java.util.Objects;

/**
 * O erro de domínio do {@code assistance}: um código estável, a mensagem em
 * português para quem lê a tela e, quando ajuda, os campos recusados.
 */
public final class AssistanceError extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public enum Code {
    INVALID_INPUT("invalid_input"),
    FORBIDDEN("forbidden"),
    NOT_FOUND("not_found"),
    PRECONDITION_FAILED("precondition_failed"),
    PRECONDITION_REQUIRED("precondition_required"),
    IDEMPOTENCY_KEY_REUSED("idempotency_key_reused"),
    ASSISTANCE_DISABLED("assistance_disabled"),
    PROVIDER_REQUIRED("provider_required"),
    DRAFT_CHANGED("draft_changed"),
    CONTEXT_TOO_LARGE("context_too_large"),
    SPEND_LIMIT_REACHED("spend_limit_reached"),
    QUEUE_UNAVAILABLE("queue_unavailable"),
    CONTEXT_UNAVAILABLE("context_unavailable"),
    TOO_MANY_SUGGESTIONS("too_many_suggestions"),
    CHANGES_CURSOR_EXPIRED("changes_cursor_expired"),
    SUGGESTION_SLOT_BUSY("suggestion_slot_busy"),
    WORKSPACE_DELETED("workspace_deleted"),
    RESOLUTION_CONFLICT("resolution_conflict"),
    ADVANCED_EXPRESSION("advanced_expression");

    private final String value;

    Code(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  /** O campo do pedido que foi recusado, e por quê. */
  public record FieldRefusal(String name, String message)
      implements
        java.io.Serializable {
  }

  private final Code code;
  private final List<FieldRefusal> fields;

  private AssistanceError(Code code, String message,
      List<FieldRefusal> fields) {
    super(message);
    this.code = Objects.requireNonNull(code, "code");
    this.fields = List.copyOf(fields);
  }

  private AssistanceError(Code code, String message, Throwable cause) {
    super(message, cause);
    this.code = Objects.requireNonNull(code, "code");
    this.fields = List.of();
  }

  public Code code() {
    return code;
  }

  public List<FieldRefusal> fields() {
    return fields;
  }

  public static AssistanceError invalidInput(String message) {
    return new AssistanceError(Code.INVALID_INPUT, message, List.of());
  }

  public static AssistanceError invalidField(String name, String message) {
    return new AssistanceError(Code.INVALID_INPUT, message,
        List.of(new FieldRefusal(name, message)));
  }

  public static AssistanceError forbidden() {
    return new AssistanceError(Code.FORBIDDEN,
        "Você não tem permissão para fazer isso.", List.of());
  }

  /**
   * WHY: a mesma resposta para o que não existe, o que é de outro espaço e o
   * que outra pessoa pediu, para não revelar nada pelo identificador.
   */
  public static AssistanceError notFound() {
    return new AssistanceError(Code.NOT_FOUND, "Não encontrado.", List.of());
  }

  public static AssistanceError preconditionFailed() {
    return new AssistanceError(Code.PRECONDITION_FAILED,
        "Outra pessoa mudou a configuração. Recarregue e tente de novo.",
        List.of());
  }

  public static AssistanceError preconditionRequired() {
    return new AssistanceError(Code.PRECONDITION_REQUIRED,
        "Informe a revisão lida no cabeçalho If-Match.", List.of());
  }

  public static AssistanceError idempotencyKeyReused() {
    return new AssistanceError(Code.IDEMPOTENCY_KEY_REUSED,
        "A Idempotency-Key já foi usada com outro pedido.", List.of());
  }

  public static AssistanceError assistanceDisabled() {
    return new AssistanceError(Code.ASSISTANCE_DISABLED,
        "A operação assistida está desligada neste espaço de trabalho.",
        List.of());
  }

  public static AssistanceError providerRequired() {
    return new AssistanceError(Code.PROVIDER_REQUIRED,
        "Escolha o fornecedor antes de ligar a operação assistida.",
        List.of(new FieldRefusal("provider", "Escolha o fornecedor.")));
  }

  public static AssistanceError draftChanged() {
    return new AssistanceError(Code.DRAFT_CHANGED,
        "O rascunho mudou no servidor. Recarregue e peça de novo.",
        List.of());
  }

  public static AssistanceError resolutionConflict() {
    return new AssistanceError(Code.RESOLUTION_CONFLICT,
        "Esta sugestão já tem outro desfecho registrado.", List.of());
  }

  public static AssistanceError contextTooLarge() {
    return new AssistanceError(Code.CONTEXT_TOO_LARGE,
        "O desenho é grande demais para a assistência. Continue à mão.",
        List.of());
  }

  /** A regra atual foi escrita à mão, fora do que a assistência lê. */
  public static AssistanceError advancedExpression() {
    return new AssistanceError(Code.ADVANCED_EXPRESSION,
        "Esta regra foi escrita à mão e a assistência não a altera.",
        List.of());
  }

  public static AssistanceError spendLimitReached() {
    return new AssistanceError(Code.SPEND_LIMIT_REACHED,
        "O espaço de trabalho chegou ao limite de gasto do mês com a "
            + "operação assistida.",
        List.of());
  }

  public static AssistanceError tooManySuggestions() {
    return new AssistanceError(Code.TOO_MANY_SUGGESTIONS,
        "Você já tem pedidos demais em andamento. Espere um terminar.",
        List.of());
  }

  public static AssistanceError slotBusy() {
    return new AssistanceError(Code.SUGGESTION_SLOT_BUSY,
        "Há pedidos demais ao mesmo tempo. Tente de novo.", List.of());
  }

  public static AssistanceError changesCursorExpired(String message) {
    return new AssistanceError(Code.CHANGES_CURSOR_EXPIRED, message,
        List.of());
  }

  public static AssistanceError workspaceDeleted() {
    return new AssistanceError(Code.WORKSPACE_DELETED,
        "Este espaço de trabalho foi excluído.", List.of());
  }

  /** O processo, a tarefa ou o cartão do pedido não pôde ser lido agora. */
  public static AssistanceError contextUnavailable(Throwable cause) {
    return new AssistanceError(Code.CONTEXT_UNAVAILABLE,
        "Não foi possível ler o que o pedido precisa. Tente de novo.", cause);
  }

  public static AssistanceError queueUnavailable(Throwable cause) {
    return new AssistanceError(Code.QUEUE_UNAVAILABLE,
        "A assistência não respondeu. Tente de novo.", cause);
  }
}
