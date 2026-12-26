package dev.processplatform.process.graph.domain.model;

/**
 * Um campo da estrutura de um item de dados, no recorte do ADR 0035: simples
 * ({@link ActivityField}), objeto com campos ({@link ObjectField}) ou lista
 * ({@link ListField}).
 */
public sealed interface ItemField
    permits ActivityField, ObjectField, ListField {

  /** O nome da propriedade, único entre os campos do mesmo objeto. */
  String name();

  /** O rótulo; vazio, vale o nome. */
  String title();

  boolean required();
}
