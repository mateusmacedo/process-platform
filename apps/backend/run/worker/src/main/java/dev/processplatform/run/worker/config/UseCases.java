package dev.processplatform.run.worker.config;

import java.time.Clock;

import dev.processplatform.process.cel.CelExpressionEngine;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.run.core.application.service.ActivateStartSubscriptions;
import dev.processplatform.run.core.application.service.AdvanceMigrationBatch;
import dev.processplatform.run.core.application.service.AnalyzeMigrationPlan;
import dev.processplatform.run.core.application.service.ApplyEngineResult;
import dev.processplatform.run.core.application.service.ArchiveAppliedDeliveries;
import dev.processplatform.run.core.application.service.BroadcastSignal;
import dev.processplatform.run.core.application.service.CancelWorkspaceRuns;
import dev.processplatform.run.core.application.service.ConfirmMilestone;
import dev.processplatform.run.core.application.service.DeletedWorkspaces;
import dev.processplatform.run.core.application.service.DeliverAdHocActivity;
import dev.processplatform.run.core.application.service.DeliverDecision;
import dev.processplatform.run.core.application.service.DeliverExternalSignal;
import dev.processplatform.run.core.application.service.DeliverMessage;
import dev.processplatform.run.core.application.service.DeliverResolution;
import dev.processplatform.run.core.application.service.DeliverRetainedMessages;
import dev.processplatform.run.core.application.service.DeliverSignal;
import dev.processplatform.run.core.application.service.EventStarts;
import dev.processplatform.run.core.application.service.ExpireRetainedMessages;
import dev.processplatform.run.core.application.service.FindAppliedDelivery;
import dev.processplatform.run.core.application.service.FireStartOccurrence;
import dev.processplatform.run.core.application.service.FireTimerStart;
import dev.processplatform.run.core.application.service.ForwardIntervention;
import dev.processplatform.run.core.application.service.MigrationConductor;
import dev.processplatform.run.core.application.service.ProjectRunEffects;
import dev.processplatform.run.core.application.service.PublishMessage;
import dev.processplatform.run.core.application.service.ReconcileMigrations;
import dev.processplatform.run.core.application.service.ReconcileRun;
import dev.processplatform.run.core.application.service.RecordChildRun;
import dev.processplatform.run.core.application.service.RecordRunStart;
import dev.processplatform.run.core.application.service.RejectAdHocActivity;
import dev.processplatform.run.core.application.service.RejectDecision;
import dev.processplatform.run.core.application.service.RejectMessage;
import dev.processplatform.run.core.application.service.RejectResolution;
import dev.processplatform.run.core.application.service.RejectSignal;
import dev.processplatform.run.core.application.service.RemoveStartSubscriptions;
import dev.processplatform.run.core.application.service.ReportCapacityExpiry;
import dev.processplatform.run.core.domain.port.out.AppliedDeliveries;
import dev.processplatform.run.core.domain.port.out.ExecutionEngine;
import dev.processplatform.run.core.domain.port.out.MessageDelivery;
import dev.processplatform.run.core.domain.port.out.MessageDestinations;
import dev.processplatform.run.core.domain.port.out.MessageWaits;
import dev.processplatform.run.core.domain.port.out.MigrationAnalyses;
import dev.processplatform.run.core.domain.port.out.MigrationBatches;
import dev.processplatform.run.core.domain.port.out.MigrationPlans;
import dev.processplatform.run.core.domain.port.out.MigrationReanalysis;
import dev.processplatform.run.core.domain.port.out.MigrationRecords;
import dev.processplatform.run.core.domain.port.out.MigrationRequests;
import dev.processplatform.run.core.domain.port.out.MigrationTargets;
import dev.processplatform.run.core.domain.port.out.ProcessVersions;
import dev.processplatform.run.core.domain.port.out.RetainedMessages;
import dev.processplatform.run.core.domain.port.out.RunTimeline;
import dev.processplatform.run.core.domain.port.out.Runs;
import dev.processplatform.run.core.domain.port.out.SignalDelivery;
import dev.processplatform.run.core.domain.port.out.SignalSubscribers;
import dev.processplatform.run.core.domain.port.out.StartOccurrences;
import dev.processplatform.run.core.domain.port.out.StartSubscriptions;
import dev.processplatform.run.core.domain.port.out.StartTimers;
import dev.processplatform.run.core.domain.port.out.StartableProcesses;
import dev.processplatform.run.core.domain.port.out.WorkspaceClosures;
import dev.processplatform.run.core.domain.port.out.WorkspaceStatusQuery;
import dev.processplatform.run.persistence.DynamoStartOccurrences;
import dev.processplatform.run.persistence.TableName;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;
import jakarta.inject.Singleton;

