package dev.processplatform.board.core.application.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.BoardError.FieldRefusal;
import dev.processplatform.board.core.domain.model.Automation;
import dev.processplatform.board.core.domain.model.AutomationAction;
import dev.processplatform.board.core.domain.model.AutomationAction.PersonSource;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.People;
import io.smallrye.mutiny.Uni;

/**
 * Confere, ao salvar a automação, que as pessoas fixas de uma ação
 * {@code AssignCard} participam do workspace, com o token de quem salva (ADR
 * 0033). Na execução, a atribuição não consulta o {@code access}: o sistema
 * não tem o token de uma pessoa, e a conferência feita aqui vale para a
 * automação salva.
 */
final class AssignedPeople {

  static final String NOT_A_MEMBER = "A pessoa escolhida não participa deste"
      + " espaço de trabalho.";

  private AssignedPeople() {
  }

  /** Falha com {@code automation_invalid} se alguma pessoa fixa não participa. */
  static Uni<Void> requireMembers(People people, WorkspaceId workspace,
      Automation.Definition definition) {
    Objects.requireNonNull(people, "people");
    List<FieldRefusal> refusals = new ArrayList<>();
    return check(people, workspace, definition.actions(), 0, refusals)
        .flatMap(ignored -> {
          if (refusals.isEmpty()) {
            return Uni.createFrom().voidItem();
          }
          return Uni.createFrom().failure(BoardError.automationInvalid(
              "A automação tem campos inválidos.", List.copyOf(refusals)));
        });
  }

  private static Uni<Void> check(People people, WorkspaceId workspace,
      List<AutomationAction> actions, int index, List<FieldRefusal> refusals) {
    if (index == actions.size()) {
      return Uni.createFrom().voidItem();
    }
    AutomationAction action = actions.get(index);
    Uni<Void> step = Uni.createFrom().voidItem();
    if (action instanceof AutomationAction.AssignCard(var subject, PersonSource.Fixed(var person))) {
      step = people.member(workspace, person).invoke(member -> {
        if (member == null) {
          refusals
              .add(new FieldRefusal("actions[" + index + "]", NOT_A_MEMBER));
        }
      }).replaceWithVoid();
    }
    return step.flatMap(ignored -> check(people, workspace, actions, index + 1,
        refusals));
  }
}
