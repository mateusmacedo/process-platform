package dev.processplatform.task.core.domain.port.out;

import dev.processplatform.task.core.domain.model.FileLocation;
import io.smallrye.mutiny.Uni;

/**
 * O conteúdo dos arquivos das tarefas. Um conteúdo recém-guardado é provisório
 * e vence sozinho; o que uma decisão usa é mantido.
 */
public interface TaskFileContents {

  Uni<Void> store(FileLocation location, byte[] content);

  Uni<Void> keep(FileLocation location);

  Uni<Void> release(FileLocation location);

  Uni<byte[]> read(FileLocation location);
}