/**
 * A raiz de composição do worker: os casos de uso do {@code run-core} que a
 * fila de entrada, as atividades do workflow e o reconciliador chamam, sobre
 * a projeção da {@code run-persistence}, o motor e a consulta ao
 * {@code process}.
 */
@ApplicationScoped
public class UseCases {

  /** NOTE: {@code Singleton}, porque um record não aceita proxy. */
  @Produces
  @Singleton
  TableName tableName(ProjectionSettings settings) {
    return new TableName(settings.tableName());
  }

  /** NOTE: {@code Singleton}, porque um {@code Clock} do JDK não aceita proxy. */
  @Produces
  @Singleton
  Clock clock() {
    return Clock.systemUTC();
  }

  @Produces
  @ApplicationScoped
  RecordRunStart recordRunStart(Runs runs, ProcessVersions versions,
      ExecutionEngine engine, Clock clock,
      DeletedWorkspaces deletedWorkspaces) {
    return new RecordRunStart(runs, versions, engine, clock,
        deletedWorkspaces);
  }

  @Produces
  DeletedWorkspaces deletedWorkspaces(WorkspaceClosures closures,
      WorkspaceStatusQuery status) {
    return new DeletedWorkspaces(closures, status);
  }

  @Produces
  @ApplicationScoped
  ArchiveAppliedDeliveries archiveAppliedDeliveries(
      AppliedDeliveries applied) {
    return new ArchiveAppliedDeliveries(applied);
  }

  @Produces
  @ApplicationScoped
  FindAppliedDelivery findAppliedDelivery(AppliedDeliveries applied) {
    return new FindAppliedDelivery(applied);
  }

  @Produces
  @ApplicationScoped
  RecordChildRun recordChildRun(Runs runs, ProcessVersions versions,
      Clock clock, DeletedWorkspaces deletedWorkspaces) {
    return new RecordChildRun(runs, versions, clock, deletedWorkspaces);
  }

  @Produces
  @ApplicationScoped
  DeliverDecision deliverDecision(Runs runs, RunTimeline timeline,
      ExecutionEngine engine, Clock clock) {
    return new DeliverDecision(runs, timeline, engine, clock);
  }

  @Produces
  @ApplicationScoped
  DeliverSignal deliverSignal(Runs runs, RunTimeline timeline,
      ExecutionEngine engine, Clock clock) {
    return new DeliverSignal(runs, timeline, engine, clock);
  }

  @Produces
  @ApplicationScoped
  DeliverAdHocActivity deliverAdHocActivity(Runs runs, RunTimeline timeline,
      ExecutionEngine engine, Clock clock) {
    return new DeliverAdHocActivity(runs, timeline, engine, clock);
  }

  @Produces
  @ApplicationScoped
  BroadcastSignal broadcastSignal(SignalSubscribers subscribers,
      SignalDelivery delivery, EventStarts starts) {
    return new BroadcastSignal(subscribers, delivery, starts);
  }

  @Produces
  @ApplicationScoped
  ActivateStartSubscriptions activateStartSubscriptions(
      StartSubscriptions subscriptions, StartableProcesses processes,
      StartTimers timers, ExpressionEngine expressions,
      DeletedWorkspaces deletedWorkspaces) {
    return new ActivateStartSubscriptions(subscriptions, processes, timers,
        expressions, deletedWorkspaces);
  }

