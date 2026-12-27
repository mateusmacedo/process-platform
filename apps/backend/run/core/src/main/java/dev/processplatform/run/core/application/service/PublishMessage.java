package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.EventDefinition;
import dev.processplatform.process.graph.domain.model.MessageArrival;
import dev.processplatform.process.graph.domain.model.MessageCorrelation;
import dev.processplatform.process.graph.domain.model.MessageCorrelation.Candidate;
import dev.processplatform.process.graph.domain.model.MessageCorrelation.Choice;
import dev.processplatform.process.graph.domain.model.MessageCorrelation.Recipients;
import dev.processplatform.process.graph.domain.model.MessageRetention;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.run.core.application.service.MessageAnswers.Call;
import dev.processplatform.run.core.domain.model.AddressedMessage;
import dev.processplatform.run.core.domain.model.CausalChain;
import dev.processplatform.run.core.domain.model.MessageDestination;
import dev.processplatform.run.core.domain.model.MessageResult;
import dev.processplatform.run.core.domain.model.MessageStart;
import dev.processplatform.run.core.domain.model.MessageTarget;
import dev.processplatform.run.core.domain.model.MessageVerdict.Rejected.Reason;
import dev.processplatform.run.core.domain.model.RecordedStart;
import dev.processplatform.run.core.domain.model.RetainedMessage;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.StartFiring;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.MessageDelivery;
import dev.processplatform.run.core.domain.port.out.MessageDestinations;
import dev.processplatform.run.core.domain.port.out.MessageWaits;
import dev.processplatform.run.core.domain.port.out.RetainedMessages;
import io.smallrye.mutiny.Uni;

/**
 * Entrega pelo nome e pelas chaves de correlação a mensagem que outra execução
 * enviou ({@code run.message-sent.v1}) ou que um sistema de fora publicou
 * ({@code run.message-publication-requested.v1}): às esperas do workspace que
 * {@link MessageCorrelation} escolhe (ADR 0057), que são todas as que casam
 * pelos dados do processo delas e, entre as demais, uma no máximo; sem nenhuma,
 * ao Início inscrito no nome, que abre uma execução com ela. A que ninguém
 * recebe fica guardada pelo prazo dela, para a espera que abrir depois
 * ({@link DeliverRetainedMessages}).
 *
 * <p>
 * NOTE: as esperas da execução que enviou ficam de fora, porque a mensagem do
 * BPMN é uma comunicação entre participantes.
 *
 * <p>
 * WHY: a mensagem é guardada antes de as esperas serem lidas de novo, e a
 * espera que abre grava a inscrição antes de ler as guardadas; assim, quando as
 * duas coisas acontecem juntas, ao menos um dos lados vê o outro. Se os dois
 * se veem, o destino gravado primeiro vale, e a execução reconhece a repetida.
 *
 * <p>
 * WHY: a falha ao chamar uma espera só derruba a entrega depois de as outras
 * responderem e de as respostas ficarem gravadas; a mensagem volta à fila e vai
 * só a quem falta, sem uma espera com defeito segurar as demais.
 *
 * <p>
 * WHY: duas mensagens com a mesma chave podem achar o Início juntas. A primeira
 * a gravar reserva a chave e abre a execução; a outra não abre uma segunda e
 * fica guardada para a espera que essa execução ainda vai abrir. A de um
 * remetente que não declara prazo não se guarda, como a que chega sem espera.
 */
public final class PublishMessage {

