package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * O que saiu de um JSON Schema trazido: a estrutura, se ele descreve uma lista
 * de objetos e, ponto a ponto, o que não coube.
 *
 * @param description
 *          a descrição da raiz do arquivo, ou {@code null}
 */
public record SchemaConversion(ItemDeclaration.Structure structure,
    boolean collection, String description, List<SchemaOmission> omissions) {

  public SchemaConversion {
    Objects.requireNonNull(structure, "structure");
    omissions = List.copyOf(omissions);
  }
}
