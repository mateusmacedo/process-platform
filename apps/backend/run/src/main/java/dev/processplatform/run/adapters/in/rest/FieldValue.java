package dev.processplatform.run.adapters.in.rest;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.databind.JsonNode;

/**
 * Um valor da resolução de um incidente ou da carga de uma mensagem como
 * chegou no JSON, que o {@link FieldValues} confere: texto, número, booleano,
 * nulo, lista de textos e números, no grupo, lista de linhas ou, na carga de
 * uma mensagem, objeto e lista em qualquer nível.
 *
 * <p>
 * WHY: tipo próprio para o contrato declarar o valor pelo esquema
 * {@code FieldValue} (o {@code mp.openapi.schema} do
 * {@code application.properties}), como os valores da decisão do
 * {@code task}; o {@code JsonNode} solto já é o {@code JsonObject} do corpo
 * dos fatos da linha do tempo.
 */
public record FieldValue(JsonNode json) {

  @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
  public static FieldValue of(JsonNode json) {
    return new FieldValue(json);
  }
}
