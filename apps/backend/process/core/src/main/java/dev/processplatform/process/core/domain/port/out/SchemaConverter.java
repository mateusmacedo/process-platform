package dev.processplatform.process.core.domain.port.out;

import dev.processplatform.process.graph.domain.model.SchemaConversion;

/**
 * Traduz um JSON Schema trazido de fora na estrutura de um item de dados.
 *
 * <p>
 * NOTE: a tradução lê só o texto recebido, sem I/O; por isso ela não espera.
 */
public interface SchemaConverter {

  /**
   * A estrutura e o que não coube dela; o texto que não dá para traduzir
   * recusa com {@code invalid_input}.
   */
  SchemaConversion convert(String schema);
}
