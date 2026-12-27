package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import dev.processplatform.process.graph.domain.model.CorrelationResult;
import dev.processplatform.process.graph.domain.model.MessageCorrelation;
import dev.processplatform.process.graph.domain.model.RunKeyCriterion;
import dev.processplatform.process.graph.domain.port.out.ExpressionEngine;
import dev.processplatform.run.core.domain.model.ActivationId;
import dev.processplatform.run.core.domain.model.MessageTarget;
import dev.processplatform.run.core.domain.model.MessageVerdict;
import dev.processplatform.run.core.domain.model.MessageVerdict.Rejected;
import dev.processplatform.run.core.domain.model.RetainedMessage;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.MessageDelivery;
import dev.processplatform.run.core.domain.port.out.MessageDestinations;
import dev.processplatform.run.core.domain.port.out.RetainedMessages;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;

/**
 * Entrega às esperas que a execução acabou de abrir, ou cuja chave de
 * correlação mudou, a mensagem que chegou antes delas (ADR 0057). Emite as que
 * foram entregues e as esperas que ficaram sem nenhuma por causa do prazo.
 *
 * <p>
 * NOTE: a espera recebe primeiro a que tem o mesmo valor das chaves dela e,
 * sem nenhuma, a que chegou antes. Uma só basta à espera que se fecha ao
 * receber; a borda que não interrompe recebe todas as que servem.
 *
 * <p>
 * NOTE: a guardada vai a uma espera só, a primeira que abre e serve, também
 * quando a chave vem dos dados do processo; a entrega a várias
 * ({@link PublishMessage}) vale para as que já esperavam quando ela chegou.
 *
 * <p>
 * NOTE: rodar de novo não repete nada: o destino gravado e a execução
 * reconhecem a que já foi entregue, e só quem apaga a guardada a emite.
 */
public final class DeliverRetainedMessages {

  /**
   * Uma espera aberta: a ativação, o nome da mensagem, o que ela exige das
   * chaves, o prazo que o processo dela declara para a mensagem ({@code null}
   * sem um) e se ela segue esperando depois de receber uma.
   */
  public record Wait(ActivationId activation, String messageName,
      List<RunKeyCriterion> keys, String retention, boolean keepsWaiting) {

    public Wait {
      Objects.requireNonNull(activation, "activation");
      Objects.requireNonNull(messageName, "messageName");
      keys = List.copyOf(keys);
    }

    private Set<String> openKeys() {
      Set<String> open = new HashSet<>();
      for (RunKeyCriterion criterion : keys) {
        if (criterion.binding() == RunKeyCriterion.Binding.OPEN) {
          open.add(criterion.key().id());
        }
      }
      return open;
    }
  }

  public record Command(WorkspaceId workspace, RunId run, List<Wait> waits) {

    public Command {
      Objects.requireNonNull(workspace, "workspace");
      Objects.requireNonNull(run, "run");
      waits = List.copyOf(waits);
    }
  }

  /** A guardada que a ativação recebeu e por quanto tempo ficou guardada. */
  public record Delivered(RetainedMessage message, ActivationId activation,
      Duration heldFor) {
  }

  /**
   * A espera que ficou sem nenhuma guardada, embora {@code messages}, de fora,
   * casassem com ela: o prazo que o processo declara já passou, ou falta.
   */
  public record Late(Wait opened, List<RetainedMessage> messages) {
  }

  /** O que uma rodada entregou e o que o prazo a impediu de entregar. */
  public record Outcome(List<Delivered> delivered, List<Late> late) {
  }

  /** Uma guardada que casa com a espera, com o casamento. */
  private record Fit(RetainedMessage message, CorrelationResult match) {
  }

  private final RetainedMessages retained;
  private final MessageDestinations destinations;
  private final MessageDelivery delivery;
  private final ExpressionEngine expressions;
  private final Clock clock;

