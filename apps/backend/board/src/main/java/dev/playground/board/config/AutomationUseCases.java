package dev.playground.board.config;

import dev.playground.board.core.application.service.CreateAutomation;
import dev.playground.board.core.application.service.EditAutomation;
import dev.playground.board.core.domain.port.out.Bindings;
import dev.playground.board.core.application.service.FindAutomation;
import dev.playground.board.core.application.service.ListAutomationTemplates;
import dev.playground.board.core.application.service.ListAutomationExecutions;
import dev.playground.board.core.application.service.ListAutomations;
import dev.playground.board.core.application.service.RemoveAutomation;
import dev.playground.board.core.application.service.TestAutomation;
import dev.playground.board.core.domain.model.AutomationId;
import dev.playground.board.core.domain.port.out.AutomationExecutions;
import dev.playground.board.core.domain.port.out.Automations;
import dev.playground.board.core.domain.port.out.People;
import dev.playground.board.core.domain.port.out.Boards;
import dev.playground.board.core.domain.port.out.CardFieldsValidator;
import dev.playground.board.core.domain.port.out.CardTypes;
import dev.playground.board.core.domain.port.out.Columns;
import dev.playground.board.core.domain.port.out.Grants;
import dev.playground.process.cel.CelExpressionEngine;
import dev.playground.process.graph.domain.port.out.ExpressionEngine;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import java.time.Clock;

/** Os casos de uso das automações do quadro (ADR 0047). */
@ApplicationScoped
public class AutomationUseCases {

  @Produces
  @ApplicationScoped
  ExpressionEngine expressionEngine() {
    return new CelExpressionEngine();
  }

  @Produces
  @ApplicationScoped
  CreateAutomation createAutomation(Grants grants, Boards boards,
      Columns columns, CardTypes cardTypes, Bindings bindings,
      Automations automations, ExpressionEngine engine,
      CardFieldsValidator validator, People people, Clock clock) {
    return new CreateAutomation(grants, boards, columns, cardTypes, bindings,
        automations, engine, validator, people,
        () -> new AutomationId(Ids.newId()), clock);
  }

  @Produces
  @ApplicationScoped
  EditAutomation editAutomation(Grants grants, Boards boards, Columns columns,
      CardTypes cardTypes, Bindings bindings, Automations automations,
      ExpressionEngine engine, CardFieldsValidator validator, People people,
      Clock clock) {
    return new EditAutomation(grants, boards, columns, cardTypes, bindings,
        automations, engine, validator, people, clock);
  }

  @Produces
  @ApplicationScoped
  ListAutomationExecutions listAutomationExecutions(Grants grants,
      Boards boards, Automations automations,
      AutomationExecutions executions) {
    return new ListAutomationExecutions(grants, boards, automations,
        executions);
  }

  @Produces
  @ApplicationScoped
  RemoveAutomation removeAutomation(Grants grants, Boards boards,
      Automations automations, Clock clock) {
    return new RemoveAutomation(grants, boards, automations, clock);
  }

  @Produces
  @ApplicationScoped
  ListAutomations listAutomations(Grants grants, Boards boards,
      Automations automations) {
    return new ListAutomations(grants, boards, automations);
  }

  @Produces
  @ApplicationScoped
  FindAutomation findAutomation(Grants grants, Boards boards,
      Automations automations) {
    return new FindAutomation(grants, boards, automations);
  }

  @Produces
  @ApplicationScoped
  TestAutomation testAutomation(Grants grants, Boards boards,
      Automations automations, ExpressionEngine engine) {
    return new TestAutomation(grants, boards, automations, engine);
  }

  @Produces
  @ApplicationScoped
  ListAutomationTemplates listAutomationTemplates(Grants grants) {
    return new ListAutomationTemplates(grants);
  }
}
