package dev.processplatform.assistance.config;

import java.time.Clock;
import java.time.Duration;
import java.util.Map;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Produces;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import dev.processplatform.assistance.core.application.service.ExplainPath;
import dev.processplatform.assistance.core.domain.port.out.ActivityCatalog;
import dev.processplatform.assistance.core.domain.port.out.ExplainedCards;
import dev.processplatform.assistance.core.domain.port.out.ExplainedRuns;
import dev.processplatform.assistance.core.domain.port.out.ExplainedTasks;
import dev.processplatform.assistance.core.domain.port.out.ExplainedVersions;
import dev.processplatform.process.cel.CelExpressionEngine;
import dev.processplatform.assistance.adapters.in.rest.SuggestionsResource;
import dev.processplatform.assistance.core.application.service.CancelSuggestion;
import dev.processplatform.assistance.core.application.service.ChangeSettings;
import dev.processplatform.assistance.core.application.service.ListOpenSuggestions;
import dev.processplatform.assistance.core.application.service.ListSuggestionChanges;
import dev.processplatform.assistance.core.application.service.ReadMonthlySpend;
import dev.processplatform.assistance.core.application.service.ReadSettings;
import dev.processplatform.assistance.core.application.service.ReadSuggestion;
import dev.processplatform.assistance.core.application.service.ReadSuggestionParts;
import dev.processplatform.assistance.core.application.service.RequestSuggestion;
import dev.processplatform.assistance.core.application.service.ResolveSuggestion;
import dev.processplatform.assistance.core.application.service.StopSuggestion;
import dev.processplatform.assistance.core.domain.model.RequestLimits;
import dev.processplatform.assistance.core.domain.port.out.ChangedSuggestions;
import dev.processplatform.assistance.core.domain.port.out.FillCards;
import dev.processplatform.assistance.core.domain.port.out.FillTasks;
import dev.processplatform.assistance.core.domain.port.out.Grants;
import dev.processplatform.assistance.core.domain.port.out.OpenRequestStore;
import dev.processplatform.assistance.core.domain.port.out.PendingSuggestions;
import dev.processplatform.assistance.core.domain.port.out.ProcessDrafts;
import dev.processplatform.assistance.core.domain.port.out.SettingsStore;
import dev.processplatform.assistance.core.domain.port.out.Spending;
import dev.processplatform.assistance.core.domain.port.out.SuggestionPartsAfter;
import dev.processplatform.assistance.core.domain.port.out.SuggestionQueue;
import dev.processplatform.assistance.core.domain.port.out.SuggestionResolutions;
import dev.processplatform.assistance.core.domain.port.out.SuggestionStops;
import dev.processplatform.assistance.core.domain.port.out.Suggestions;
import dev.processplatform.assistance.persistence.SpendLimit;
import dev.processplatform.assistance.persistence.TableName;
import dev.processplatform.outbox.MetricLines;
import dev.processplatform.rest.errors.AccessFailureCounter;
import dev.processplatform.rest.errors.RefusalCounter;

/** Monta os casos de uso com as portas. */
public class UseCases {

  private static final RequestLimits LIMITS = new RequestLimits(4_000, 60_000,
      Duration.ofMinutes(2), Duration.ofHours(1));

  @Produces
  Clock clock() {
    return Clock.systemUTC();
  }

  @Produces
  TableName tableName(
      @ConfigProperty(name = "assistance.table-name") String name) {
    return new TableName(name);
  }

  @Produces
  SpendLimit spendLimit(
      @ConfigProperty(
          name = "processplatform.assistance.monthly-limit-micros") long micros) {
    return new SpendLimit(micros);
  }

  @Produces
  @ApplicationScoped
  RequestSuggestion requestSuggestion(Grants grants,
      RequestSuggestion.Ports ports, Clock clock) {
    return new RequestSuggestion(grants, ports, LIMITS, clock);
  }

  @Produces
  RequestSuggestion.Ports requestSuggestionPorts(SettingsStore settings,
      RequestSuggestion.Materials materials, Suggestions suggestions,
      Spending spending, SuggestionQueue queue, OpenRequestStore openRequests) {
    return new RequestSuggestion.Ports(settings, materials, suggestions,
        spending, queue, openRequests);
  }

