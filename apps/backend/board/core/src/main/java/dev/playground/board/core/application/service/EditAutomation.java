package dev.playground.board.core.application.service;

import dev.playground.board.core.domain.model.Actor;
import dev.playground.board.core.domain.model.Authorship;
import dev.playground.board.core.domain.model.Automation;
import dev.playground.board.core.domain.model.AutomationCheck;
import dev.playground.board.core.domain.model.BoardBindings;
import dev.playground.board.core.domain.port.out.Bindings;
import dev.playground.board.core.domain.model.AutomationId;
import dev.playground.board.core.domain.model.BoardId;
import dev.playground.board.core.domain.model.BoardPermission;
import dev.playground.board.core.domain.model.Change;
import dev.playground.board.core.domain.model.CommandRequest;
import dev.playground.board.core.domain.model.Revision;
import dev.playground.board.core.domain.model.WorkspaceId;
import dev.playground.board.core.domain.port.out.Automations;
import dev.playground.board.core.domain.port.out.Boards;
import dev.playground.board.core.domain.port.out.CardFieldsValidator;
import dev.playground.board.core.domain.port.out.CardTypes;
import dev.playground.board.core.domain.port.out.Columns;
import dev.playground.board.core.domain.port.out.Grants;
import dev.playground.board.core.domain.port.out.People;
import dev.playground.process.graph.domain.port.out.ExpressionEngine;
import io.smallrye.mutiny.Uni;
import java.time.Clock;
import java.util.Objects;
import java.util.Optional;

/**
 * Altera a definição de uma automação. A revisão do If-Match confere a
 * automação lida, e a nova definição passa pela mesma conferência da criação.
 */
public final class EditAutomation {

  public static final BoardPermission REQUIRED = BoardPermission.UPDATE;

  public record Command(WorkspaceId workspace, BoardId board,
      AutomationId id, Revision expected, Automation.Definition definition,
      CommandRequest request) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(id, "id");
      Objects.requireNonNull(expected, "expected");
      Objects.requireNonNull(definition, "definition");
      Objects.requireNonNull(request, "request");
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final Columns columns;
  private final CardTypes cardTypes;
  private final Bindings bindings;
  private final Automations automations;
  private final ExpressionEngine engine;
  private final CardFieldsValidator validator;
  private final People people;
  private final Clock clock;

  public EditAutomation(Grants grants, Boards boards, Columns columns,
      CardTypes cardTypes, Bindings bindings, Automations automations,
      ExpressionEngine engine, CardFieldsValidator validator, People people,
      Clock clock) {
    this.bindings = Objects.requireNonNull(bindings, "bindings");
    this.people = Objects.requireNonNull(people, "people");
    this.validator = Objects.requireNonNull(validator, "validator");
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.columns = Objects.requireNonNull(columns, "columns");
    this.cardTypes = Objects.requireNonNull(cardTypes, "cardTypes");
    this.automations = Objects.requireNonNull(automations, "automations");
    this.engine = Objects.requireNonNull(engine, "engine");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<Automation> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(REQUIRED))
        .invoke(granted -> AutomationCheck.requireStartGrant(granted,
            command.definition()))
        .map(granted -> command.request().by(Actor.of(granted.person())))
        .flatMap(context -> BoardLookup
            .require(boards, command.workspace(), command.board())
            .flatMap(board -> AutomationLookup
                .require(automations, command.workspace(), board.id(),
                    command.id())
                .flatMap(current -> {
                  current.revision().requireMatches(command.expected(),
                      "A automação");
                  return Uni.combine().all()
                      .unis(columns.of(command.workspace(), board.id()),
                          cardTypes.of(command.workspace(), board.id()),
                          automations.of(command.workspace(), board.id()),
                          bindings.current(command.workspace(), board.id())
                              .map(BoardBindings::new))
                      .asTuple()
                      .flatMap(tuple -> {
                        new AutomationCheck(board, tuple.getItem1(),
                            tuple.getItem2(), tuple.getItem4(),
                            tuple.getItem3(), engine, validator)
                            .requireValid(command.definition(),
                                Optional.of(command.id()));
                        return AssignedPeople.requireMembers(people,
                            command.workspace(), command.definition())
                            .flatMap(ignored -> {
                              Authorship by = new Authorship(
                                  command.workspace(), context.actor(),
                                  clock.instant());
                              Change<Automation> change = current
                                  .redefine(command.definition(), by);
                              return change.isEmpty()
                                  ? Uni.createFrom().item(current)
                                  : automations.save(command.workspace(),
                                      change, context);
                            });
                      });
                })));
  }
}
