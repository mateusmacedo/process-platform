package dev.playground.integration.consumer.adapters.in.stream;

import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import org.jboss.logging.Logger;

/**
 * NOTE: o ponto de partida do gerador, que só registra cada mudança; troque
 * pela tradução do registro no caso de uso do núcleo.
 */
@ApplicationScoped
public class LoggedChanges implements Changes {

  private static final Logger LOG = Logger.getLogger(LoggedChanges.class);

  @Override
  public Uni<Void> apply(ChangeRecord change) {
    LOG.debugf("Stream change received sequenceNumber=%s eventName=%s",
        change.sequenceNumber(), change.eventName());
    return Uni.createFrom().voidItem();
  }
}
