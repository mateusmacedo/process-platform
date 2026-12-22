package dev.processplatform.integration.core.domain.model;

/**
 * O que aconteceu com um envio, do ponto de vista da entrega. A conexão e o
 * destino ficam com o adaptador de envio; o núcleo só decide o que fazer com o
 * resultado.
 *
 * <p>
 * WHY: a recusa do destino é definitiva, e a falha de rede é transitória. Com
 * os dois separados, o caso de uso não precisa conhecer o motivo técnico.
 */
public sealed interface SendResult
    permits SendResult.Responded, SendResult.Failed, SendResult.Refused {

  /** O destinatário respondeu; {@code summary} é a resposta curta. */
  record Responded(int status, String summary) implements SendResult {
  }

  /** Não houve resposta (tempo esgotado, conexão recusada): tenta de novo. */
  record Failed(String reason) implements SendResult {
  }

  /** O destino foi recusado pela proteção: não tenta de novo. */
  record Refused(String code) implements SendResult {
  }
}
