package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * O destino de uma mensagem que pode servir a uma execução aberta e também
 * iniciar um processo (BPMN 13.1): {@code receivers} são as esperas que a
 * recebem, vazias nos outros destinos, e {@code correlation}, no que deu o
 * casamento com as que a esperam.
 *
 * <p>
 * NOTE: função pura. Quem entrega a mensagem acha as esperas e o Início ativo
 * que têm o nome dela, e só ele sabe se a execução escolhida ainda existe.
 */
public record MessageArrival<T>(Destination destination, List<T> receivers,
    CorrelationResult correlation) {

  /** Para onde a mensagem vai, com o nome estável de cada destino. */
  public enum Destination {
    /** Para as execuções abertas que a esperam. */
    DELIVERED("delivered"),
    /** Para o Início, que abre uma execução com os dados dela. */
    STARTED("started"),
    /** Para ninguém: quem entrega a trata como a mensagem sem destino. */
    UNCLAIMED("unclaimed");

    private final String value;

    Destination(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }
  }

  public MessageArrival {
    Objects.requireNonNull(destination, "destination");
    receivers = List.copyOf(receivers);
    Objects.requireNonNull(correlation, "correlation");
  }

  /**
   * Decide entre as execuções abertas e o Início ({@code startsProcess}, quando
   * há um ativo que espera a mensagem pelo nome).
   *
   * <p>
   * WHY: a mensagem com a correlação de uma execução é da conversa dela, e por
   * isso a execução vem antes do Início. Quando mais de uma serve, também: abrir
   * outra só aumentaria a dúvida.
   */
  public static <T> MessageArrival<T> of(
      MessageCorrelation.Recipients<T> recipients, boolean startsProcess) {
    List<T> receivers = recipients.all();
    CorrelationResult correlation = recipients.result();
    if (!receivers.isEmpty()) {
      return new MessageArrival<>(Destination.DELIVERED, receivers,
          correlation);
    }
    boolean starts = startsProcess
        && correlation != CorrelationResult.AMBIGUOUS;
    return new MessageArrival<>(
        starts ? Destination.STARTED : Destination.UNCLAIMED, List.of(),
        correlation);
  }
}
