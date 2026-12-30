package dev.processplatform.assistance.core.domain.model;

import java.util.Set;

/**
 * O que o {@code access} diz, neste instante, sobre a pessoa do pedido.
 *
 * <p>
 * WHY: a falta de resposta é um valor, e não uma falha, porque a falha de uma
 * porta atravessa o laço e devolveria a mensagem à fila.
 */
public sealed interface MemberAccess {

  record Granted(Set<AssistancePermission> permissions)
      implements
        MemberAccess {

    public Granted {
      permissions = Set.copyOf(permissions);
    }
  }

  record WorkspaceGone() implements MemberAccess {
  }

  record Unavailable() implements MemberAccess {
  }
}
