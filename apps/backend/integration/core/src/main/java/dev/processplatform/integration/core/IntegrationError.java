package dev.processplatform.integration.core;

import java.io.Serializable;
import java.util.List;

/**
 * O erro de domínio do {@code integration}: um código estável, a mensagem em
 * PT-BR e, quando o problema está em campos, a lista deles. O adaptador HTTP
 * traduz o código para o status (ADR 0048).
 */
public final class IntegrationError extends RuntimeException {

  private static final long serialVersionUID = 1L;

  /** Os códigos de erro, com o valor que vai para o corpo da resposta. */
  public enum Code {
    INVALID_INPUT("invalid_input"),
    FORBIDDEN("forbidden"),
    NOT_FOUND("not_found"),
    PRECONDITION_FAILED("precondition_failed"),
    PRECONDITION_REQUIRED("precondition_required"),
    IDEMPOTENCY_KEY_REUSED("idempotency_key_reused"),
    DELIVERY_IN_PROGRESS("delivery_in_progress"),
    WEBHOOK_REMOVAL_PENDING("webhook_removal_pending"),
    WEBHOOK_INVALID("webhook_invalid"),
    INVALID_DESTINATION("invalid_destination"),
    WEBHOOK_LIMIT_REACHED("webhook_limit_reached"),
    INBOUND_INTEGRATION_INVALID("inbound_integration_invalid"),
    INBOUND_INTEGRATION_LIMIT_REACHED("inbound_integration_limit_reached"),
    INBOUND_INTEGRATION_REMOVAL_PENDING("inbound_integration_removal_pending"),
    INBOUND_MESSAGE_INVALID("inbound_message_invalid"),
    IDENTITY_PROVIDER_UNAVAILABLE("identity_provider_unavailable"),
    WORKSPACE_DELETED("forbidden"),
    WORKSPACE_STATUS_UNAVAILABLE("workspace_status_unavailable");

    private final String value;

    Code(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  /** A recusa de um campo, com a mensagem que o cliente pode mostrar. */
  public record FieldRefusal(String name, String message)
      implements
        Serializable {
  }

  private final Code code;
  private final List<FieldRefusal> fields;

  private IntegrationError(Code code, String message,
      List<FieldRefusal> fields) {
    super(message);
    this.code = code;
    this.fields = List.copyOf(fields);
  }

  private IntegrationError(Code code, String message,
      List<FieldRefusal> fields, Throwable cause) {
    super(message, cause);
    this.code = code;
    this.fields = List.copyOf(fields);
  }

  public Code code() {
    return code;
  }

  public List<FieldRefusal> fields() {
    return fields;
  }

  public static IntegrationError invalidInput(String message) {
    return new IntegrationError(Code.INVALID_INPUT, message, List.of());
  }

  public static IntegrationError forbidden() {
    return new IntegrationError(Code.FORBIDDEN,
        "A pessoa não tem a permissão para administrar as integrações deste "
            + "workspace.",
        List.of());
  }

  public static IntegrationError notFound() {
    return new IntegrationError(Code.NOT_FOUND,
        "O recurso não existe neste workspace.", List.of());
  }

  /** Recusa a definição de uma integração de entrada, campo a campo. */
  public static IntegrationError inboundIntegrationInvalid(
      List<FieldRefusal> fields) {
    return new IntegrationError(Code.INBOUND_INTEGRATION_INVALID,
        "A integração de entrada tem campos inválidos.", fields);
  }

  /**
   * WHY: o código interno separa a recusa no log e na medida; o valor, o status
   * e o texto são os da recusa comum, para a resposta não revelar o motivo.
   */
  public static IntegrationError workspaceDeleted() {
    return new IntegrationError(Code.WORKSPACE_DELETED,
        inboundMessageRefused().getMessage(), List.of());
  }

  /**
   * WHY: quem administra um workspace excluído já recebe a recusa de permissão;
   * a gravação recusada pela marca responde igual.
   */
  public static IntegrationError workspaceDeletedOnWrite() {
    return new IntegrationError(Code.WORKSPACE_DELETED,
        forbidden().getMessage(), List.of());
  }

  public static IntegrationError workspaceStatusUnavailable(Throwable cause) {
    return new IntegrationError(Code.WORKSPACE_STATUS_UNAVAILABLE,
        "Não foi possível conferir o workspace. Tente de novo em instantes.",
        List.of(), cause);
  }

  /**
   * WHY: a integração desligada, em remoção ou que não bate com a rota e a
   * credencial recebem o mesmo erro, para não revelar se ela existe.
   */
  public static IntegrationError inboundMessageRefused() {
    return new IntegrationError(Code.FORBIDDEN,
        "A integração não aceita mensagens neste workspace.", List.of());
  }

  /** Recusa a carga de uma mensagem de entrada, campo a campo. */
  public static IntegrationError inboundMessageInvalid(
      List<FieldRefusal> fields) {
    return new IntegrationError(Code.INBOUND_MESSAGE_INVALID,
        "A mensagem tem campos inválidos para esta integração.", fields);
  }

  public static IntegrationError inboundIntegrationLimitReached() {
    return new IntegrationError(Code.INBOUND_INTEGRATION_LIMIT_REACHED,
        "O workspace já tem o máximo de integrações de entrada.", List.of());
  }

  public static IntegrationError inboundIntegrationRemovalPending() {
    return new IntegrationError(Code.INBOUND_INTEGRATION_REMOVAL_PENDING,
        "A integração de entrada está em remoção e não pode mudar.", List.of());
  }

  /**
   * WHY: a mensagem é fixa e não traz o detalhe do provedor; a causa fica na
   * cadeia da exceção, para o log, e não sai na resposta (ADR 0048).
   */
  public static IntegrationError identityProviderUnavailable(Throwable cause) {
    return new IntegrationError(Code.IDENTITY_PROVIDER_UNAVAILABLE,
        "O provedor de identidade não respondeu. Tente de novo em instantes.",
        List.of(), cause);
  }

  public static IntegrationError preconditionFailed() {
    return new IntegrationError(Code.PRECONDITION_FAILED,
        "O recurso mudou desde a revisão lida no If-Match.", List.of());
  }

  public static IntegrationError preconditionRequired() {
    return new IntegrationError(Code.PRECONDITION_REQUIRED,
        "Informe a revisão lida no cabeçalho If-Match.", List.of());
  }

  public static IntegrationError idempotencyKeyReused() {
    return new IntegrationError(Code.IDEMPOTENCY_KEY_REUSED,
        "A Idempotency-Key já foi usada com outro pedido.", List.of());
  }

  public static IntegrationError deliveryInProgress() {
    return new IntegrationError(Code.DELIVERY_IN_PROGRESS,
        "A entrega já tem uma tentativa pendente ou em andamento.", List.of());
  }

  public static IntegrationError removalPending() {
    return new IntegrationError(Code.WEBHOOK_REMOVAL_PENDING,
        "A inscrição está sendo removida e não aceita mudança.", List.of());
  }

  public static IntegrationError webhookInvalid(List<FieldRefusal> fields) {
    return new IntegrationError(Code.WEBHOOK_INVALID,
        "A inscrição tem campos inválidos.", fields);
  }

  public static IntegrationError invalidDestination(List<FieldRefusal> fields) {
    return new IntegrationError(Code.INVALID_DESTINATION,
        "O destino da inscrição não é aceito.", fields);
  }

  public static IntegrationError limitReached(int limit) {
    return new IntegrationError(Code.WEBHOOK_LIMIT_REACHED,
        "O workspace já tem o limite de " + limit + " inscrições.", List.of());
  }
}
