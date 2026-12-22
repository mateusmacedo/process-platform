package dev.processplatform.run.core.domain.port.out;

import java.util.List;
import java.util.Objects;

import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.TimelineEntry;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * NOTE: a linha do tempo da execução, que cada gravação da projeção escreve a
 * partir dos fatos (a porta {@link Runs}); esta porta só a lê. {@code list}
 * emite os registros do mais recente ao mais antigo, na ordem em que foram
 * gravados, até {@code limit} por página, com leitura forte; o cursor da
 * página seguinte é {@code null} na última, e um cursor que ela não emitiu é
 * entrada inválida.
 */
public interface RunTimeline {

  Uni<Results> list(WorkspaceId workspace, Listing listing);

  /** NOTE: {@code cursor} é {@code null} na primeira página. */
  record Listing(RunId run, String cursor, int limit) {

    public Listing {
      Objects.requireNonNull(run, "run");
    }
  }

  record Results(List<TimelineEntry> entries, String nextCursor) {

    public Results {
      entries = List.copyOf(entries);
    }
  }
}
