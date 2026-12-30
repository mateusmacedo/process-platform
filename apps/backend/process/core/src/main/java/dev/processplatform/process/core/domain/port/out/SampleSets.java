package dev.processplatform.process.core.domain.port.out;

import java.util.List;

import dev.processplatform.process.core.domain.model.CommandContext;
import dev.processplatform.process.core.domain.model.ProcessId;
import dev.processplatform.process.core.domain.model.SampleSet;
import dev.processplatform.process.core.domain.model.SampleSetId;
import dev.processplatform.process.core.domain.model.StoredSampleSet;
import dev.processplatform.process.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/**
 * Os conjuntos de dados de exemplo de cada processo.
 *
 * <p>
 * NOTE: o conjunto vencido não é lido. Toda escrita grava o recibo na mesma
 * transação; {@code add} recusa o nome repetido no processo e o que passa do
 * máximo, e {@code replace} e {@code remove} só mudam a revisão lida.
 */
public interface SampleSets {

  Uni<List<SampleSet>> list(WorkspaceId workspace, ProcessId process);

  /** Emite {@code null} quando o conjunto não existe ou venceu. */
  Uni<StoredSampleSet> find(WorkspaceId workspace, ProcessId process,
      SampleSetId id);

  Uni<Void> add(StoredSampleSet added, CommandContext context);

  Uni<Void> replace(SampleSet read, StoredSampleSet changed,
      CommandContext context);

  Uni<Void> remove(SampleSet read, CommandContext context);
}