  /**
   * NOTE: {@code retention} é o prazo que o processo de quem enviou declara; na
   * publicada de fora ({@code source} vazia), não há declaração de quem envia,
   * e ela é guardada pelo teto.
   */
  public record Command(WorkspaceId workspace, Optional<RunId> source,
      String messageName, Map<String, Object> values, String messageId,
      String deliveryId, Optional<String> retention, CausalChain chain,
      String correlationId) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(source, "source");
      Objects.requireNonNull(messageName, "messageName");
      Objects.requireNonNull(values, "values");
      Objects.requireNonNull(messageId, "messageId");
      Objects.requireNonNull(deliveryId, "deliveryId");
      Objects.requireNonNull(retention, "retention");
      Objects.requireNonNull(chain, "chain");
      Objects.requireNonNull(correlationId, "correlationId");
    }

    private EventStarts.Event event() {
      return new EventStarts.Event(workspace, EventDefinition.Type.MESSAGE,
          messageName, messageId, values, source.isPresent(), chain,
          correlationId);
    }

    private AddressedMessage to(MessageTarget target) {
      return new AddressedMessage(messageId, deliveryId,
          target.activation().value(), messageName, values);
    }

    /** A mensagem guardada desde {@code now}, vazia na que não se guarda. */
    private Optional<RetainedMessage> heldFrom(Instant now) {
      Optional<Instant> expiry = source.isEmpty()
          ? Optional.of(now.plus(MessageRetention.MAX))
          : MessageRetention.expiresAt(now, retention.orElse(null));
      return expiry.map(until -> new RetainedMessage(workspace, messageName,
          messageId, deliveryId, source, values, now, until));
    }
  }

  /**
   * No que deu a mensagem: o resultado, quantas esperas havia pelo nome,
   * quantas a receberam, contadas as de uma entrega anterior que parou no meio,
   * quais foram ({@code targets}; sem nenhuma, as escolhidas que não a
   * receberam), até quando ela fica guardada, a escolha, que explica com nomes
   * e falta na que voltou da fila, e o Início que ela fez ocorrer.
   */
  public record Outcome(MessageResult result, int waits, int received,
      List<MessageTarget> targets, Optional<Instant> retainedUntil,
      Optional<Recipients<MessageTarget>> recipients,
      Optional<MessageStart> start) {

    public Outcome {
      Objects.requireNonNull(result, "result");
      targets = List.copyOf(targets);
      Objects.requireNonNull(retainedUntil, "retainedUntil");
      Objects.requireNonNull(recipients, "recipients");
      Objects.requireNonNull(start, "start");
    }

    /** A mensagem que não chegou a nenhum Início. */
    public Outcome(MessageResult result, int waits, int received,
        List<MessageTarget> targets, Optional<Instant> retainedUntil,
        Optional<Recipients<MessageTarget>> recipients) {
      this(result, waits, received, targets, retainedUntil, recipients,
          Optional.empty());
    }

    private static Outcome repeated(RecordedStart earlier) {
      return new Outcome(MessageResult.REPEATED, 0, 0, List.of(),
          Optional.empty(), Optional.empty(),
          Optional.of(MessageStart.before(earlier)));
    }

    /** O destino da mensagem, quando ele é um só. */
    public Optional<MessageTarget> target() {
      return targets.size() == 1
          ? Optional.of(targets.getFirst())
          : Optional.empty();
    }

    /** A escolha entre as esperas que têm o mesmo valor das chaves. */
    public Optional<Choice<MessageTarget>> choice() {
      return recipients.map(Recipients::byKey);
    }

    private Outcome retained(Instant until) {
      return new Outcome(MessageResult.RETAINED, waits, 0, List.of(),
          Optional.of(until), recipients, start);
    }
  }

  /**
   * Uma tentativa de entrega; {@code unclaimed} diz que a mensagem segue sem
   * dono, e por isso pode ser guardada.
   */
  private record Attempt(Outcome outcome, boolean unclaimed) {
  }

  /** As esperas de um instante: quantas são e quem recebe entre elas. */
  private record Look(int waits, Recipients<MessageTarget> recipients) {

    private Attempt withoutTaker() {
      MessageResult result = MessageResult.of(recipients.result());
      return new Attempt(
          new Outcome(result, waits, 0, List.of(), Optional.empty(),
              Optional.of(recipients)),
          result == MessageResult.NOT_WAITING);
    }

    /** A escolha abre espaço para um Início receber a mensagem. */
    private boolean admitsStart() {
      return MessageArrival.of(recipients, true)
          .destination() == MessageArrival.Destination.STARTED;
    }

    /**
     * No que deu a mensagem que um Início recebeu. NOTE: a recusada segue como
     * se o Início não estivesse ativo, e a que outra execução já tem pela chave
     * espera por ela, mesmo que a correlação tenha dito outra coisa.
     */
    private Attempt with(StartFiring firing) {
      return switch (firing.result()) {
        case FIRED -> new Attempt(of(MessageResult.STARTED, firing), false);
        case REPEATED -> new Attempt(of(MessageResult.REPEATED, firing), false);
        case HELD -> new Attempt(of(MessageResult.NOT_WAITING, firing), true);
        case REFUSED -> {
          Attempt missed = withoutTaker();
          yield new Attempt(of(missed.outcome().result(), firing),
              missed.unclaimed());
        }
      };
    }

    private Outcome of(MessageResult result, StartFiring firing) {
      return new Outcome(result, waits, 0, List.of(), Optional.empty(),
          Optional.of(recipients), Optional.of(MessageStart.now(firing)));
    }
  }

  /**
   * A entrega às esperas que faltam a um destino.
   *
   * <p>
   * NOTE: {@code look} falta na mensagem que voltou da fila, que vai às mesmas
   * esperas sem uma escolha nova.
   */
  private record Handover(MessageDestination destination, Optional<Look> look) {

    private int waits() {
      return look.map(Look::waits).orElseGet(() -> destination.pending().size()
          + destination.received().size());
    }

    /**
     * Quem deixa de ficar com a mensagem ao recusá-la: todas, quando outra a
     * recebeu; sem nenhuma, as que a soltam para outra entrega.
     */
    private List<MessageTarget> refused(MessageAnswers answers) {
      boolean reached = !destination.received().isEmpty()
          || !answers.accepted().isEmpty();
      if (reached) {
        return answers.refusedExceptFor(Set.of());
      }
      return answers.refusedExceptFor(look.isPresent()
          ? HOLDING
          : HOLDING_AGAIN);
    }

    private Attempt settled(MessageAnswers answers) {
      MessageDestination after = destination.answered(answers.accepted(),
          refused(answers));
      int received = after.received().size();
      return new Attempt(new Outcome(resultOf(answers), waits(), received,
          received == 0 ? destination.pending() : after.received(),
          Optional.empty(), look.map(Look::recipients)), after.isFree());
    }

    private MessageResult resultOf(MessageAnswers answers) {
      MessageResult result = answers.result();
      return result.received() || destination.received().isEmpty()
          ? result
          : MessageResult.DELIVERED;
    }

    private Attempt repeated() {
      return new Attempt(
          new Outcome(MessageResult.REPEATED, waits(), 0,
              destination.received(), Optional.empty(), Optional.empty()),
          false);
    }
  }

  /** Quantas esperas são chamadas ao mesmo tempo. */
  private static final int CONCURRENCY = 8;

  /** NOTE: a mensagem sem uma chave declarada falharia em toda espera. */
  private static final Set<Reason> HOLDING = Set.of(Reason.KEY_NOT_EXTRACTED);

  /**
   * NOTE: na mensagem que voltou da fila, a execução encerrada não diz se já a
   * tinha aplicado; por isso ela não é liberada para outra.
   */
  private static final Set<Reason> HOLDING_AGAIN = Set
      .of(Reason.KEY_NOT_EXTRACTED, Reason.RUN_CLOSED);

  private final MessageWaits waits;
  private final MessageDestinations destinations;
  private final MessageDelivery delivery;
  private final RetainedMessages retained;
  private final EventStarts starts;
  private final ExpressionEngine expressions;
  private final Clock clock;

  public PublishMessage(MessageWaits waits, MessageDestinations destinations,
      MessageDelivery delivery, RetainedMessages retained, EventStarts starts,
      ExpressionEngine expressions, Clock clock) {
    this.waits = Objects.requireNonNull(waits, "waits");
    this.destinations = Objects.requireNonNull(destinations, "destinations");
    this.delivery = Objects.requireNonNull(delivery, "delivery");
    this.retained = Objects.requireNonNull(retained, "retained");
    this.starts = Objects.requireNonNull(starts, "starts");
    this.expressions = Objects.requireNonNull(expressions, "expressions");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<Outcome> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return destinations.of(command.workspace(), command.messageId())
        .flatMap(settled -> settled.isPresent()
            ? handOver(new Handover(settled.get(), Optional.empty()), command)
            : chooseOnce(command))
        .flatMap(attempt -> attempt.unclaimed()
            ? retain(attempt.outcome(), command)
            : Uni.createFrom().item(attempt.outcome()));
  }

  /**
   * WHY: a mensagem que já abriu uma execução não procura espera de novo: a
   * própria execução que ela abriu pode esperar outra do mesmo nome.
   */
  private Uni<Attempt> chooseOnce(Command command) {
    return starts.firedBefore(command.workspace(), command.messageId())
        .flatMap(earlier -> earlier.isEmpty()
            ? choose(command)
            : forget(command).replaceWith(new Attempt(
                Outcome.repeated(earlier.getFirst()), false)));
  }

  /**
   * Entrega às esperas que a correlação escolhe entre todas as inscritas no
   * nome agora ou, sem nenhuma, ao Início dele, ou diz por que ninguém recebe.
   */
  private Uni<Attempt> choose(Command command) {
    return waits.awaiting(command.workspace(), command.messageName())
        .map(found -> outside(command.source(), found))
        .map(found -> new Look(found.size(), MessageCorrelation
            .recipients(command.values(), found, expressions)))
        .flatMap(look -> look.recipients().all().isEmpty()
            ? start(look, command)
            : settle(look, command));
  }

  private Uni<Attempt> start(Look look, Command command) {
    if (!look.admitsStart()) {
      return Uni.createFrom().item(look.withoutTaker());
    }
    return starts.fireOne(command.event())
        .flatMap(firing -> firing.isPresent()
            ? taken(look.with(firing.get()), command)
            : Uni.createFrom().item(look.withoutTaker()));
  }

  /** NOTE: a que segue sem dono continua guardada, se já estava. */
  private Uni<Attempt> taken(Attempt attempt, Command command) {
    return attempt.unclaimed()
        ? Uni.createFrom().item(attempt)
        : forget(command).replaceWith(attempt);
  }

  private static List<Candidate<MessageTarget>> outside(
      Optional<RunId> source, List<Candidate<MessageTarget>> found) {
    return found.stream().filter(
        wait -> !source.equals(Optional.of(wait.target().run()))).toList();
  }

  /** NOTE: vale a escolha gravada antes, se outra entrega chegou primeiro. */
  private Uni<Attempt> settle(Look look, Command command) {
    return destinations
        .settle(command.workspace(), command.messageId(),
            look.recipients().all())
        .flatMap(settled -> handOver(new Handover(settled, Optional.of(look)),
            command));
  }

  /**
   * Entrega às esperas que faltam e grava o que elas responderam; a que recusa,
   * porque fechou ou porque uma chave dela mudou nesse meio tempo, não desfaz
   * as que receberam, e só sem nenhuma a mensagem fica sem dono.
   */
  private Uni<Attempt> handOver(Handover handover, Command command) {
    MessageDestination destination = handover.destination();
    if (destination.isComplete()) {
      return Uni.createFrom().item(handover.repeated());
    }
    List<Uni<Call>> calls = destination.pending().stream()
        .map(target -> call(target, command)).toList();
    return Uni.join().all(calls).usingConcurrencyOf(CONCURRENCY).andFailFast()
        .map(MessageAnswers::of)
        .call(answers -> register(handover, answers, command))
        .flatMap(answers -> answers.failures().isEmpty()
            ? Uni.createFrom().item(handover.settled(answers))
            : Uni.createFrom().failure(answers.failures().getFirst()));
  }

  private Uni<Call> call(MessageTarget target, Command command) {
    return delivery.deliver(target.run(), command.to(target))
        .map(verdict -> Call.answered(target, verdict)).onFailure()
        .recoverWithItem(Call::failed);
  }

  /**
   * NOTE: a guardada sai antes de o destino ficar completo, para a mensagem que
   * volta da fila no meio disso ainda passar por aqui.
   */
  private Uni<Void> register(Handover handover, MessageAnswers answers,
      Command command) {
    List<MessageTarget> accepted = answers.accepted();
    List<MessageTarget> refused = handover.refused(answers);
    if (accepted.isEmpty() && refused.isEmpty()) {
      return Uni.createFrom().voidItem();
    }
    Uni<Void> forgotten = accepted.isEmpty()
        ? Uni.createFrom().voidItem()
        : forget(command);
    return forgotten.flatMap(done -> destinations.answered(command.workspace(),
        command.messageId(), accepted, refused));
  }

  /** A entregue deixa de estar guardada, se uma entrega anterior a guardou. */
  private Uni<Void> forget(Command command) {
    return command.heldFrom(clock.instant()).isPresent()
        ? retained.remove(command.workspace(), command.messageName(),
            command.messageId()).replaceWithVoid()
        : Uni.createFrom().voidItem();
  }

  /**
   * Guarda a mensagem que ninguém recebeu, quando ela tem prazo, e olha as
   * esperas mais uma vez, para a que abriu antes de ela estar guardada.
   */
  private Uni<Outcome> retain(Outcome missed, Command command) {
    return command.heldFrom(clock.instant())
        .map(message -> retained.hold(message)
            .flatMap(held -> choose(command).map(Attempt::outcome)
                .map(again -> again.result().received()
                    ? again
                    : missed.retained(held.expiresAt()))))
        .orElseGet(() -> Uni.createFrom().item(missed));
  }
}
