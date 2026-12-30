package dev.processplatform.assistance.core.domain.port.out;

import java.util.List;

import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.SuggestionPart;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import io.smallrye.mutiny.Uni;

/** As partes que quem acompanha a sugestão ainda não tem. */
public interface SuggestionPartsAfter {

  /** As partes com {@code seq} maior que {@code seq}, na ordem dele. */
  Uni<List<SuggestionPart>> partsAfter(WorkspaceId workspace, SuggestionId id,
      int seq);
}
