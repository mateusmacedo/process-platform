package dev.processplatform.assistance.core.domain.model;

import java.util.ArrayList;
import java.util.List;

import dev.processplatform.assistance.core.AssistanceError;

/**
 * Sobre o que a sugestão foi pedida: o processo, a revisão do rascunho salvo,
 * o contador da edição local e o nível aberto, do mais externo ao mais
 * interno. O painel compara a base com o desenho dele antes de aplicar.
 *
 * <p>
 * NOTE: {@code processId} é nulo só em quem descreve um processo que ainda não
 * tem rascunho.
 */
public record SuggestionBase(String processId, long draftRevision,
    long editorChange, List<String> levelPath) {

  private static final int MAX_LEVELS = 20;

  public SuggestionBase {
    if (processId != null) {
      processId = Identifier.of(processId, "o processo");
    }
    if (draftRevision < 0 || editorChange < 0) {
      throw AssistanceError.invalidField("base",
          "A revisão e o contador da edição não podem ser negativos.");
    }
    if (levelPath.size() > MAX_LEVELS) {
      throw AssistanceError.invalidField("base.levelPath",
          "O nível aberto está fundo demais.");
    }
    List<String> levels = new ArrayList<>();
    for (String level : levelPath) {
      levels.add(Identifier.of(level, "o nível aberto"));
    }
    levelPath = List.copyOf(levels);
  }

  public boolean hasProcess() {
    return processId != null;
  }
}
