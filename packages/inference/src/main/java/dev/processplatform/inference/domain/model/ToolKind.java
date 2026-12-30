package dev.processplatform.inference.domain.model;

/** O que a ferramenta faz, porque cada tipo tem limite e estouro próprios. */
public enum ToolKind {
  /** Consulta o material do pedido; acima do limite, o modelo é recusado. */
  READ,
  /** Entrega uma parte do resultado; acima do limite, o laço termina. */
  PART
}