  @Produces
  RequestSuggestion.Materials suggestionMaterials(ProcessDrafts drafts,
      FillTasks tasks, FillCards cards, ActivityCatalog activities) {
    return new RequestSuggestion.Materials(drafts, tasks, cards, activities);
  }

  @Produces
  @ApplicationScoped
  ListOpenSuggestions listOpenSuggestions(Grants grants, SettingsStore settings,
      PendingSuggestions pending, Clock clock) {
    return new ListOpenSuggestions(grants, settings, pending, clock);
  }

  @Produces
  @ApplicationScoped
  ReadSuggestion readSuggestion(Grants grants, SettingsStore settings,
      Suggestions suggestions, Clock clock) {
    return new ReadSuggestion(grants, settings, suggestions, clock);
  }

  @Produces
  @ApplicationScoped
  ReadSuggestionParts readSuggestionParts(SuggestionPartsAfter parts) {
    return new ReadSuggestionParts(parts);
  }

  @Produces
  SuggestionsResource.Reads suggestionReads(ListOpenSuggestions open,
      ReadSuggestion one, ReadSuggestionParts parts) {
    return new SuggestionsResource.Reads(open, one, parts);
  }

  @Produces
  @ApplicationScoped
  CancelSuggestion cancelSuggestion(Grants grants, SettingsStore settings,
      Suggestions suggestions, OpenRequestStore openRequests, Clock clock) {
    return new CancelSuggestion(grants, settings, suggestions, openRequests,
        clock);
  }

  @Produces
  @ApplicationScoped
  StopSuggestion stopSuggestion(Grants grants, SettingsStore settings,
      Suggestions suggestions, SuggestionStops stops, Clock clock) {
    return new StopSuggestion(grants, settings, suggestions, stops, clock);
  }

  @Produces
  @ApplicationScoped
  ResolveSuggestion resolveSuggestion(Grants grants, Suggestions suggestions,
      SuggestionResolutions resolutions, Clock clock) {
    return new ResolveSuggestion(grants, suggestions, resolutions, clock);
  }

  @Produces
  @ApplicationScoped
  ReadSettings readSettings(Grants grants, SettingsStore settings) {
    return new ReadSettings(grants, settings);
  }

  @Produces
  @ApplicationScoped
  ReadMonthlySpend readMonthlySpend(Spending spending, Clock clock) {
    return new ReadMonthlySpend(spending, clock);
  }

  @Produces
  @ApplicationScoped
  ChangeSettings changeSettings(Grants grants, SettingsStore settings,
      Clock clock) {
    return new ChangeSettings(grants, settings, clock);
  }

  @Produces
  @ApplicationScoped
  ListSuggestionChanges listSuggestionChanges(Grants grants,
      ChangedSuggestions changed) {
    return new ListSuggestionChanges(grants, changed);
  }

  @Produces
  @ApplicationScoped
  ExplainPath explainPath(Grants grants, SettingsStore settings,
      ExplainPath.Sources sources, Clock clock) {
    return new ExplainPath(grants, settings, sources, new CelExpressionEngine(),
        clock, ExplainPath.Deadlines.DEFAULT);
  }

  @Produces
  ExplainPath.Sources explainedSources(ExplainedCards cards, ExplainedRuns runs,
      ExplainedVersions versions, ExplainedTasks tasks) {
    return new ExplainPath.Sources(cards, runs, versions, tasks);
  }

  @Produces
  @ApplicationScoped
  AccessFailureCounter accessFailures() {
    MetricLines metrics = MetricLines.ofThisApplication();
    return reason -> metrics.count(MetricLines.ACCESS_UNAVAILABLE, 1,
        Map.of("reason", reason));
  }

  @Produces
  @ApplicationScoped
  RefusalCounter refusals() {
    MetricLines metrics = MetricLines.ofThisApplication();
    return refusal -> metrics.count(MetricLines.REQUEST_REFUSALS, 1,
        refusal.properties());
  }
}