  public DeliverRetainedMessages(RetainedMessages retained,
      MessageDestinations destinations, MessageDelivery delivery,
      ExpressionEngine expressions, Clock clock) {
    this.retained = Objects.requireNonNull(retained, "retained");
    this.destinations = Objects.requireNonNull(destinations, "destinations");
    this.delivery = Objects.requireNonNull(delivery, "delivery");
    this.expressions = Objects.requireNonNull(expressions, "expressions");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Uni<Outcome> execute(Command command) {
    Objects.requireNonNull(command, "command");
    Round round = new Round(command);
    return Multi.createFrom().iterable(command.waits()).onItem()
        .transformToUniAndConcatenate(round::serve).collect().asList()
        .map(served -> round.outcome());
  }

  /**
   * As esperas de um pedido, uma de cada vez.
   *
   * <p>
   * WHY: a mensagem que chega a uma chave livre a preenche, e as outras esperas
   * com a mesma chave livre passam a exigir esse valor. A execução volta a
   * pedir por elas quando as projeta com o valor novo; até lá, elas ficam de
   * fora, para não receberem a mensagem de outra.
   */
  private final class Round {

    private final Command command;
    private final Set<String> filledKeys = new HashSet<>();
    private final List<Delivered> delivered = new ArrayList<>();
    private final List<Late> late = new ArrayList<>();

    private Round(Command command) {
      this.command = command;
    }

    private Outcome outcome() {
      return new Outcome(List.copyOf(delivered), List.copyOf(late));
    }

    private Uni<Void> serve(Wait wait) {
      if (wait.openKeys().stream().anyMatch(filledKeys::contains)) {
        return Uni.createFrom().voidItem();
      }
      return retained.named(command.workspace(), wait.messageName())
          .map(held -> fitting(wait, held))
          .flatMap(fits -> offer(wait, inTime(wait, fits))
              .invoke(() -> reportLate(wait, fits)));
    }

    /** As que casam com a espera: a que casa pela chave antes das livres. */
    private List<Fit> fitting(Wait wait, List<RetainedMessage> held) {
      List<Fit> matched = new ArrayList<>();
      List<Fit> loose = new ArrayList<>();
      for (RetainedMessage message : held) {
        if (message.isSentBy(command.run())) {
          continue;
        }
        CorrelationResult match = MessageCorrelation
            .match(message.values(), wait.keys(), expressions).result();
        if (match == CorrelationResult.MATCHED) {
          matched.add(new Fit(message, match));
        } else if (match.delivers()) {
          loose.add(new Fit(message, match));
        }
      }
      matched.addAll(loose);
      return matched;
    }

    private Deque<Fit> inTime(Wait wait, List<Fit> fits) {
      Instant now = clock.instant();
      Deque<Fit> serving = new ArrayDeque<>();
      for (Fit fit : fits) {
        if (fit.message().isInTimeFor(wait.retention(), now)) {
          serving.add(fit);
        }
      }
      return serving;
    }

    /**
     * NOTE: a enviada por uma execução fica de fora: quem registra que ela
     * venceu é a rodada que a apaga ({@link ExpireRetainedMessages}).
     */
    private void reportLate(Wait wait, List<Fit> fits) {
      boolean served = delivered.stream()
          .anyMatch(received -> received.activation()
              .equals(wait.activation()));
      if (served) {
        return;
      }
      Instant now = clock.instant();
      List<RetainedMessage> outOfTime = fits.stream().map(Fit::message)
          .filter(message -> message.source().isEmpty()
              && !message.isInTimeFor(wait.retention(), now))
          .toList();
      if (!outOfTime.isEmpty()) {
        late.add(new Late(wait, outOfTime));
      }
    }

    private Uni<Void> offer(Wait wait, Deque<Fit> fits) {
      Fit next = fits.poll();
      if (next == null) {
        return Uni.createFrom().voidItem();
      }
      return handOver(wait, next).flatMap(goesOn -> Boolean.TRUE.equals(goesOn)
          ? offer(wait, fits)
          : Uni.createFrom().voidItem());
    }

    /**
     * Entrega a guardada à espera e diz se a seguinte ainda pode servir; a que
     * já tem outro destino fica com ele.
     */
    private Uni<Boolean> handOver(Wait wait, Fit fit) {
      MessageTarget mine = new MessageTarget(command.run(),
          wait.activation());
      RetainedMessage message = fit.message();
      return destinations
          .settle(command.workspace(), message.messageId(), List.of(mine))
          .flatMap(destination -> destination.includes(mine)
              ? delivery.deliver(command.run(), message.to(wait.activation()))
                  .flatMap(verdict -> settled(wait, fit, mine, verdict))
              : Uni.createFrom().item(true));
    }

    /**
     * NOTE: quem recebeu fica gravado antes de a guardada sair, para a rodada
     * que falha no meio disso ainda a emitir quando voltar.
     */
    private Uni<Boolean> settled(Wait wait, Fit fit, MessageTarget mine,
        MessageVerdict verdict) {
      String messageId = fit.message().messageId();
      return switch (verdict) {
        case MessageVerdict.Accepted accepted -> destinations
            .answered(command.workspace(), messageId, List.of(mine), List.of())
            .flatMap(done -> received(wait, fit));
        case Rejected(var reason) -> destinations
            .answered(command.workspace(), messageId, List.of(), List.of(mine))
            .replaceWith(reason.byCorrelation());
      };
    }

    private Uni<Boolean> received(Wait wait, Fit fit) {
      RetainedMessage message = fit.message();
      return retained
          .remove(command.workspace(), message.messageName(),
              message.messageId())
          .map(removed -> {
            if (Boolean.TRUE.equals(removed)) {
              delivered.add(new Delivered(message, wait.activation(),
                  message.heldUntil(clock.instant())));
            }
            boolean filledAKey = fit.match() == CorrelationResult.WILDCARD;
            if (filledAKey) {
              filledKeys.addAll(wait.openKeys());
            }
            return wait.keepsWaiting() && !filledAKey;
          });
    }
  }
}
