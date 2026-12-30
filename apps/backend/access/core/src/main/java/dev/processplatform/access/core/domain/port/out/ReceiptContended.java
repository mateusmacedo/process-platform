package dev.processplatform.access.core.domain.port.out;

/**
 * A gravação com recibo não aconteceu porque outra tentativa com a mesma chave
 * pode ter ganhado.
 *
 * <p>
 * NOTE: quem recebe relê o recibo: se ele existe, repete a resposta; se não,
 * deixa a falha seguir, e ela quer dizer que o pedido ainda está em andamento.
 */
public final class ReceiptContended extends RuntimeException {

  private static final long serialVersionUID = 1L;

  public ReceiptContended(Throwable cause) {
    super("Outra tentativa com a mesma chave está em andamento", cause);
  }
}
