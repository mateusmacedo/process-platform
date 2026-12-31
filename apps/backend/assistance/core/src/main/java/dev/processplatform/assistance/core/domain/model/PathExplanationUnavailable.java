package dev.processplatform.assistance.core.domain.model;

/**
 * O cartão não pôde ser lido e, sem ele, não há o que explicar. A causa não
 * diz que o cartão não existe nem que a pessoa não o pode ler.
 */
public final class PathExplanationUnavailable extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public PathExplanationUnavailable(Throwable cause) {
    super("Não foi possível ler o cartão. Tente de novo.", cause);
  }
}
