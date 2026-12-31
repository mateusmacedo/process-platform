package dev.processplatform.access.core;

import java.util.Objects;
import java.util.Optional;

/**
 * NOTE: o código é estável e é o que o entrypoint traduz para a fronteira; a
 * mensagem é segura para exibir a quem chama.
 */
public final class AccessError extends RuntimeException {

  public enum Code {
    INVALID_INPUT("invalid_input"),
    FORBIDDEN("forbidden"),
    NOT_FOUND("not_found"),
    CONFLICT("conflict"),
    PRECONDITION_FAILED("precondition_failed"),
    PRECONDITION_REQUIRED("precondition_required"),
    ALREADY_MEMBER("already_member"),
    ROLE_IN_USE("role_in_use"),
    SUPERVISOR_IN_USE("supervisor_in_use"),
    GROUP_NAME_TAKEN("group_name_taken"),
    AGENT_NAME_TAKEN("agent_name_taken"),
    LAST_ADMIN_ROLE("last_admin_role"),
    LAST_PLATFORM_ADMIN("last_platform_admin"),
    PERSON_INACTIVE("person_inactive"),
    ALREADY_INACTIVE("already_inactive"),
    ALREADY_ACTIVE("already_active"),
    IDENTITY_UNAVAILABLE("identity_unavailable"),
    IDENTITY_EXISTS("identity_exists"),
    IDENTITY_NOT_FOUND("identity_not_found");

    private final String value;

    Code(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  private final Code code;
  private final String field;

  private AccessError(Code code, String message) {
    this(code, message, null);
  }

  private AccessError(Code code, String message, String field) {
    super(message);
    this.code = Objects.requireNonNull(code, "code");
    this.field = field;
  }

  public static AccessError invalidInput(String message) {
    return new AccessError(Code.INVALID_INPUT, message);
  }

  /** A entrada inválida que aponta o campo recusado do pedido. */
  public static AccessError invalidField(String field, String message) {
    Objects.requireNonNull(field, "field");
    return new AccessError(Code.INVALID_INPUT, message, field);
  }

  public static AccessError forbidden(String message) {
    return new AccessError(Code.FORBIDDEN, message);
  }

  public static AccessError notFound(String message) {
    return new AccessError(Code.NOT_FOUND, message);
  }

  public static AccessError conflict(String message) {
    return new AccessError(Code.CONFLICT, message);
  }

  public static AccessError preconditionFailed(String message) {
    return new AccessError(Code.PRECONDITION_FAILED, message);
  }

  public static AccessError preconditionRequired(String message) {
    return new AccessError(Code.PRECONDITION_REQUIRED, message);
  }

  public static AccessError alreadyMember(String message) {
    return new AccessError(Code.ALREADY_MEMBER, message);
  }

  public static AccessError roleInUse(String message) {
    return new AccessError(Code.ROLE_IN_USE, message);
  }

  public static AccessError supervisorInUse(String message) {
    return new AccessError(Code.SUPERVISOR_IN_USE, message);
  }

  public static AccessError groupNameTaken(String message) {
    return new AccessError(Code.GROUP_NAME_TAKEN, message);
  }

  public static AccessError agentNameTaken(String message) {
    return new AccessError(Code.AGENT_NAME_TAKEN, message);
  }

  public static AccessError lastAdminRole(String message) {
    return new AccessError(Code.LAST_ADMIN_ROLE, message);
  }

  public static AccessError lastPlatformAdmin(String message) {
    return new AccessError(Code.LAST_PLATFORM_ADMIN, message);
  }

  public static AccessError personInactive(String message) {
    return new AccessError(Code.PERSON_INACTIVE, message);
  }

  public static AccessError alreadyInactive(String message) {
    return new AccessError(Code.ALREADY_INACTIVE, message);
  }

  public static AccessError alreadyActive(String message) {
    return new AccessError(Code.ALREADY_ACTIVE, message);
  }

  public static AccessError identityUnavailable(String message) {
    return new AccessError(Code.IDENTITY_UNAVAILABLE, message);
  }

  public static AccessError identityExists(String message) {
    return new AccessError(Code.IDENTITY_EXISTS, message);
  }

  public static AccessError identityNotFound(String message) {
    return new AccessError(Code.IDENTITY_NOT_FOUND, message);
  }

  public Code code() {
    return code;
  }

  public Optional<String> field() {
    return Optional.ofNullable(field);
  }
}
