package dev.processplatform.run.core.domain.port.out;

import java.util.List;
import java.util.Objects;

import dev.processplatform.run.core.domain.model.RecordedStart;
import dev.processplatform.run.core.domain.model.StartKey;
import dev.processplatform.run.core.domain.model.StartKeyHolder;
import dev.processplatform.run.core.domain.model.StartOccurrence;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * As ocorrências dos Inícios por evento. Cada uma é gravada uma vez, junto do
 * pedido do cartão ao quadro ({@code card.start-requested.v1}) e da reserva das
 * chaves de correlação que ela traz.
 */
public interface StartOccurrences {

  /** No que deu a gravação. */
  sealed interface Recording {

    record Recorded() implements Recording {
    }

    /** A ocorrência já estava gravada. */
    record Known(RecordedStart start) implements Recording {

      public Known {
        Objects.requireNonNull(start, "start");
      }
    }

    /** Outra execução reservou antes o valor de uma das chaves. */
    record Held(StartKeyHolder holder) implements Recording {

      public Held {
        Objects.requireNonNull(holder, "holder");
      }
    }
  }

  /** As ocorrências que a causa já teve no workspace, com leitura forte. */
  Uni<List<RecordedStart>> causedBy(WorkspaceId workspace, String cause);

  Uni<Recording> register(StartOccurrence occurrence, String correlationId,
      List<StartKey> keys);

  /** Solta a chave, só se ela ainda for da execução dada. */
  Uni<Void> release(WorkspaceId workspace, StartKeyHolder holder);
}
