package dev.playground.board.core.domain.model;

/**
 * Os campos de transição (ADR 0028): o que o motor de processos do painel
 * grava no cartão e no quadro até a execução sair do navegador. O serviço os
 * guarda e devolve sem ler, cada um com o próprio teto, em bytes do JSON
 * compacto em UTF-8.
 *
 * <p>
 * WHY: os tetos deixam o item longe dos 400 KB do DynamoDB e a transação de
 * 20 cartões abaixo dos 4 MB: a execução do painel, com o log no limite de 300
 * entradas, fica perto de 70 KB, e os roteiros de um quadro, de 10 a 20 KB
 * cada. A ligação do cartão com a etapa de outro é um par de ids.
 */
public enum LegacyField {

  PROCESS("legacyProcess", 128 * 1024, Owner.CARD),
  STEP_OF("legacyStepOf", 4 * 1024, Owner.CARD),
  BINDINGS("legacyBindings", 256 * 1024, Owner.BOARD);

  /** O agregado que guarda o campo. */
  public enum Owner {
    CARD,
    BOARD
  }

  private final String jsonName;
  private final int maxBytes;
  private final Owner owner;

  LegacyField(String jsonName, int maxBytes, Owner owner) {
    this.jsonName = jsonName;
    this.maxBytes = maxBytes;
    this.owner = owner;
  }

  /** O nome do campo no contrato e no item da tabela. */
  public String jsonName() {
    return jsonName;
  }

  public int maxBytes() {
    return maxBytes;
  }

  public Owner owner() {
    return owner;
  }
}
