package dev.processplatform.board.core.application.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.board.core.domain.model.Automation;
import dev.processplatform.board.core.domain.model.AutomationAction;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.model.AutomationSample;
import dev.processplatform.board.core.domain.model.AutomationTrigger;
import dev.processplatform.board.core.domain.model.BoardId;
import dev.processplatform.board.core.domain.model.BoardPermission;
import dev.processplatform.board.core.domain.model.WorkspaceId;
import dev.processplatform.board.core.domain.port.out.Automations;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.Grants;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import io.smallrye.mutiny.Uni;

/**
 * Teste a seco: diz o que a automação faria com um evento de exemplo, sem
 * gravar nada e sem executar as ações. Não passa pelo recibo de idempotência,
 * porque não há gravação para repetir.
 */
public final class TestAutomation {

  public static final BoardPermission REQUIRED = BoardPermission.UPDATE;

  public record Command(WorkspaceId workspace, BoardId board,
      AutomationId id, AutomationSample sample) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(board, "board");
      Objects.requireNonNull(id, "id");
      Objects.requireNonNull(sample, "sample");
    }
  }

  /** Uma ação que rodaria, na ordem; o {@code kind} é o nome do tipo dela. */
  public record PlannedAction(int index, String kind) {
  }

  /** O resultado do teste: se rodaria, o motivo de não rodar e o plano. */
  public record Run(boolean wouldRun, Optional<String> reason,
      List<PlannedAction> plan) {

    public Run {
      Objects.requireNonNull(reason, "reason");
      plan = List.copyOf(plan);
    }
  }

  private final Grants grants;
  private final Boards boards;
  private final Automations automations;
  private final ExpressionEngine engine;

  public TestAutomation(Grants grants, Boards boards, Automations automations,
      ExpressionEngine engine) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.boards = Objects.requireNonNull(boards, "boards");
    this.automations = Objects.requireNonNull(automations, "automations");
    this.engine = Objects.requireNonNull(engine, "engine");
  }

  public Uni<Run> execute(Command command) {
    return grants.in(command.workspace())
        .invoke(granted -> granted.require(REQUIRED))
        .flatMap(granted -> BoardLookup
            .require(boards, command.workspace(), command.board())
            .flatMap(board -> AutomationLookup
                .require(automations, command.workspace(), board.id(),
                    command.id()))
            .map(automation -> simulate(automation, command.sample())));
  }

  private Run simulate(Automation automation, AutomationSample sample) {
    Automation.Definition definition = automation.definition();
    Optional<String> skip = skipReason(definition, sample);
    if (skip.isPresent()) {
      return new Run(false, skip, List.of());
    }
    return new Run(true, Optional.empty(), plan(definition.actions()));
  }

  private Optional<String> skipReason(Automation.Definition definition,
      AutomationSample sample) {
    if (!definition.enabled()) {
      return Optional.of("A automação está desligada.");
    }
    if (!(definition
        .trigger() instanceof AutomationTrigger.Event(var type, var version))) {
      return Optional.of("A agenda não é testada com um evento.");
    }
    if (!type.equals(sample.type())
        || version != sample.version()) {
      return Optional.of("O evento de exemplo não é o gatilho da automação.");
    }
    if (definition.condition().isEmpty()) {
      return Optional.empty();
    }
    return conditionReason(definition.condition().get(), sample);
  }

  private Optional<String> conditionReason(String expression,
      AutomationSample sample) {
    ExpressionEngine.Evaluation evaluation = engine.evaluate(expression,
        sample.scope());
    if (evaluation instanceof ExpressionEngine.NotEvaluated failed) {
      return Optional.of("A condição não pôde ser calculada: "
          + failed.message());
    }
    Object value = ((ExpressionEngine.Evaluated) evaluation).value();
    if (value instanceof Boolean matches) {
      return matches.booleanValue()
          ? Optional.empty()
          : Optional.of("A condição é falsa para este evento.");
    }
    return Optional.of("A condição não resulta em verdadeiro ou falso.");
  }

  private static List<PlannedAction> plan(List<AutomationAction> actions) {
    List<PlannedAction> plan = new ArrayList<>();
    for (int index = 0; index < actions.size(); index++) {
      plan.add(new PlannedAction(index, kindOf(actions.get(index))));
    }
    return plan;
  }

  private static String kindOf(AutomationAction action) {
    return switch (action) {
      case AutomationAction.MoveCard move -> "move_card";
      case AutomationAction.AssignCard assign -> "assign_card";
      case AutomationAction.SetField set -> "set_field";
      case AutomationAction.AddLabel add -> "add_label";
      case AutomationAction.StartProcess start -> "start_process";
    };
  }
}