  @Produces
  @ApplicationScoped
  RemoveStartSubscriptions removeStartSubscriptions(
      StartSubscriptions subscriptions, StartTimers timers) {
    return new RemoveStartSubscriptions(subscriptions, timers);
  }

  /**
   * WHY: a reserva de uma execução que não nasceu dura o mesmo que a ocorrência
   * gravada: até lá o pedido dela ainda pode voltar da DLQ do quadro.
   */
  @Produces
  @ApplicationScoped
  FireStartOccurrence fireStartOccurrence(StartOccurrences occurrences,
      StartSubscriptions subscriptions, StartableProcesses processes,
      Runs runs, ExpressionEngine expressions, Clock clock) {
    return new FireStartOccurrence(occurrences, subscriptions, processes, runs,
        expressions, clock, DynamoStartOccurrences.REMEMBERED_FOR);
  }

  @Produces
  @ApplicationScoped
  FireTimerStart fireTimerStart(StartSubscriptions subscriptions,
      FireStartOccurrence fire) {
    return new FireTimerStart(subscriptions, fire);
  }

  @Produces
  @ApplicationScoped
  EventStarts eventStarts(StartSubscriptions subscriptions,
      StartOccurrences occurrences, FireStartOccurrence fire, Clock clock) {
    return new EventStarts(subscriptions, occurrences, fire, clock);
  }

  @Produces
  @ApplicationScoped
  DeliverMessage deliverMessage(Runs runs, RunTimeline timeline,
      MessageDelivery delivery, Clock clock) {
    return new DeliverMessage(runs, timeline, delivery, clock);
  }

  /** A linguagem das expressões que tiram as chaves de uma mensagem. */
  @Produces
  @ApplicationScoped
  ExpressionEngine expressionEngine() {
    return new CelExpressionEngine();
  }

  @Produces
  @ApplicationScoped
  PublishMessage publishMessage(MessageWaits waits,
      MessageDestinations destinations, MessageDelivery delivery,
      RetainedMessages retained, EventStarts starts,
      ExpressionEngine expressions, Clock clock) {
    return new PublishMessage(waits, destinations, delivery, retained, starts,
        expressions, clock);
  }

  @Produces
  @ApplicationScoped
  DeliverRetainedMessages deliverRetainedMessages(RetainedMessages retained,
      MessageDestinations destinations, MessageDelivery delivery,
      ExpressionEngine expressions, Clock clock) {
    return new DeliverRetainedMessages(retained, destinations, delivery,
        expressions, clock);
  }

  @Produces
  @ApplicationScoped
  ExpireRetainedMessages expireRetainedMessages(RetainedMessages retained,
      Clock clock) {
    return new ExpireRetainedMessages(retained, clock);
  }

  @Produces
  @ApplicationScoped
  RejectMessage rejectMessage(Runs runs, Clock clock) {
    return new RejectMessage(runs, clock);
  }

  @Produces
  @ApplicationScoped
  DeliverExternalSignal deliverExternalSignal(Runs runs,
      DeliverSignal deliverSignal) {
    return new DeliverExternalSignal(runs, deliverSignal);
  }

  @Produces
  @ApplicationScoped
  DeliverResolution deliverResolution(Runs runs, RunTimeline timeline,
      ExecutionEngine engine, Clock clock) {
    return new DeliverResolution(runs, timeline, engine, clock);
  }

  @Produces
  @ApplicationScoped
  ConfirmMilestone confirmMilestone(Runs runs, ExecutionEngine engine) {
    return new ConfirmMilestone(runs, engine);
  }

  @Produces
  @ApplicationScoped
  ReportCapacityExpiry reportCapacityExpiry(Runs runs,
      ExecutionEngine engine) {
    return new ReportCapacityExpiry(runs, engine);
  }

