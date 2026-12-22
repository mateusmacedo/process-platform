package dev.processplatform.task.consumer.adapters.in.stream;

import org.jboss.logging.Logger;

import dev.processplatform.outbox.StreamChanges;
import dev.processplatform.outbox.StreamRecord;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * NOTE: o ponto de partida do gerador, que só registra cada mudança; troque
 * pela tradução do registro no caso de uso do núcleo.
 */
@ApplicationScoped
public class LoggedChanges implements StreamChanges {

  private static final Logger LOG = Logger.getLogger(LoggedChanges.class);

  @Override
  public Uni<Void> apply(StreamRecord change) {
    LOG.debugf("Stream record received sequenceNumber=%s eventName=%s",
        change.sequenceNumber(), change.eventName());
    return Uni.createFrom().voidItem();
  }
}
