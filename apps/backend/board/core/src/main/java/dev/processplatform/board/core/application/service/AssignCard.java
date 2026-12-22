package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CardAssignment;
import dev.processplatform.board.core.domain.model.PersonId;
import dev.processplatform.board.core.domain.model.WorkspaceMember;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Grants;
import dev.processplatform.board.core.domain.port.out.People;
import io.smallrye.mutiny.Uni;

/**
 * Põe como responsável do cartão uma pessoa do workspace, pelo ID interno
 * (ADR 0033). A participação é conferida no {@code access} a cada pedido,
 * mesmo que ela já seja a responsável: quem saiu é recusado, e o cartão fica
 * com o responsável que tinha.
 */
public final class AssignCard {

  public static final BoardPermission REQUIRED = CardPolicy.REQUIRED;

  public record Command(CardTarget target, PersonId person) {

    public Command {
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(person, "person");
    }
  }

  private final CardPolicy policy;
  private final People people;

  public AssignCard(Grants grants, People people, Boards boards, Cards cards,
      Clock clock) {
    this.policy = new CardPolicy(grants, boards, cards, clock);
    this.people = Objects.requireNonNull(people, "people");
  }

  public Uni<CardView> execute(Command command) {
    Uni<WorkspaceMember> member = memberOnce(command);
    return policy.planned(command.target(), (card, board, by) -> member
        .map(found -> CardAssignment.assignTo(card, confirmed(found), by)));
  }

  /**
   * WHY: a participação é lida uma vez por pedido, e não a cada tentativa da
   * gravação; nem a porta é chamada antes de a primeira tentativa a pedir,
   * depois da permissão conferida.
   */
  private Uni<WorkspaceMember> memberOnce(Command command) {
    return Uni.createFrom()
        .deferred(() -> people.member(command.target().workspace(),
            command.person()))
        .memoize().indefinitely();
  }

  private static WorkspaceMember confirmed(WorkspaceMember found) {
    if (found == null) {
      throw BoardError.invalidInput(
          "A pessoa escolhida não participa deste espaço de trabalho");
    }
    return found;
  }
}
