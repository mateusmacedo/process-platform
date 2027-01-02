package dev.processplatform.assistance.core.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.assistance.core.domain.model.AssistancePermission;
import dev.processplatform.assistance.core.domain.model.AssistanceSettings;
import dev.processplatform.assistance.core.domain.model.CatalogActivity;
import dev.processplatform.assistance.core.domain.model.FillCard;
import dev.processplatform.assistance.core.domain.model.FillSources;
import dev.processplatform.assistance.core.domain.model.FillTarget;
import dev.processplatform.assistance.core.domain.model.FillTask;
import dev.processplatform.assistance.core.domain.model.MonthlySpend;
import dev.processplatform.assistance.core.domain.model.PersonId;
import dev.processplatform.assistance.core.domain.model.RequestLimits;
import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionBase;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionIntent;
import dev.processplatform.assistance.core.domain.model.SuggestionRequest;
import dev.processplatform.assistance.core.domain.model.WorkspaceGrants;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.assistance.core.domain.port.out.ActivityCatalog;
import dev.processplatform.assistance.core.domain.port.out.FillCards;
import dev.processplatform.assistance.core.domain.port.out.FillTasks;
import dev.processplatform.assistance.core.domain.port.out.Grants;
import dev.processplatform.assistance.core.domain.port.out.OpenRequestStore;
import dev.processplatform.assistance.core.domain.port.out.ProcessDrafts;
import dev.processplatform.assistance.core.domain.port.out.SettingsStore;
import dev.processplatform.assistance.core.domain.port.out.Spending;
import dev.processplatform.assistance.core.domain.port.out.SuggestionQueue;
import dev.processplatform.assistance.core.domain.port.out.Suggestions;
import dev.processplatform.idempotency.IdempotencyKey;
import dev.processplatform.process.graph.domain.model.Graph;
import io.smallrye.mutiny.Uni;

/**
 * Aceita o pedido de uma sugestão: confere a permissão, a chave do espaço e o
 * gasto, lê o contexto com a permissão da pessoa, toma uma vaga dos pedidos
 * abertos dela e deixa a resposta para a fila.
 *
 * <p>
 * NOTE: a repetição com a mesma chave devolve a mesma sugestão e, enquanto ela
 * aguarda, chama a fila de novo. É assim que se recupera o pedido que foi
 * gravado e não chegou à fila.
 */
public final class RequestSuggestion {

