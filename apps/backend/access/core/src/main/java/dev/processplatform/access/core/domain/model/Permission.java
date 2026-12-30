package dev.processplatform.access.core.domain.model;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.Set;

import dev.processplatform.access.core.AccessError;

/**
 * NOTE: catálogo fixo, no formato {@code <recurso>:<ação>}. Os papéis de um
 * workspace escolhem daqui; nenhuma permissão nasce fora do código, e o código
 * de cada uma é contrato da API e dado gravado.
 */
public enum Permission {
  WORKSPACE_MANAGE("workspace:manage"),
  ROLES_MANAGE("roles:manage"),
  MEMBERS_MANAGE("members:manage"),
  BOARDS_READ("boards:read"),
  BOARDS_CREATE("boards:create"),
  BOARDS_UPDATE("boards:update"),
  BOARDS_DELETE("boards:delete"),
  PROCESSES_READ("processes:read"),
  PROCESSES_CREATE("processes:create"),
  PROCESSES_UPDATE("processes:update"),
  PROCESSES_PUBLISH("processes:publish"),
  EXECUTIONS_READ("executions:read"),
  EXECUTIONS_START("executions:start"),
  EXECUTIONS_MANAGE("executions:manage"),
  EXECUTIONS_MIGRATE("executions:migrate"),
  EXECUTIONS_OVERRIDE_CHECK("executions:override-check"),
  TASKS_READ("tasks:read"),
  TASKS_ASSIGN("tasks:assign"),
  TASKS_COMPLETE("tasks:complete"),
  SUGGESTIONS_READ("suggestions:read"),
  SUGGESTIONS_MANAGE("suggestions:manage");

  private final String code;

  Permission(String code) {
    this.code = code;
  }

  public String code() {
    return code;
  }

  public static Set<Permission> all() {
    return EnumSet.allOf(Permission.class);
  }

  public static Permission fromCode(String code) {
    return Arrays.stream(values())
        .filter(permission -> permission.code.equals(code)).findFirst()
        .orElseThrow(() -> AccessError
            .invalidInput("Permissão desconhecida: " + code));
  }
}
