package dev.processplatform.assistance.core.domain.model;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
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
    SuggestionFailure failure, Proposal proposal, int attempts,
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
    Graph level = OpenLevel.of(process, request.base().levelPath());
    OpenLevel.requireSelected(level, request.selection());
    OpenLevel.requireReadableRule(level, request.intent(),
        request.selection());
    SuggestionMaterial material = new SuggestionMaterial(request.text(),
        request.answers(),
        SharedDesign.of(request.intent(), request.selection(), level));
    Map<String, Object> input = ModelInput.of(request.intent(),
        request.selection(), material);
    if (ModelInput.lengthOf(input) > limits.contextLength()) {
      throw AssistanceError.contextTooLarge();
    }
    return new Suggestion(origin.id(), origin.workspace(), origin.person(),
        origin.requestHash(), request.intent(), request.base(),
        request.selection(), material, SuggestionStatus.PENDING, null, null,
        0, null, now, now.plus(limits.timeout()),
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
   * sugestão não existisse.
   */
  public void requireReadableBy(WorkspaceGrants granted) {
    if (belongsTo(granted.person())) {
      granted.require(intent.permission());
      return;
    }
    if (!isVisibleToAnother(granted)) {
      throw AssistanceError.notFound();
    }
  }

  /** O mesmo critério de {@link #requireReadableBy}, para filtrar uma lista. */
  public boolean isReadableBy(WorkspaceGrants granted) {
    return belongsTo(granted.person())
        ? granted.holds(intent.permission())
        : isVisibleToAnother(granted);
  }

  /**
   * Quem pediu cancela sempre, porque cancelar apaga o texto da pessoa. Outra
   * pessoa precisa vê-la e ter {@code suggestions:manage}, e sem isso é como se
   * a sugestão não existisse.
   */
  public void requireCancellableBy(WorkspaceGrants granted) {
    if (belongsTo(granted.person())) {
      return;
    }
    if (!isVisibleToAnother(granted)
        || !granted.holds(AssistancePermission.MANAGE_SUGGESTIONS)) {
      throw AssistanceError.notFound();
    }
  }

  public boolean belongsTo(PersonId someone) {
    return person.equals(someone);
  }

  private boolean isVisibleToAnother(WorkspaceGrants granted) {
    return granted.holds(AssistancePermission.READ_SUGGESTIONS)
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
    return new ProposalReview(intent, selection, material.design())
        .of(output);
  }

  /** Confere o conjunto das partes como uma resposta inteira. */
  public ProposalVerdict reviewParts(List<SuggestionPart> parts) {
    return reviewParts(parts, null);
  }

  /** Confere as partes também contra a linguagem de expressão. */
  public ProposalVerdict reviewParts(List<SuggestionPart> parts,
      ExpressionEngine dialect) {
    return new ProposalReview(intent, selection, material.design(), dialect)
        .of(new SuggestedParts(parts).assembled());
  }

  /** O motivo para não aceitar mais uma parte, quando há um. */
  public Optional<SuggestionFailure> refusalOf(SuggestionPart candidate,
      List<SuggestionPart> received) {
    return refusalOf(candidate, received, null);
  }

  /** O motivo, conferido também contra a linguagem de expressão. */
  public Optional<SuggestionFailure> refusalOf(SuggestionPart candidate,
      List<SuggestionPart> received, ExpressionEngine dialect) {
    SuggestedParts parts = new SuggestedParts(received);
    return parts.refusalOf(candidate, material)
        .or(() -> new ProposalReview(intent, selection, material.design(),
            dialect).refusalSoFar(parts.with(candidate).assembled()));
  }

  /** A parte com o número que ela ganha depois das recebidas. */
  public static SuggestionPart next(SuggestionPart candidate,
      List<SuggestionPart> received) {
    return candidate.numbered(new SuggestedParts(received).nextSeq());
  }

  /** Mais uma tentativa, que é de quem a começou até {@code leaseEnd}. */
  public Suggestion attempted(Instant leaseEnd) {
    return new Suggestion(id, workspace, person, requestHash, intent, base,
        selection, material, status, failure, proposal, attempts + 1,
        leaseEnd, requestedAt, deadline, expiresAt, activity.started());
  }

  public Suggestion ready(Proposal accepted) {
    return ended(SuggestionStatus.READY, null, accepted);
  }

  public Suggestion failed(SuggestionFailure reason) {
    return ended(SuggestionStatus.FAILED, reason, null);
  }

  public Suggestion cancelled() {
    return ended(SuggestionStatus.CANCELLED, null, null);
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
      return ended(SuggestionStatus.EXPIRED, null, null);
    }
    return isAwaitedAt(now) ? this : failed(SuggestionFailure.TIMED_OUT);
  }

  private Suggestion ended(SuggestionStatus newStatus,
      SuggestionFailure reason, Proposal accepted) {
    return new Suggestion(id, workspace, person, requestHash, intent, base,
        selection, null, newStatus, reason, accepted, attempts, leasedUntil,
        requestedAt, deadline, expiresAt, activity);
  }
}
