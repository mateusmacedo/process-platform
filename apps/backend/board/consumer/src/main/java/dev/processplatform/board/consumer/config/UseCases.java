package dev.processplatform.board.consumer.config;

import java.time.Clock;
import java.util.UUID;

import dev.processplatform.board.consumer.adapters.in.WorkspaceRefusals;
import dev.processplatform.board.core.application.service.AdmitCapacityWaits;
import dev.processplatform.board.core.application.service.AdmitWaitingOccurrences;
import dev.processplatform.board.core.application.service.ApplyMilestone;
import dev.processplatform.board.core.application.service.AutomationBoardPorts;
import dev.processplatform.board.core.application.service.AutomationRulePorts;
import dev.processplatform.board.core.application.service.CloseCardRun;
import dev.processplatform.board.core.application.service.CreateCard;
import dev.processplatform.board.core.application.service.CreateCardForEventStart;
import dev.processplatform.board.core.application.service.CreateCardFromIntegration;
import dev.processplatform.board.core.application.service.DeletedWorkspaces;
import dev.processplatform.board.core.application.service.FinishDelegatedCard;
import dev.processplatform.board.core.application.service.OccurrencePorts;
import dev.processplatform.board.core.application.service.ReconcileCapacityWaits;
import dev.processplatform.board.core.application.service.ReconcileWaitingOccurrences;
import dev.processplatform.board.core.application.service.ReleaseDelegatedSteps;
import dev.processplatform.board.core.application.service.RunAutomations;
import dev.processplatform.board.core.application.service.RunScheduledAutomations;
import dev.processplatform.board.core.application.service.RunStarts;
import dev.processplatform.board.core.application.service.ShutDownBoardWorkspace;
import dev.processplatform.board.core.application.service.SwapCardRun;
import dev.processplatform.board.core.domain.model.CardId;
import dev.processplatform.board.core.domain.model.RunId;
import dev.processplatform.board.core.domain.port.out.AutomationExecutions;
import dev.processplatform.board.core.domain.port.out.Automations;
import dev.processplatform.board.core.domain.port.out.Bindings;
import dev.processplatform.board.core.domain.port.out.Boards;
import dev.processplatform.board.core.domain.port.out.CapacityWaits;
import dev.processplatform.board.core.domain.port.out.CardFieldsValidator;
import dev.processplatform.board.core.domain.port.out.CardTypes;
import dev.processplatform.board.core.domain.port.out.Cards;
import dev.processplatform.board.core.domain.port.out.Columns;
import dev.processplatform.board.core.domain.port.out.Grants;
import dev.processplatform.board.core.domain.port.out.RunSwapAnswers;
import dev.processplatform.board.core.domain.port.out.StartOccurrences;
import dev.processplatform.board.core.domain.port.out.WorkspaceClosures;
import dev.processplatform.board.core.domain.port.out.WorkspaceStatusQuery;
import dev.processplatform.board.persistence.TableName;
import dev.processplatform.outbox.OutboxSettings;
import dev.processplatform.process.cel.CelExpressionEngine;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

/**
 * WHY: os casos de uso do núcleo não conhecem CDI; aqui eles são montados à
 * mão sobre os adaptadores da tabela (lib {@code board-persistence}) e
 * entregues ao container.
 */
@ApplicationScoped
public class UseCases {

  /** NOTE: {@code Singleton}, porque um record não aceita proxy. */
  @Produces
  @Singleton
  TableName tableName(ConsumerConfig config) {
    return new TableName(config.tableName());
  }

  /**
   * A tabela e o barramento do publicador e da varredura da outbox (lib
   * {@code outbox}).
   *
   * <p>
   * NOTE: {@code Singleton}, porque um record não aceita proxy.
   */
  @Produces
  @Singleton
  OutboxSettings outboxSettings(ConsumerConfig config) {
    return new OutboxSettings(config.tableName(), config.domainBusArn());
  }

  /** NOTE: {@code Singleton}, porque um {@code Clock} do JDK não aceita proxy. */
  @Produces
  @Singleton
  Clock clock() {
    return Clock.systemUTC();
  }

  @Produces
  @ApplicationScoped
  ApplyMilestone applyMilestone(Boards boards, Columns columns, Cards cards,
      Bindings bindings, CapacityWaits waits, ConsumerConfig config,
      Clock clock) {
    return new ApplyMilestone(boards, columns, cards, bindings, waits,
        config.capacityWaitTimeout(), clock);
  }

  @Produces
  @ApplicationScoped
  AdmitCapacityWaits admitCapacityWaits(Boards boards, Columns columns,
      Cards cards, CapacityWaits waits, Clock clock,
      DeletedWorkspaces deletedWorkspaces) {
    return new AdmitCapacityWaits(boards, columns, cards, waits, clock,
        deletedWorkspaces);
  }

  @Produces
  @ApplicationScoped
  ReconcileCapacityWaits reconcileCapacityWaits(Boards boards,
      Columns columns, Cards cards, CapacityWaits waits, Clock clock,
      DeletedWorkspaces deletedWorkspaces) {
    return new ReconcileCapacityWaits(boards, columns, cards, waits, clock,
        deletedWorkspaces,
        WorkspaceRefusals.noticesOf(WorkspaceRefusals.CAPACITY));
  }

