package dev.processplatform.board.core.application.service;

import java.util.Optional;

import dev.processplatform.board.core.domain.model.Actor;
import dev.processplatform.board.core.domain.model.Causation;
import dev.processplatform.board.core.domain.model.ChainLink;
import dev.processplatform.board.core.domain.model.CommandContext;
import dev.processplatform.board.core.domain.model.EventOccurrence;
import dev.processplatform.board.core.domain.model.IdempotencyKey;
import dev.processplatform.board.core.domain.model.OccurrenceWait;

/**
 * O contexto das gravações de uma ocorrência: {@code actor} {@code system}, a
 * causa e a correlação da mensagem que a trouxe.
 *
 * <p>
 * WHY: a chave de idempotência é a da ocorrência, e não a da mensagem: a
 * mesma ocorrência pode voltar em outra mensagem, e o cartão nasce uma vez só.
 * A saída da fila de espera tem a chave dela, porque a da chegada já tem o
 * recibo da espera.
 */
final class OccurrenceContexts {

  private static final String ARRIVAL = "event-start:";
  private static final String ADMISSION = "event-start-admission:";

  private OccurrenceContexts() {
  }

  static CommandContext arrival(CreateCardForEventStart.Command command) {
    return of(ARRIVAL, command.request().occurrence(), command.cause(),
        command.chain());
  }

  static CommandContext admission(OccurrenceWait wait) {
    return of(ADMISSION, wait.request().occurrence(), wait.cause(),
        wait.chain());
  }

  /**
   * WHY: a profundidade segue adiante mesmo sem automação. Recomeçar em 0
   * deixaria dois processos que se iniciam por evento num laço sem limite.
   */
  static ChainLink chainOf(int depth, Optional<String> automationId,
      String eventId) {
    return depth == 0
        ? ChainLink.person()
        : new ChainLink(depth, automationId.orElse(null), null, eventId);
  }

  private static CommandContext of(String purpose, EventOccurrence occurrence,
      Causation cause, ChainLink chain) {
    String key = purpose + occurrence.digest();
    return new CommandContext(Actor.system(), new IdempotencyKey(key), key,
        cause.correlationId(), cause.causationId(), chain);
  }
}