  /**
   * O pedido de uma sugestão.
   *
   * @param editing
   *          o desenho em edição, com o que a pessoa ainda não salvou, ou nulo
   */
  public record Command(WorkspaceId workspace, IdempotencyKey key,
      String requestHash, SuggestionRequest request, Graph editing) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(key, "key");
      Objects.requireNonNull(requestHash, "requestHash");
      Objects.requireNonNull(request, "request");
    }
  }

  /**
   * De onde vem o que o modelo lê: o desenho, a tarefa, o cartão e as
   * atividades automáticas.
   */
  public record Materials(ProcessDrafts drafts, FillTasks tasks,
      FillCards cards, ActivityCatalog activities) {

    public Materials {
      Objects.requireNonNull(drafts, "drafts");
      Objects.requireNonNull(tasks, "tasks");
      Objects.requireNonNull(cards, "cards");
      Objects.requireNonNull(activities, "activities");
    }
  }

  /** O que o caso de uso guarda e de quem ele lê, além das permissões. */
  public record Ports(SettingsStore settings, Materials materials,
      Suggestions suggestions, Spending spending, SuggestionQueue queue,
      OpenRequestStore openRequests) {

    public Ports {
      Objects.requireNonNull(settings, "settings");
      Objects.requireNonNull(materials, "materials");
      Objects.requireNonNull(suggestions, "suggestions");
      Objects.requireNonNull(spending, "spending");
      Objects.requireNonNull(queue, "queue");
      Objects.requireNonNull(openRequests, "openRequests");
    }

    /** Sem leitores de tarefa e cartão, para quem não pede preenchimento. */
    public Ports(SettingsStore settings, ProcessDrafts drafts,
        Suggestions suggestions, Spending spending, SuggestionQueue queue,
        OpenRequestStore openRequests) {
      this(settings, new Materials(drafts,
          (workspace, taskId) -> Uni.createFrom()
              .failure(new UnsupportedOperationException("tasks")),
          (workspace, cardId) -> Uni.createFrom()
              .failure(new UnsupportedOperationException("cards")),
          workspace -> Uni.createFrom().item(List.of())),
          suggestions, spending, queue, openRequests);
    }
  }

  private final Grants grants;
  private final Ports ports;
  private final RequestLimits limits;
  private final Clock clock;
  private final ReserveRequestSlot reserveSlot;
  private final ReleaseRequestSlot releaseSlot;

  public RequestSuggestion(Grants grants, Ports ports, RequestLimits limits,
      Clock clock) {
    this.grants = Objects.requireNonNull(grants, "grants");
    this.ports = Objects.requireNonNull(ports, "ports");
    this.limits = Objects.requireNonNull(limits, "limits");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.reserveSlot = new ReserveRequestSlot(ports.openRequests(), clock);
    this.releaseSlot = new ReleaseRequestSlot(ports.openRequests(), clock);
  }

  public Uni<Suggestion> execute(Command command) {
    command.request().requireTextUpTo(limits.textLength());
    return grants.in(command.workspace())
        .invoke(granted -> command.request().intent().permissions().stream()
            .sorted().forEach(granted::require))
        .flatMap(granted -> ports.settings().of(command.workspace())
            .invoke(AssistanceSettings::requireEnabled)
            .flatMap(settings -> accept(command, granted, settings)));
  }

  private Uni<Suggestion> accept(Command command, WorkspaceGrants granted,
      AssistanceSettings settings) {
    PersonId person = granted.person();
    Suggestion.Origin origin = new Suggestion.Origin(
        SuggestionId.of(command.workspace(), person, command.key()),
        command.workspace(), person, command.requestHash());
    return ports.suggestions().find(command.workspace(), origin.id())
        .flatMap(found -> found == null
            ? create(command, origin, granted, settings)
            : repeat(found, command, settings));
  }

  private Uni<Suggestion> create(Command command, Suggestion.Origin origin,
      WorkspaceGrants granted, AssistanceSettings settings) {
    Instant now = clock.instant();
    return ports.spending().of(command.workspace(), now)
        .invoke(MonthlySpend::requireRoom)
        .flatMap(spend -> requested(command, origin, granted, now))
        .call(this::takeSlot)
        .flatMap(suggestion -> ports.suggestions().create(suggestion)
            .onFailure()
            .recoverWithUni(failure -> freeSlot(suggestion, failure))
            .flatMap(created -> created.booleanValue()
                ? enqueue(suggestion)
                : repeatConcurrent(command, origin, settings)));
  }

  private Uni<Suggestion> requested(Command command, Suggestion.Origin origin,
      WorkspaceGrants granted, Instant now) {
    if (command.request().intent() == SuggestionIntent.FILL_FIELD) {
      return requestedFill(command, origin, granted, now);
    }
    return designOf(command).flatMap(design -> activitiesFor(command)
        .map(activities -> Suggestion.requested(origin, command.request(),
            design, activities, limits, now)));
  }

  private Uni<List<CatalogActivity>> activitiesFor(Command command) {
    return command.request().intent().drawsTheLevel()
        ? answered(ports.materials().activities().in(command.workspace()))
        : Uni.createFrom().item(List.of());
  }

  /**
   * NOTE: a tarefa e o cartão são lidos com o token de quem pede, e o que a
   * pessoa não pode responder é recusado antes de tomar a vaga.
   */
  private Uni<Suggestion> requestedFill(Command command,
      Suggestion.Origin origin, WorkspaceGrants granted, Instant now) {
    FillTarget target = command.request().target().orElseThrow();
    return answered(
        ports.materials().tasks().read(command.workspace(), target.taskId()))
        .flatMap(task -> {
          FillTask.Field asked = task.requireFillable(granted.person(),
              target.fieldId(), now);
          return cardOf(command.workspace(), granted, task.cardId())
              .map(card -> Suggestion.requestedFill(origin, command.request(),
                  FillSources.of(task, asked, card), task.omittedFields(),
                  limits, now));
        });
  }

  /** O cartão é opcional: sem a leitura dele, a tarefa basta. */
  private Uni<Optional<FillCard>> cardOf(WorkspaceId workspace,
      WorkspaceGrants granted, String cardId) {
    if (!granted.holds(AssistancePermission.READ_BOARDS)) {
      return Uni.createFrom().item(Optional.<FillCard>empty());
    }
    return answered(ports.materials().cards().read(workspace, cardId))
        .map(Optional::of)
        .onFailure(RequestSuggestion::isHiddenFromThePerson)
        .recoverWithItem(Optional.empty());
  }

  private static boolean isHiddenFromThePerson(Throwable failure) {
    return failure instanceof AssistanceError error
        && (error.code() == AssistanceError.Code.NOT_FOUND
            || error.code() == AssistanceError.Code.FORBIDDEN);
  }

  private Uni<Void> takeSlot(Suggestion suggestion) {
    return reserveSlot.execute(new ReserveRequestSlot.Command(
        suggestion.workspace(), suggestion.person(), suggestion.id(),
        suggestion.deadline()));
  }

  private Uni<Boolean> freeSlot(Suggestion suggestion, Throwable failure) {
    return releaseSlot
        .execute(new ReleaseRequestSlot.Command(suggestion.workspace(),
            suggestion.person(), suggestion.id()))
        .onItem().transformToUni(
            freed -> Uni.createFrom().failure(failure));
  }

  /** Dois pedidos iguais chegaram juntos: vale o que gravou primeiro. */
  private Uni<Suggestion> repeatConcurrent(Command command,
      Suggestion.Origin origin, AssistanceSettings settings) {
    return ports.suggestions().find(command.workspace(), origin.id())
        .onItem().ifNull().failWith(AssistanceError::notFound)
        .flatMap(found -> repeat(found, command, settings));
  }

  private Uni<Suggestion> repeat(Suggestion found, Command command,
      AssistanceSettings settings) {
    found.requireSameRequest(command.requestHash());
    Suggestion seen = found.seenAt(clock.instant(), settings);
    return seen.isPending() ? enqueue(seen) : Uni.createFrom().item(seen);
  }

  private Uni<Suggestion> enqueue(Suggestion suggestion) {
    return ports.queue().send(suggestion.workspace(), suggestion.id())
        .onFailure().transform(AssistanceError::queueUnavailable)
        .replaceWith(suggestion);
  }

  // WHY: a resposta de erro de outro serviço não chega a quem pediu a ajuda.
  private static <T> Uni<T> answered(Uni<T> reading) {
    return reading
        .onFailure(failure -> !(failure instanceof AssistanceError))
        .transform(AssistanceError::contextUnavailable);
  }

  /**
   * O desenho sobre o qual a pessoa pediu.
   *
   * <p>
   * NOTE: o rascunho salvo é lido mesmo quando o pedido traz o desenho em
   * edição, porque é a leitura dele que confere o acesso ao processo e a
   * revisão.
   */
  private Uni<Graph> designOf(Command command) {
    SuggestionBase base = command.request().base();
    if (base.processId() == null) {
      Graph described = command.editing() == null
          ? Graph.empty()
          : command.editing();
      return Uni.createFrom().item(described);
    }
    return answered(
        ports.materials().drafts().read(command.workspace(), base.processId()))
        .invoke(draft -> draft.requireRevision(base.draftRevision()))
        .map(draft -> command.editing() == null
            ? draft.design()
            : command.editing());
  }
}
