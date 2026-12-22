package dev.processplatform.run.core.domain.model;

public record MigrationPlanId(String value) {

  public MigrationPlanId {
    Texts.require(value, "o id do plano de migração");
  }
}
