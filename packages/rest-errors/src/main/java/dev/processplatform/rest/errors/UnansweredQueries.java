package dev.processplatform.rest.errors;

import java.io.IOException;
import java.util.Set;
import java.util.function.Supplier;

import org.jboss.logging.Logger;

import io.smallrye.mutiny.Uni;
import jakarta.ws.rs.WebApplicationException;

/**
 * Repete uma vez a consulta de leitura que o outro serviço não chegou a
 * responder: a conexão recusada ou encerrada e o {@code 502}, o {@code 503} e
 * o {@code 504} de quem está na frente dele. Só para leitura: uma escrita sem
 * resposta pode ter sido gravada.
 *
 * <p>
 * WHY: a instância que cai segue alguns segundos na lista do balanceador, e o
 * pedido seguinte vai para outra. A nova tentativa sai sem pausa, na mesma
 * linha de execução, para levar o id do pedido e o trace dele. O prazo de
 * leitura estourado não repete: as duas esperas somadas passariam do prazo de
 * quem chamou.
 */
public final class UnansweredQueries {

  private static final Logger LOG = Logger.getLogger(UnansweredQueries.class);
  private static final Set<Integer> UNAVAILABLE = Set.of(502, 503, 504);

  private UnansweredQueries() {
  }

  /**
   * A resposta da consulta, ou a da segunda tentativa. A falha da segunda chega
   * a quem chamou como veio.
   */
  public static <T> Uni<T> askedAgain(String service, Supplier<Uni<T>> query) {
    return Uni.createFrom().deferred(query::get)
        .onFailure(UnansweredQueries::isUnanswered)
        .recoverWithUni(failure -> {
          LOG.warnf("Read query asked again service=%s reason=%s", service,
              reasonOf(failure));
          return query.get();
        });
  }

  /**
   * NOTE: o cliente que devolve {@link Uni} entrega a falha de conexão sem a
   * {@code ProcessingException} em volta, e o prazo estourado não é um
   * {@link IOException}.
   */
  static boolean isUnanswered(Throwable failure) {
    if (failure instanceof WebApplicationException refused) {
      return UNAVAILABLE.contains(refused.getResponse().getStatus());
    }
    return failure instanceof IOException;
  }

  private static String reasonOf(Throwable failure) {
    if (failure instanceof WebApplicationException refused) {
      return "status_" + refused.getResponse().getStatus();
    }
    return failure.getClass().getSimpleName();
  }
}
