package dev.processplatform.assistance.consumer.config;

import java.time.Clock;
import java.util.Map;

import jakarta.enterprise.context.ApplicationScoped;

import org.jboss.logging.Logger;

import dev.processplatform.assistance.consumer.adapters.in.tool.ObservedSuggestionTools;
import dev.processplatform.assistance.consumer.adapters.out.inference.ObservedTurnInference;
import dev.processplatform.assistance.core.application.service.AnswerSuggestion;
import dev.processplatform.assistance.core.domain.model.AnswerLimits;
import dev.processplatform.assistance.core.domain.model.SuggestionReport;
import dev.processplatform.assistance.core.domain.port.out.MemberPermissions;
import dev.processplatform.assistance.core.domain.port.out.OpenRequestStore;
import dev.processplatform.assistance.core.domain.port.out.SettingsStore;
import dev.processplatform.assistance.core.domain.port.out.SpendReservations;
import dev.processplatform.assistance.core.domain.port.out.Spending;
import dev.processplatform.assistance.core.domain.port.out.SuggestionProgress;
import dev.processplatform.assistance.core.domain.port.out.Suggestions;
import dev.processplatform.assistance.core.domain.port.out.WorkspaceClosures;
import dev.processplatform.inference.domain.port.out.TurnInference;
import dev.processplatform.outbox.LogContext;
import dev.processplatform.outbox.MetricLines;
import io.opentelemetry.context.Context;
import io.smallrye.mutiny.Uni;

/**
 * Monta o caso de uso de cada mensagem, com a observação dela: o identificador e
 * o trace da sugestão entram nas voltas e nas ferramentas.
 */
@ApplicationScoped
public class Answering {

  private static final Logger LOG = Logger.getLogger(Answering.class);
  private static final String SPEND_PERCENT = "SpendCommittedPercent";

  private final SettingsStore settings;
  private final Suggestions suggestions;
  private final SuggestionProgress progress;
  private final Spending spending;
  private final SpendReservations reservations;
  private final MemberPermissions permissions;
  private final TurnInference inference;
  private final OpenRequestStore openRequests;
  private final WorkspaceClosures closures;
  private final AnswerLimits limits;
  private final Clock clock;
  private final MetricLines metrics = MetricLines.ofThisApplication();

  Answering(SettingsStore settings, Suggestions suggestions,
      SuggestionProgress progress, Spending spending,
      SpendReservations reservations, MemberPermissions permissions,
      TurnInference inference, OpenRequestStore openRequests,
      WorkspaceClosures closures, AnswerLimits limits, Clock clock) {
    this.settings = settings;
    this.suggestions = suggestions;
    this.progress = progress;
    this.spending = spending;
    this.reservations = reservations;
    this.permissions = permissions;
    this.inference = inference;
    this.openRequests = openRequests;
    this.closures = closures;
    this.limits = limits;
    this.clock = clock;
  }

  public Uni<SuggestionReport> answer(AnswerSuggestion.Command command) {
    Context parent = Context.current();
    AnswerSuggestion answerSuggestion = new AnswerSuggestion(settings,
        suggestions, progress, spending, reservations, permissions,
        new ObservedTurnInference(inference, metrics, command.suggestion(),
            parent),
        new ObservedSuggestionTools(limits, clock, metrics, parent),
        openRequests, closures, limits, clock);
    return answerSuggestion.execute(command).call(this::measureSpend);
  }

  /**
   * NOTE: o comprometido do mês depois de cada sugestão, para o alerta avisar
   * antes da recusa. A leitura que falha não desfaz a resposta já gravada.
   */
  private Uni<Void> measureSpend(SuggestionReport report) {
    if (report == null) {
      return Uni.createFrom().voidItem();
    }
    return spending.of(report.workspace(), clock.instant())
        .invoke(spend -> metrics.count(SPEND_PERCENT, spend.usedPercent(),
            Map.of(LogContext.WORKSPACE_ID, report.workspace().value())))
        .replaceWithVoid().onFailure()
        .invoke(failure -> LOG.warnf("Spend not measured workspaceId=%s"
            + " cause=%s", report.workspace().value(),
            failure.getClass().getSimpleName()))
        .onFailure().recoverWithNull();
  }
}
