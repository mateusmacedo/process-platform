package dev.processplatform.assistance.core.application.service;

import java.util.List;
import java.util.Objects;

import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.assistance.core.domain.model.SuggestionPart;
import dev.processplatform.assistance.core.domain.model.SuggestionStatus;
import dev.processplatform.assistance.core.domain.port.out.SuggestionPartsAfter;
import io.smallrye.mutiny.Uni;

/**
 * As partes de uma sugestão a partir de uma sequência. A expirada e a cancelada
 * não mostram parte nenhuma.
 *
 * <p>
 * INVARIANT: recebe a sugestão que o {@link ReadSuggestion} devolveu, com o
 * acesso já conferido. Assim o estado respondido e a escolha das partes vêm da
 * mesma leitura.
 */
public final class ReadSuggestionParts {

  public record Command(Suggestion readable, int afterPart) {

    public Command {
      Objects.requireNonNull(readable, "readable");
    }
  }

  private final SuggestionPartsAfter parts;

  public ReadSuggestionParts(SuggestionPartsAfter parts) {
    this.parts = Objects.requireNonNull(parts, "parts");
  }

  public Uni<List<SuggestionPart>> execute(Command command) {
    Suggestion found = command.readable();
    return isWithheld(found.status())
        ? Uni.createFrom().item(List.<SuggestionPart>of())
        : parts.partsAfter(found.workspace(), found.id(),
            Math.max(0, command.afterPart()));
  }

  private static boolean isWithheld(SuggestionStatus status) {
    return status == SuggestionStatus.EXPIRED
        || status == SuggestionStatus.CANCELLED;
  }
}
