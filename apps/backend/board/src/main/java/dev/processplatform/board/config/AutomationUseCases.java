package dev.processplatform.board.config;

import java.time.Clock;

import dev.processplatform.board.core.application.service.AutomationBoardPorts;
import dev.processplatform.board.core.application.service.AutomationQueries;
import dev.processplatform.board.core.application.service.AutomationRulePorts;
import dev.processplatform.board.core.application.service.AutomationWriteCases;
import dev.processplatform.board.core.application.service.CreateAutomation;
import dev.processplatform.board.core.application.service.EditAutomation;
import dev.processplatform.board.core.application.service.FindAutomation;
import dev.processplatform.board.core.application.service.ListAutomationExecutions;
import dev.processplatform.board.core.application.service.ListAutomationTemplates;
import dev.processplatform.board.core.application.service.ListAutomations;
import dev.processplatform.board.core.application.service.RemoveAutomation;
import dev.processplatform.board.core.application.service.TestAutomation;
import dev.processplatform.board.core.domain.model.AutomationId;
import dev.processplatform.board.core.domain.port.out.AutomationExecutions;
import dev.processplatform.board.core.domain.port.out.Automations;
import dev.processplatform.board.core.domain.port.out.Bindings;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.CardFieldsValidator;
import dev.processplatform.board.core.domain.port.out.CardTypes;
import dev.processplatform.board.core.domain.port.out.Columns;
import dev.processplatform.board.core.domain.port.out.Grants;
import dev.processplatform.board.core.domain.port.out.People;
import dev.processplatform.process.cel.CelExpressionEngine;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;

/** Os casos de uso das automações do quadro (ADR 0047). */
@ApplicationScoped
public class AutomationUseCases {

  @Produces
  @ApplicationScoped
  ExpressionEngine expressionEngine() {
    return new CelExpressionEngine();
  }

  @Produces
  AutomationBoardPorts automationBoardPorts(Boards boards, Columns columns,
      CardTypes cardTypes, Bindings bindings) {
    return new AutomationBoardPorts(boards, columns, cardTypes, bindings);
  }

  @Produces
  AutomationRulePorts automationRulePorts(Automations automations,
      ExpressionEngine engine, CardFieldsValidator validator) {
    return new AutomationRulePorts(automations, engine, validator);
  }

  @Produces
  @ApplicationScoped
  CreateAutomation createAutomation(Grants grants,
      AutomationBoardPorts board, People people, AutomationRulePorts rules,
      Clock clock) {
    return new CreateAutomation(grants, board, people, rules,
        () -> new AutomationId(Ids.newId()), clock);
  }

  @Produces
  @ApplicationScoped
  EditAutomation editAutomation(Grants grants, AutomationBoardPorts board,
      People people, AutomationRulePorts rules, Clock clock) {
    return new EditAutomation(grants, board, people, rules, clock);
  }

  @Produces
  AutomationQueries automationQueries(ListAutomations listAutomations,
      FindAutomation findAutomation,
      ListAutomationExecutions listAutomationExecutions) {
    return new AutomationQueries(listAutomations, findAutomation,
        listAutomationExecutions);
  }

  @Produces
  AutomationWriteCases automationWriteCases(CreateAutomation createAutomation,
      EditAutomation editAutomation, RemoveAutomation removeAutomation,
      TestAutomation testAutomation) {
    return new AutomationWriteCases(createAutomation, editAutomation,
        removeAutomation, testAutomation);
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
