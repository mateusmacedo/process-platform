package dev.processplatform.assistance.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.model.RecordedResolution;
import dev.processplatform.assistance.core.domain.model.ResolutionReport;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionResolution;
import dev.processplatform.assistance.core.domain.model.ValidationTally;
import dev.processplatform.assistance.core.domain.model.WorkspaceGrants;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.Grants;
import dev.processplatform.assistance.core.domain.port.out.SuggestionResolutions;
import dev.processplatform.assistance.core.domain.port.out.Suggestions;
import io.smallrye.mutiny.Uni;

/**
 * Registra o que a pessoa fez com a sugestão, a pedido só de quem a pediu.
 *
 * <p>
 * NOTE: vale também com a chave do espaço desligada, como o cancelamento.
 */
public final class ResolveSuggestion {

  /**
   * O desfecho informado.
   *
   * @param validation
   *          a contagem da validação, ou nula quando nada foi validado
   */
  public record Command(WorkspaceId workspace, SuggestionId suggestion,
      SuggestionResolution resolution, ValidationTally validation) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(suggestion, "suggestion");
      Objects.requireNonNull(resolution, "resolution");
    }
  }

  private final Grants grants;
  private final Suggestions suggestions;
  private final SuggestionResolutions resolutions;
  private final Clock clock;

  public ResolveSuggestion(Grants grants, Suggestions suggestions,
      SuggestionResolutions resolutions, Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.suggestions = Objects.requireNonNull(suggestions, "suggestions");
    this.resolutions = Objects.requireNonNull(resolutions, "resolutions");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<ResolutionReport> execute(Command command) {
    return grants.in(command.workspace())
        .flatMap(granted -> find(command)
            .invoke(found -> requireAuthor(found, granted)))
        .flatMap(found -> register(command, found));
  }

  private Uni<Suggestion> find(Command command) {
    return suggestions.find(command.workspace(), command.suggestion())
        .onItem().ifNull().failWith(AssistanceError::notFound);
  }

  /**
   * WHY: quem não pode ver a sugestão recebe 404, para o identificador não se
   * revelar; quem vê e não a pediu recebe 403.
   */
  private static void requireAuthor(Suggestion found,
      WorkspaceGrants granted) {
    found.requireReadableBy(granted);
    if (!found.belongsTo(granted.person())) {
      throw AssistanceError.forbidden();
    }
  }

  private Uni<ResolutionReport> register(Command command, Suggestion found) {
    RecordedResolution informed = new RecordedResolution(command.resolution(),
        command.validation(), clock.instant());
    return resolutions
        .resolve(command.workspace(), command.suggestion(), informed)
        .flatMap(written -> written.booleanValue()
            ? Uni.createFrom().item(report(command, found, true))
            : repeated(command, found));
  }

  /** A escrita recusada: a repetição do mesmo desfecho, ou o conflito. */
  private Uni<ResolutionReport> repeated(Command command, Suggestion found) {
    return resolutions
        .resolutionOf(command.workspace(), command.suggestion())
        .onItem().ifNull().failWith(AssistanceError::notFound)
        .map(first -> {
          if (first.resolution() != command.resolution()) {
            throw AssistanceError.resolutionConflict();
          }
          return report(command, found, false);
        });
  }

  private static ResolutionReport report(Command command, Suggestion found,
      boolean recorded) {
    return new ResolutionReport(command.suggestion(), found.intent(),
        command.resolution(), command.validation(), recorded);
  }
}
