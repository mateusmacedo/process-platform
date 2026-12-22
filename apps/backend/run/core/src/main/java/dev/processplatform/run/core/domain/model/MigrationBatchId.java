package dev.processplatform.run.core.domain.model;

public record MigrationBatchId(String value) {

  public MigrationBatchId {
    Texts.require(value, "o id do lote de migração");
  }
}
