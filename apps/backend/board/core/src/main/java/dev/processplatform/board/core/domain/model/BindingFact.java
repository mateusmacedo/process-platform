package dev.processplatform.board.core.domain.model;

/**
 * Fatos do vínculo entre coluna e processo (ADR 0037). Vão só para a outbox,
 * sem histórico de cartão.
 */
public sealed interface BindingFact extends DomainFact {

  /**
   * Uma versão nova do vínculo passou a valer para os próximos inícios; a
   * execução que começou numa versão anterior continua nela. O corpo é o do
   * {@code binding.activated.v1} de {@code packages/contracts}:
   * {@code trigger} diz ao {@code run} se ele liga os Inícios por evento da
   * versão ou só esquece os que o vínculo tinha.
   */
  record BindingActivated(Occurrence occurrence, String boardId,
      String bindingKey, int bindingVersion, String processId,
      int processVersion, String trigger) implements BindingFact {

    @Override
    public String type() {
      return "binding.activated.v1";
    }
  }

  /**
   * O vínculo deixou de valer para os próximos inícios: a versão inativa foi
   * gravada, e a execução que começou numa versão anterior continua nela.
   */
  record BindingRemoved(Occurrence occurrence, String boardId,
      String bindingKey, int bindingVersion) implements BindingFact {

    @Override
    public String type() {
      return "binding.removed.v1";
    }
  }
}
