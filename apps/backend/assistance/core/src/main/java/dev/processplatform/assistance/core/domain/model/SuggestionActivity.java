package dev.processplatform.assistance.core.domain.model;

import java.util.Objects;

/**
 * A etapa da sugestão e a revisão dela, que cresce a cada mudança que o painel
 * precisa reler.
 *
 * <p>
 * NOTE: {@code tool} é a ferramenta de leitura consultada, e é nulo fora de
 * {@link SuggestionStage#CONSULTING}.
 */
public record SuggestionActivity(SuggestionStage stage, String tool,
    long revision, int reads) {

  public SuggestionActivity {
    Objects.requireNonNull(stage, "stage");
  }

  public SuggestionActivity(SuggestionStage stage, String tool,
      long revision) {
    this(stage, tool, revision, 0);
  }

  public static SuggestionActivity queued() {
    return new SuggestionActivity(SuggestionStage.QUEUED, null, 1);
  }

  /**
   * A da tentativa que começa.
   *
   * <p>
   * WHY: a nova tentativa começa na etapa em que a anterior parou, e a etapa
   * mostrada não volta.
   */
  public SuggestionActivity started() {
    return stage == SuggestionStage.QUEUED
        ? new SuggestionActivity(SuggestionStage.READING, null, revision + 1,
            reads)
        : this;
  }
}
