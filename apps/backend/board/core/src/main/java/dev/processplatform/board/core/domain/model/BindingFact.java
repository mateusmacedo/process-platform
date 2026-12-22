package dev.processplatform.board.core.domain.model;

/**
 * Fatos do vínculo entre coluna e processo (ADR 0037). Vão só para a outbox,
 * sem histórico de cartão.
 */
public sealed interface BindingFact extends DomainFact {

  /**
   * Uma versão nova do vínculo passou a valer para os próximos inícios; a
   * execução que começou numa versão anterior continua nela.
   */
  record BindingActivated(Occurrence occurrence, String boardId,
      String bindingKey, int version, String processId, int processVersion)
      implements
        BindingFact {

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
      String bindingKey, int version) implements BindingFact {

    @Override
    public String type() {
      return "binding.removed.v1";
    }
  }
}
