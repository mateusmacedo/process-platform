package dev.processplatform.process.adapters.out.contract;

import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * Uma operação como o arquivo a descreve, de qualquer transporte. O
 * {@code document} é a árvore em que as referências dos esquemas se resolvem.
 */
interface DescribedOperation {

  /** O que a identifica dentro do arquivo, igual em toda leitura dele. */
  String sourceKey();

  String name();

  /** O nome do transporte, como o vínculo o guarda. */
  String transport();

  /** O endereço ou a ação, para a pessoa reconhecer a operação. */
  String summary();

  /** O motivo de a operação não poder ser importada, quando há um. */
  Optional<String> refusalIn(JsonNode document);

  /**
   * A chamada com as estruturas convertidas.
   *
   * @throws OperationRefused
   *           na que não pode ser importada, com o mesmo motivo da lista
   */
  ProposedCall callIn(JsonNode document);
}
