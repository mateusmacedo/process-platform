package dev.processplatform.run.core.domain.model;

/** O id da análise de um plano de migração. */
public record MigrationAnalysisId(String value) {

  public MigrationAnalysisId {
    Texts.require(value, "o id da análise de migração");
  }
}
