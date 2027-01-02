package dev.processplatform.assistance.core.domain.model;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.assistance.core.AssistanceError;
import dev.processplatform.inference.domain.model.InferenceProvider;
import dev.processplatform.inference.domain.model.PastTurn;
import dev.processplatform.inference.domain.model.TurnRequest;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;

/**
 * Uma sugestão, do pedido ao desfecho: aguardando, pronta, falhou com o motivo
 * ou cancelada.
 *
 * <p>
 * INVARIANT: {@code material} só existe enquanto ela aguarda. O texto da
 * pessoa e o recorte do desenho saem no desfecho, qualquer que seja ele.
 *
 * <p>
 * NOTE: {@code leasedUntil} é até quando a última tentativa pertence a quem a
 * começou, e é nulo antes da primeira.
 */
public record Suggestion(SuggestionId id, WorkspaceId workspace,
    PersonId person, String requestHash, SuggestionIntent intent,
    SuggestionBase base, SuggestionSelection selection,
    SuggestionMaterial material, SuggestionStatus status,
    SuggestionFailure failure, UnknownData unknownData, Proposal proposal,
    int attempts,
    Instant leasedUntil, Instant requestedAt, Instant deadline,
    Instant expiresAt, SuggestionActivity activity) {

  public Suggestion {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(workspace, "workspace");
    Objects.requireNonNull(person, "person");
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(activity, "activity");
  }

  /** De quem é a sugestão e o pedido que a criou. */
  public record Origin(SuggestionId id, WorkspaceId workspace,
      PersonId person, String requestHash) {
  }

  /**
   * A sugestão nova, com só o recorte do desenho que a intenção pode mandar ao
   * modelo.
   *
   * @param process
   *          o desenho inteiro do processo: o que está em edição ou, sem ele, o
   *          rascunho salvo
   */
  public static Suggestion requested(Origin origin, SuggestionRequest request,
      Graph process, RequestLimits limits, Instant now) {
    return requested(origin, request, process, List.of(), limits, now);
  }

  /**
   * A sugestão nova, também com as atividades que uma tarefa automatizada pode
   * executar.
   */
  public static Suggestion requested(Origin origin, SuggestionRequest request,
      Graph process, List<CatalogActivity> activities, RequestLimits limits,
      Instant now) {
    Graph level = OpenLevel.of(process, request.base().levelPath());
    OpenLevel.requireSelected(level, request.selection());
    OpenLevel.requireReadableRule(level, request.intent(),
        request.selection());
    SuggestionMaterial material = new SuggestionMaterial(request.text(),
        request.answers(),
        SharedDesign.of(request.intent(), request.selection(), level),
        activities);
    Map<String, Object> input = ModelInput.of(request.intent(),
        request.selection(), material);
    if (ModelInput.lengthOf(input) > limits.contextLength()) {
      throw AssistanceError.contextTooLarge();
    }
    return pendingOf(origin, request, material, limits, now);
  }

  /**
   * A sugestão nova de um campo de tarefa, com as fontes lidas na hora do
   * pedido no lugar do desenho.
   */
  public static Suggestion requestedFill(Origin origin,
      SuggestionRequest request, List<FillSource> sources,
      RequestLimits limits, Instant now) {
    return requestedFill(origin, request, sources, 0, limits, now);
  }

  /**
   * @param omittedByOwner
   *          quantos dados o dono já deixou de mandar
   */
  public static Suggestion requestedFill(Origin origin,
      SuggestionRequest request, List<FillSource> sources, int omittedByOwner,
      RequestLimits limits, Instant now) {
    List<FillSource> fitting = fitting(request, sources,
        limits.contextLength());
    int omitted = omittedByOwner + sources.size() - fitting.size();
    return pendingOf(origin, request,
        fillMaterial(request, fitting, omitted), limits, now);
  }

  private static List<FillSource> fitting(SuggestionRequest request,
      List<FillSource> sources, int contextLength) {
    requireFits(request, List.of(), contextLength);
    List<FillSource> fitting = new ArrayList<>();
    for (FillSource source : sources.stream()
        .sorted(Comparator.comparing(FillSource::kind)).toList()) {
      fitting.add(source);
      if (lengthWith(request, fitting) > contextLength) {
        fitting.removeLast();
      }
    }
    return fitting;
  }

  private static void requireFits(SuggestionRequest request,
      List<FillSource> sources, int contextLength) {
    if (lengthWith(request, sources) > contextLength) {
      throw AssistanceError.contextTooLarge();
    }
  }

  private static int lengthWith(SuggestionRequest request,
      List<FillSource> sources) {
    return ModelInput.lengthOf(ModelInput.of(request.intent(),
        request.selection(), fillMaterial(request, sources, 0)));
  }

  private static SuggestionMaterial fillMaterial(SuggestionRequest request,
      List<FillSource> sources, int omitted) {
    return new SuggestionMaterial(request.text(), request.answers(),
        Graph.empty(), sources, request.target(), omitted);
  }

  private static Suggestion pendingOf(Origin origin, SuggestionRequest request,
      SuggestionMaterial material, RequestLimits limits, Instant now) {
    return new Suggestion(origin.id(), origin.workspace(), origin.person(),
        origin.requestHash(), request.intent(), request.base(),
        request.selection(), material, SuggestionStatus.PENDING, null, null,
        null, 0, null, now, now.plus(limits.timeout()),
        now.plus(limits.validity()), SuggestionActivity.queued());
  }

  /** Recusa a mesma chave com outro pedido. */
  public void requireSameRequest(String hash) {
    if (!requestHash.equals(hash)) {
      throw AssistanceError.idempotencyKeyReused();
    }
  }

  /**
   * Quem pediu vê a sugestão enquanto tem a permissão da intenção. Outra pessoa
   * precisa também de {@code suggestions:read}, e sem o que precisa é como se a
   * sugestão não existisse. A de preenchimento de campo só o autor lê.
   */
  public void requireReadableBy(WorkspaceGrants granted) {
    if (belongsTo(granted.person())) {
      intent.permissionsToRead().stream().sorted()
          .forEach(granted::require);
      return;
    }
    if (!isReadableByAnother(granted)) {
      throw AssistanceError.notFound();
    }
  }

  /** O mesmo critério de {@link #requireReadableBy}, para filtrar uma lista. */
  public boolean isReadableBy(WorkspaceGrants granted) {
    return belongsTo(granted.person())
        ? intent.permissionsToRead().stream().allMatch(granted::holds)
        : isReadableByAnother(granted);
  }

  /**
   * Quem pediu cancela sempre, porque cancelar apaga o texto da pessoa. Outra
   * pessoa precisa poder lê-la e ter {@code suggestions:manage}, e sem isso é
   * como se a sugestão não existisse.
   */
  public void requireCancellableBy(WorkspaceGrants granted) {
    if (belongsTo(granted.person())) {
      return;
    }
    if (!isReadableByAnother(granted)
        || !granted.holds(AssistancePermission.MANAGE_SUGGESTIONS)) {
      throw AssistanceError.notFound();
    }
  }

  /**
   * O que a pessoa precisa ter ainda para a resposta ser gerada: o que a
   * intenção exige e a leitura do quadro, quando o cartão é uma das fontes.
   */
  public Set<AssistancePermission> permissionsToAnswer() {
    Set<AssistancePermission> needed = new HashSet<>(intent.permissions());
    if (material.sources().stream()
        .anyMatch(source -> source.kind() == FillSource.Kind.CARD)) {
      needed.add(AssistancePermission.READ_BOARDS);
    }
    return Set.copyOf(needed);
  }

  public boolean belongsTo(PersonId someone) {
    return person.equals(someone);
  }

  private boolean isReadableByAnother(WorkspaceGrants granted) {
    return !intent.isReadableByAuthorOnly()
        && granted.holds(AssistancePermission.READ_SUGGESTIONS)
        && granted.holds(intent.permission());
  }

  public boolean isPending() {
    return status == SuggestionStatus.PENDING;
  }

  /** Ainda aguarda, e o prazo dela não passou. */
  public boolean isAwaitedAt(Instant now) {
    return isPending() && now.isBefore(deadline);
  }

  /**
   * Uma tentativa em andamento ainda é de quem a começou.
   *
   * <p>
   * WHY: a fila pode entregar a mesma mensagem duas vezes, e a segunda entrega
   * não pode encerrar a sugestão que a primeira está respondendo.
   */
  public boolean isHeldAt(Instant now) {
    return isPending() && leasedUntil != null && now.isBefore(leasedUntil);
  }

  /**
   * O pedido da primeira volta, sem ferramentas nem histórico, com o prazo da
   * chamada ou com o que resta da sugestão, o que for menor.
   */
  public TurnRequest turnRequest(InferenceProvider provider,
      AnswerLimits limits, Instant now) {
    return turnRequest(provider, limits, now, List.of(), null, List.of());
  }

  /**
   * O pedido que continua do que já há: as partes aceitas, o motivo da recusa do
   * conjunto e as trocas anteriores, todos como dado.
   */
  public TurnRequest turnRequest(InferenceProvider provider,
      AnswerLimits limits, Instant now, List<SuggestionPart> received,
      SuggestionFailure refusal, List<PastTurn> history) {
    Duration timeLeft = Duration.between(now, deadline);
    Duration timeout = timeLeft.compareTo(limits.callTimeout()) < 0
        ? timeLeft
        : limits.callTimeout();
    Map<String, Object> input = ModelInput.sketch(intent, selection, material);
    if (!received.isEmpty()) {
      input.put(ContractFields.PARTS, PartValues.of(received));
    }
    if (refusal != null) {
      input.put(ContractFields.REFUSAL, refusal.value());
    }
    return new TurnRequest(provider, ModelInstructions.of(intent), input,
        List.of(), history, limits.outputTokens(), timeout);
  }

  /** Confere a resposta do modelo contra o pedido e o desenho. */
  public ProposalVerdict review(Map<String, Object> output) {
    return completed(conferring(null).of(output), false);
  }

  private ProposalReview conferring(ExpressionEngine dialect) {
    return new ProposalReview(intent, selection, material.design(), dialect,
        material.activities());
  }

  /** Confere o conjunto das partes como uma resposta inteira. */
  public ProposalVerdict reviewParts(List<SuggestionPart> parts) {
    return reviewParts(parts, null);
  }

  /** Confere as partes também contra a linguagem de expressão. */
  public ProposalVerdict reviewParts(List<SuggestionPart> parts,
      ExpressionEngine dialect) {
    SuggestedParts suggested = new SuggestedParts(parts);
    ProposalVerdict verdict = conferring(dialect).ofAcceptedParts()
        .of(suggested.assembled());
    return completed(verdict, suggested.quotesSomething());
  }

  private ProposalVerdict completed(ProposalVerdict verdict, boolean quoted) {
    if (verdict.refusal() != null || intent != SuggestionIntent.FILL_FIELD) {
      return verdict;
    }
    Proposal proposal = verdict.proposal();
    return fillRefusalOf(proposal, quoted)
        .map(ProposalVerdict::refused)
        .orElseGet(() -> ProposalVerdict
            .accepted(proposal.limitedBy(material.omitted())));
  }

  private Optional<SuggestionFailure> fillRefusalOf(Proposal proposal,
      boolean quoted) {
    return FillReview.refusalOf(proposal.explanation(),
        material.target().orElseThrow(), quoted);
  }

  /** O motivo para não aceitar mais uma parte, quando há um. */
  public Optional<SuggestionFailure> refusalOf(SuggestionPart candidate,
      List<SuggestionPart> received) {
    return Optional
        .ofNullable(examined(candidate, received, null).refusal());
  }

  /**
   * A parte conferida com as que já chegaram e contra a linguagem de expressão,
   * com o número que ela ganha e os valores já lidos.
   */
  public PartVerdict examined(SuggestionPart candidate,
      List<SuggestionPart> received, ExpressionEngine dialect) {
    SuggestedParts before = new SuggestedParts(received);
    Optional<SuggestionFailure> malformed = before.refusalOf(candidate,
        material);
    if (malformed.isPresent()) {
      return PartVerdict.refused(malformed.get());
    }
    SuggestedParts parts = before.with(candidate);
    ProposalVerdict verdict = conferring(dialect).reading(candidate)
        .ofUnfinished(parts.assembled());
    if (!verdict.isAccepted()) {
      return PartVerdict.refused(verdict.refusal());
    }
    return fillRefusalSoFar(parts).map(PartVerdict::refused)
        .orElseGet(() -> PartVerdict
            .accepted(parts.newestIn(verdict.proposal())));
  }

  private Optional<SuggestionFailure> fillRefusalSoFar(SuggestedParts parts) {
    return intent == SuggestionIntent.FILL_FIELD
        ? fillRefusalOf(parts.assembled(), parts.quotesSomething())
        : Optional.empty();
  }

  /** Mais uma tentativa, que é de quem a começou até {@code leaseEnd}. */
  public Suggestion attempted(Instant leaseEnd) {
    return new Suggestion(id, workspace, person, requestHash, intent, base,
        selection, material, status, failure, unknownData, proposal,
        attempts + 1,
        leaseEnd, requestedAt, deadline, expiresAt, activity.started());
  }

  public Suggestion ready(Proposal accepted) {
    return ended(SuggestionStatus.READY, null, null, accepted);
  }

  public Suggestion failed(SuggestionFailure reason) {
    return failed(reason, null);
  }

  /** A falha com o dado que a proposta citou e não existe, quando há um. */
  public Suggestion failed(SuggestionFailure reason, UnknownData cited) {
    return ended(SuggestionStatus.FAILED, reason, cited, null);
  }

  public Suggestion cancelled() {
    return ended(SuggestionStatus.CANCELLED, null, null, null);
  }

  /**
   * A sugestão como a pessoa a vê agora: a que aguarda além do prazo falhou, e
   * a que passou da validade expirou.
   *
   * <p>
   * WHY: nada depende da exclusão pela tabela para isso, porque ela atrasa.
   */
  public Suggestion seenAt(Instant now, AssistanceSettings settings) {
    boolean stillValid = now.isBefore(expiresAt)
        && settings.covers(requestedAt);
    if (status == SuggestionStatus.CANCELLED || (stillValid
        && !isPending())) {
      return this;
    }
    if (!stillValid) {
      return ended(SuggestionStatus.EXPIRED, null, null, null);
    }
    return isAwaitedAt(now) ? this : failed(SuggestionFailure.TIMED_OUT);
  }

  private Suggestion ended(SuggestionStatus newStatus,
      SuggestionFailure reason, UnknownData cited, Proposal accepted) {
    return new Suggestion(id, workspace, person, requestHash, intent, base,
        selection, null, newStatus, reason, cited, accepted, attempts,
        leasedUntil,
        requestedAt, deadline, expiresAt, activity);
  }
}