  @Produces
  @ApplicationScoped
  CloseCardRun closeCardRun(Cards cards, CapacityWaits waits, Clock clock) {
    return new CloseCardRun(cards, waits, clock);
  }

  @Produces
  @ApplicationScoped
  SwapCardRun swapCardRun(Cards cards, Bindings bindings,
      RunSwapAnswers answers, Clock clock) {
    return new SwapCardRun(cards, bindings, answers, clock);
  }

  @Produces
  @ApplicationScoped
  ReleaseDelegatedSteps releaseDelegatedSteps(Cards cards, Clock clock) {
    return new ReleaseDelegatedSteps(cards, clock);
  }

  @Produces
  @ApplicationScoped
  FinishDelegatedCard finishDelegatedCard(Boards boards, Columns columns,
      Cards cards, Clock clock) {
    return new FinishDelegatedCard(boards, columns, cards, clock);
  }

  @Produces
  @ApplicationScoped
  CreateCardFromIntegration createCardFromIntegration(Boards boards,
      Columns columns, Cards cards, Bindings bindings, Clock clock,
      DeletedWorkspaces deletedWorkspaces) {
    RunStarts starts = new RunStarts(bindings,
        () -> new RunId(UUID.randomUUID().toString()));
    return new CreateCardFromIntegration(new CreateCard(noPersonGrants(),
        boards, columns, cards, starts,
        UseCases::newCard, clock), deletedWorkspaces);
  }

  /** NOTE: sem escopo próprio, porque um record não aceita proxy. */
  @Produces
  OccurrencePorts occurrencePorts(Boards boards, Columns columns, Cards cards,
      Bindings bindings, CapacityWaits waits, StartOccurrences occurrences,
      DeletedWorkspaces deletedWorkspaces) {
    return new OccurrencePorts(boards, columns, cards, bindings, waits,
        occurrences, deletedWorkspaces);
  }

  @Produces
  DeletedWorkspaces deletedWorkspaces(WorkspaceClosures closures,
      WorkspaceStatusQuery status) {
    return new DeletedWorkspaces(closures, status);
  }

  @Produces
  @ApplicationScoped
  ShutDownBoardWorkspace shutDownBoardWorkspace(WorkspaceClosures closures,
      Boards boards, Automations automations, Clock clock) {
    return new ShutDownBoardWorkspace(closures, boards, automations, clock);
  }

  @Produces
  @ApplicationScoped
  CreateCardForEventStart createCardForEventStart(OccurrencePorts ports,
      Clock clock) {
    return new CreateCardForEventStart(ports, UseCases::newCard, clock);
  }

  @Produces
  @ApplicationScoped
  AdmitWaitingOccurrences admitWaitingOccurrences(OccurrencePorts ports,
      Clock clock) {
    return new AdmitWaitingOccurrences(ports, UseCases::newCard, clock,
        WorkspaceRefusals.noticesOf(WorkspaceRefusals.CARD));
  }

  @Produces
  @ApplicationScoped
  ReconcileWaitingOccurrences reconcileWaitingOccurrences(
      OccurrencePorts ports, Clock clock) {
    return new ReconcileWaitingOccurrences(ports, UseCases::newCard, clock,
        WorkspaceRefusals.noticesOf(WorkspaceRefusals.CARD));
  }

  private static CardId newCard() {
    return new CardId(UUID.randomUUID().toString());
  }

  /**
   * WHY: a integração não tem pessoa logada, e o caminho do consumidor só chama
   * {@code CreateCard.createFor}, que não consulta o acesso.
   */
  private static Grants noPersonGrants() {
    return workspace -> Uni.createFrom().failure(new IllegalStateException(
        "a criação pela integração não consulta a pessoa logada"));
  }

  /**
   * NOTE: o limite de iterações é o teto de custo que o CEL 0.13.1 aplica
   * dentro da avaliação; o prazo de parede não é aplicado (limite conhecido,
   * ADR 0047).
   */
  static final int AUTOMATION_MAX_ITERATIONS = 10_000;

  @Produces
  @ApplicationScoped
  ExpressionEngine expressionEngine() {
    return new CelExpressionEngine(AUTOMATION_MAX_ITERATIONS);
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
  RunAutomations runAutomations(AutomationBoardPorts board, Cards cards,
      AutomationRulePorts rules, AutomationExecutions executions, Clock clock,
      DeletedWorkspaces deletedWorkspaces) {
    return new RunAutomations(board, cards, rules, executions, clock,
        deletedWorkspaces);
  }

  @Produces
  @ApplicationScoped
  RunScheduledAutomations runScheduledAutomations(Boards boards, Cards cards,
      Automations automations, RunAutomations runs, Clock clock,
      DeletedWorkspaces deletedWorkspaces) {
    return new RunScheduledAutomations(boards, cards, automations, runs,
        clock, deletedWorkspaces,
        WorkspaceRefusals.noticesOf(WorkspaceRefusals.SCHEDULE));
  }

}
