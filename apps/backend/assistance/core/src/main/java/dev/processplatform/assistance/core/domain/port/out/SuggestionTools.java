package dev.processplatform.assistance.core.domain.port.out;

import java.util.List;

import dev.processplatform.assistance.core.domain.model.Suggestion;
import dev.processplatform.inference.domain.port.out.InferenceTool;

/**
 * As ferramentas de uma sugestão: a lista fechada da intenção dela, já presa ao
 * espaço, à pessoa e à sugestão.
 */
public interface SuggestionTools {

  /**
   * WHY: o que as ferramentas gravam passa por {@code progress}, e assim a etapa
   * da execução é acompanhada sem reler a sugestão.
   */
  List<InferenceTool> of(Suggestion attempted, SuggestionProgress progress);
}
