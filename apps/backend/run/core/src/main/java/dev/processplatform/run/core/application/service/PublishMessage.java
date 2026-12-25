package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import dev.processplatform.process.graph.domain.model.MessageCorrelation;
import dev.processplatform.process.graph.domain.model.MessageCorrelation.Candidate;
import dev.processplatform.process.graph.domain.model.MessageCorrelation.Choice;
import dev.processplatform.process.graph.domain.model.MessageRetention;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.run.core.domain.model.AddressedMessage;
import dev.processplatform.run.core.domain.model.MessageResult;
import dev.processplatform.run.core.domain.model.MessageTarget;
import dev.processplatform.run.core.domain.model.MessageVerdict;
import dev.processplatform.run.core.domain.model.MessageVerdict.Rejected;
import dev.processplatform.run.core.domain.model.RetainedMessage;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.MessageDelivery;
import dev.processplatform.run.core.domain.port.out.MessageDestinations;
import dev.processplatform.run.core.domain.port.out.MessageWaits;
import dev.processplatform.run.core.domain.port.out.RetainedMessages;
import io.smallrye.mutiny.Uni;

/**
 * Entrega pelo nome e pelas chaves de correlação a mensagem que outra execução
 * enviou ({@code run.message-sent.v1}) ou que um sistema de fora publicou
 * ({@code run.message-publication-requested.v1}): a uma espera só no
 * workspace, a que {@link MessageCorrelation} escolhe (ADR 0057). A que ninguém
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
 */
public final class PublishMessage {

  /**
   * NOTE: {@code retention} é o prazo que o processo de quem enviou declara; na
   * publicada de fora ({@code source} vazia), não há declaração de quem envia,
   * e ela é guardada pelo teto.
   */
  public record Command(WorkspaceId workspace, Optional<RunId> source,
      String messageName, Map<String, Object> values, String messageId,
      String deliveryId, Optional<String> retention) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(source, "source");
      Objects.requireNonNull(messageName, "messageName");
      Objects.requireNonNull(values, "values");
      Objects.requireNonNull(messageId, "messageId");
      Objects.requireNonNull(deliveryId, "deliveryId");
      Objects.requireNonNull(retention, "retention");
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
   * No que deu a mensagem: o resultado, quantas esperas havia pelo nome, a que
   * foi escolhida, quando havia uma, até quando ela fica guardada e a escolha,
   * que explica com nomes a que não achou destino e falta na repetida.
   */
  public record Outcome(MessageResult result, int waits,
      Optional<MessageTarget> target, Optional<Instant> retainedUntil,
      Optional<Choice<MessageTarget>> choice) {

    public Outcome {
      Objects.requireNonNull(result, "result");
      Objects.requireNonNull(target, "target");
      Objects.requireNonNull(retainedUntil, "retainedUntil");
      Objects.requireNonNull(choice, "choice");
    }

    private Outcome retained(Instant until) {
      return new Outcome(MessageResult.RETAINED, waits, Optional.empty(),
          Optional.of(until), choice);
    }
  }

  /**
   * Uma tentativa de entrega; {@code unclaimed} diz que a mensagem segue sem
   * dono, e por isso pode ser guardada.
   */
  private record Attempt(Outcome outcome, boolean unclaimed) {
  }

  /** As esperas de um instante: quantas são e a escolha entre elas. */
  private record Look(int waits, Choice<MessageTarget> choice) {

    private Attempt withoutTaker() {
      MessageResult result = MessageResult.of(choice.result());
      return new Attempt(new Outcome(result, waits, Optional.empty(),
          Optional.empty(), Optional.of(choice)),
          result == MessageResult.NOT_WAITING);
    }

    private Outcome handedTo(MessageTarget target, MessageVerdict verdict) {
      return new Outcome(MessageResult.of(verdict), waits, Optional.of(target),
          Optional.empty(), Optional.of(choice));
    }
  }

  private final MessageWaits waits;
  private final MessageDestinations destinations;
  private final MessageDelivery delivery;
  private final RetainedMessages retained;
  private final ExpressionEngine expressions;
  private final Clock clock;

