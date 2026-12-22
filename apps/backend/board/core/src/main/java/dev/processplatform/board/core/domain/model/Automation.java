package dev.processplatform.board.core.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Uma reação configurada no quadro: quando o gatilho acontece e a condição
 * vale, as ações rodam em ordem (ADR 0047).
 *
 * <p>
 * NOTE: a definição ({@link Definition}) é o que a pessoa edita; a revisão é
 * da automação, e não do quadro, para que editar uma reação não dispute com
 * as outras mudanças do quadro. Quem escreve a regra é o caso de uso; a
 * validação contra o quadro fica em {@link AutomationCheck}.
 */
public record Automation(AutomationId id, BoardId board, WorkspaceId workspace,
    AutomationScope scope, Definition definition, Instant createdAt,
    String createdBy, Instant updatedAt, String updatedBy, Revision revision) {

  public Automation {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(board, "board");
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(scope, "scope");
    Objects.requireNonNull(definition, "definition");
    Objects.requireNonNull(createdAt, "createdAt");
    Objects.requireNonNull(createdBy, "createdBy");
    Objects.requireNonNull(updatedAt, "updatedAt");
    Objects.requireNonNull(updatedBy, "updatedBy");
    Objects.requireNonNull(revision, "revision");
  }

  /**
   * O que a pessoa define. A validade (nome, gatilho, condição, ações) não é
   * conferida aqui: o caso de uso a confere contra o quadro e devolve os
   * campos recusados, em vez de lançar exceção no meio da construção.
   */
  public record Definition(String name, boolean enabled,
      AutomationTrigger trigger, Optional<String> condition,
      List<AutomationAction> actions) {

    public Definition {
      Objects.requireNonNull(trigger, "trigger");
      Objects.requireNonNull(condition, "condition");
      Objects.requireNonNull(actions, "actions");
      name = name == null ? "" : name.strip();
      actions = List.copyOf(actions);
    }
  }

  public static Change<Automation> create(AutomationId id, BoardId board,
      WorkspaceId workspace, Definition definition, Authorship by) {
    Automation created = new Automation(id, board, workspace,
        AutomationScope.BOARD, definition, by.at(), by.actor().value(),
        by.at(), by.actor().value(), Revision.unsaved());
    return Change.of(created, new AutomationFact.AutomationCreated(
        by.occurrence(id.value()), board.value(), definition.name(),
        definition.enabled()));
  }

  public Change<Automation> redefine(Definition next, Authorship by) {
    if (next.equals(definition)) {
      return Change.none(this);
    }
    Automation changed = new Automation(id, board, workspace, scope, next,
        createdAt, createdBy, by.at(), by.actor().value(), revision);
    return Change.of(changed, new AutomationFact.AutomationChanged(
        by.occurrence(id.value()), next.name(), next.enabled()));
  }

  public Change<Automation> remove(Authorship by) {
    return Change.of(this,
        new AutomationFact.AutomationRemoved(by.occurrence(id.value())));
  }
}
