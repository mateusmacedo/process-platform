package dev.processplatform.run.core.application.service;

import java.time.Clock;
import java.util.Objects;

import dev.processplatform.run.core.domain.model.RetainedMessage;
import dev.processplatform.run.core.domain.port.out.RetainedMessages;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;

/**
 * Apaga as mensagens guardadas que venceram sem ninguém a esperar e emite cada
 * uma assim que a apaga, para quem chama registrar que ela se perdeu
 * (ADR 0057).
 *
 * <p>
 * NOTE: só quem apaga a mensagem a emite; a que outra rodada apagou, ou a que
 * uma espera recebeu nesse meio tempo, não aparece. Uma falha no meio não perde
 * o registro das que já saíram, e a rodada seguinte segue com o resto.
 */
public final class ExpireRetainedMessages {

  private final RetainedMessages retained;
  private final Clock clock;

  public ExpireRetainedMessages(RetainedMessages retained, Clock clock) {
    this.retained = Objects.requireNonNull(retained, "retained");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  public Multi<RetainedMessage> execute() {
    return Uni.createFrom()
        .deferred(() -> retained.expired(clock.instant())).onItem()
        .transformToMulti(found -> Multi.createFrom().iterable(found)).select()
        .when(message -> retained.remove(message.workspace(),
            message.messageName(), message.messageId()));
  }
}
