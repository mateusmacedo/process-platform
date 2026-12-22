package dev.processplatform.board.core.application.service;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Authorship;
import dev.processplatform.board.core.domain.model.Automation;
import dev.processplatform.board.core.domain.model.AutomationCheck;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.BoardBindings;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.CommandRequest;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Automations;
import dev.processplatform.board.core.domain.port.out.Bindings;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.CardFieldsValidator;
import dev.processplatform.board.core.domain.port.out.CardTypes;
import dev.processplatform.board.core.domain.port.out.Columns;
import dev.processplatform.board.core.domain.port.out.Grants;
import dev.processplatform.board.core.domain.port.out.People;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import io.smallrye.mutiny.Uni;

/** Cria uma automação no quadro, depois de conferi-la contra o quadro. */
public final class CreateAutomation {

  public static final BoardPermission REQUIRED = BoardPermission.UPDATE;

  public record Command(WorkspaceId workspace, BoardId board,
      Automation.Definition definition, CommandRequest request) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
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
  private final Supplier<AutomationId> ids;
  private final Clock clock;

  public CreateAutomation(Grants grants, AutomationBoardPorts board,
      People people, AutomationRulePorts rules, Supplier<AutomationId> ids,
      Clock clock) {
    this.bindings = Objects.requireNonNull(board.bindings(), "bindings");
    this.people = Objects.requireNonNull(people, "people");
    this.validator = Objects.requireNonNull(rules.validator(), "validator");
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(board.boards(), "boards");
    this.columns = Objects.requireNonNull(board.columns(), "columns");
    this.cardTypes = Objects.requireNonNull(board.cardTypes(), "cardTypes");
    this.automations = Objects.requireNonNull(rules.automations(),
        "automations");
    this.engine = Objects.requireNonNull(rules.engine(), "engine");
    this.ids = Objects.requireNonNull(ids, "ids");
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
            .flatMap(board -> Uni.combine().all()
                .unis(columns.of(command.workspace(), board.id()),
                    cardTypes.of(command.workspace(), board.id()),
                    automations.of(command.workspace(), board.id()),
                    bindings.current(command.workspace(), board.id())
                        .map(BoardBindings::new))
                .asTuple()
                .flatMap(tuple -> {
                  new AutomationCheck(board, tuple.getItem1(),
                      tuple.getItem2(), tuple.getItem4(), tuple.getItem3(),
                      engine, validator)
                      .requireValid(command.definition(), Optional.empty());
                  return AssignedPeople.requireMembers(people,
                      command.workspace(), command.definition())
                      .flatMap(ignored -> {
                        Authorship by = new Authorship(command.workspace(),
                            context.actor(), clock.instant());
                        return automations.create(command.workspace(),
                            Automation.create(ids.get(), board.id(),
                                command.workspace(), command.definition(), by),
                            context);
                      });
                })));
  }
}