  public PublishMessage(MessageWaits waits, MessageDestinations destinations,
      MessageDelivery delivery, RetainedMessages retained,
      ExpressionEngine expressions, Clock clock) {
    this.waits = Objects.requireNonNull(waits, "waits");
    this.destinations = Objects.requireNonNull(destinations, "destinations");
    this.delivery = Objects.requireNonNull(delivery, "delivery");
    this.retained = Objects.requireNonNull(retained, "retained");
    this.expressions = Objects.requireNonNull(expressions, "expressions");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<Outcome> execute(Command command) {
    Objects.requireNonNull(command, "command");
    return destinations.of(command.workspace(), command.messageId())
        .flatMap(settled -> settled.isPresent()
            ? deliverAgain(settled.get(), command)
            : choose(command))
        .flatMap(attempt -> attempt.unclaimed()
            ? retain(attempt.outcome(), command)
            : Uni.createFrom().item(attempt.outcome()));
  }

  /**
   * Entrega à espera que a correlação escolhe entre todas as inscritas no nome
   * agora, ou diz por que ninguém recebe.
   *
   * <p>
   * NOTE: a correlação por predicado, que entrega a mesma mensagem a várias
   * esperas, entra aqui, ao lado desta escolha.
   */
  private Uni<Attempt> choose(Command command) {
    return waits.awaiting(command.workspace(), command.messageName())
        .map(found -> outside(command.source(), found))
        .map(found -> new Look(found.size(), MessageCorrelation
            .choose(command.values(), found, expressions)))
        .flatMap(look -> look.choice().chosen()
            .map(chosen -> settle(chosen, look, command))
            .orElseGet(() -> Uni.createFrom().item(look.withoutTaker())));
  }

  private static List<Candidate<MessageTarget>> outside(
      Optional<RunId> source, List<Candidate<MessageTarget>> found) {
    return found.stream().filter(
        wait -> !source.equals(Optional.of(wait.target().run()))).toList();
  }

  /**
   * Grava a escolha e entrega; a espera que recusa, porque fechou ou porque
   * uma chave dela mudou nesse meio tempo, deixa a mensagem sem dono.
   */
  private Uni<Attempt> settle(MessageTarget chosen, Look look,
      Command command) {
    return destinations
        .settle(command.workspace(), command.messageId(), chosen)
        .flatMap(target -> deliver(target, command).flatMap(verdict -> {
          Outcome outcome = look.handedTo(target, verdict);
          return leavesUnclaimed(verdict)
              ? release(target, command)
                  .replaceWith(new Attempt(outcome, true))
              : Uni.createFrom().item(new Attempt(outcome, false));
        }));
  }

  /**
   * A mensagem que voltou da fila vai à mesma espera.
   *
   * <p>
   * NOTE: a execução encerrada não diz se já a tinha aplicado; por isso, nesse
   * caso, ela não é liberada para outra.
   */
  private Uni<Attempt> deliverAgain(MessageTarget target, Command command) {
    return deliver(target, command).flatMap(verdict -> {
      Outcome outcome = new Outcome(MessageResult.of(verdict), 1,
          Optional.of(target), Optional.empty(), Optional.empty());
      boolean closed = verdict.equals(new Rejected(Rejected.Reason.RUN_CLOSED));
      return !closed && leavesUnclaimed(verdict)
          ? release(target, command).replaceWith(new Attempt(outcome, true))
          : Uni.createFrom().item(new Attempt(outcome, false));
    });
  }

  /** NOTE: a mensagem sem uma chave declarada falharia em toda espera. */
  private static boolean leavesUnclaimed(MessageVerdict verdict) {
    return verdict instanceof Rejected(var reason)
        && reason != Rejected.Reason.KEY_NOT_EXTRACTED;
  }

  private Uni<Void> release(MessageTarget target, Command command) {
    return destinations.release(command.workspace(), command.messageId(),
        target);
  }

  private Uni<MessageVerdict> deliver(MessageTarget target, Command command) {
    return delivery.deliver(target.run(), command.to(target))
        .call(verdict -> verdict instanceof MessageVerdict.Accepted
            ? forget(command)
            : Uni.createFrom().voidItem());
  }

  /** A entregue deixa de estar guardada, se uma entrega anterior a guardou. */
  private Uni<?> forget(Command command) {
    return command.heldFrom(clock.instant()).isPresent()
        ? retained.remove(command.workspace(), command.messageName(),
            command.messageId())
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