  @Produces
  @ApplicationScoped
  CancelWorkspaceRuns cancelWorkspaceRuns(Runs runs, Clock clock) {
    return new CancelWorkspaceRuns(runs, clock);
  }

  @Produces
  @ApplicationScoped
  ProjectRunEffects projectRunEffects(Runs runs, Clock clock) {
    return new ProjectRunEffects(runs, clock);
  }

  @Produces
  @ApplicationScoped
  ApplyEngineResult applyEngineResult(Runs runs, Clock clock) {
    return new ApplyEngineResult(runs, clock);
  }

  @Produces
  @ApplicationScoped
  RejectDecision rejectDecision(Runs runs, Clock clock) {
    return new RejectDecision(runs, clock);
  }

  @Produces
  @ApplicationScoped
  RejectSignal rejectSignal(Runs runs, Clock clock) {
    return new RejectSignal(runs, clock);
  }

  @Produces
  @ApplicationScoped
  RejectAdHocActivity rejectAdHocActivity(Runs runs, Clock clock) {
    return new RejectAdHocActivity(runs, clock);
  }

  @Produces
  @ApplicationScoped
  RejectResolution rejectResolution(Runs runs, Clock clock) {
    return new RejectResolution(runs, clock);
  }

  @Produces
  @ApplicationScoped
  ForwardIntervention forwardIntervention(Runs runs,
      ExecutionEngine engine, Clock clock) {
    return new ForwardIntervention(runs, engine, clock);
  }

  @Produces
  @ApplicationScoped
  ReconcileRun reconcileRun(Runs runs, ExecutionEngine engine, Clock clock) {
    return new ReconcileRun(runs, engine, clock);
  }

  @Produces
  @ApplicationScoped
  AdvanceMigrationBatch advanceMigrationBatch(MigrationBatches batches,
      MigrationRecords records, MigrationAnalyses analyses,
      MigrationRequests requests, Clock clock) {
    return new AdvanceMigrationBatch(batches, records, analyses, requests,
        clock);
  }

  @Produces
  @ApplicationScoped
  AnalyzeMigrationPlan analyzeMigrationPlan(MigrationAnalyses analyses,
      MigrationPlans plans, Runs runs, MigrationReanalysis reanalysis,
      Clock clock) {
    return new AnalyzeMigrationPlan(analyses, plans, runs, reanalysis, clock);
  }

  /** NOTE: {@code Singleton}, porque um record não aceita proxy. */
  @Produces
  @Singleton
  MigrationConductor.PlanLookups migrationPlanLookups(MigrationPlans plans,
      MigrationTargets targets, MigrationReanalysis reanalysis) {
    return new MigrationConductor.PlanLookups(plans, targets, reanalysis);
  }

  /** NOTE: {@code Singleton}, porque um record não aceita proxy. */
  @Produces
  @Singleton
  MigrationConductor.Tracking migrationTracking(MigrationRecords records,
      AdvanceMigrationBatch batchAdvance) {
    return new MigrationConductor.Tracking(records, batchAdvance);
  }

  @Produces
  @ApplicationScoped
  MigrationConductor migrationConductor(Runs runs,
      MigrationConductor.Tracking tracking,
      MigrationConductor.PlanLookups lookups, ExecutionEngine engine,
      Clock clock, MigrationSettings settings,
      DeletedWorkspaces deletedWorkspaces) {
    return new MigrationConductor(runs, tracking, lookups, engine, clock,
        new MigrationConductor.Timings(settings.pauseTimeout(),
            settings.swapResendAfter()),
        deletedWorkspaces);
  }

  @Produces
  @ApplicationScoped
  ReconcileMigrations reconcileMigrations(MigrationRecords records,
      MigrationConductor conductor, AdvanceMigrationBatch batchAdvance,
      Clock clock, MigrationSettings settings) {
    return new ReconcileMigrations(records, conductor, batchAdvance, clock,
        settings.quietPeriod());
  }
}
