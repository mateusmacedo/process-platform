package dev.processplatform.process.graph.domain.model;

import java.util.Objects;

/**
 * Uma ligação: sai de uma porta de um nó e chega à entrada de outro.
 *
 * <p>
 * NOTE: {@code sourcePort} e {@code targetPort} guardam o que o documento
 * traz e podem faltar ({@code null}); sem porta, vale a saída única
 * ({@link Ports#SINGLE_OUTPUT}) e a entrada ({@link Ports#INPUT}), como em
 * {@link #outputPort()} e {@link #inputPort()}. {@code label} é o rótulo que
 * a pessoa deu à ligação e pode faltar.
 */
public record Edge(String id, String source, String sourcePort,
    String target, String targetPort, String label) {

  public Edge {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(source, "source");
    Objects.requireNonNull(target, "target");
  }

  public static Edge of(String id, String source, String sourcePort,
      String target) {
    return new Edge(id, source, sourcePort, target, Ports.INPUT, null);
  }

  public String outputPort() {
    return sourcePort == null ? Ports.SINGLE_OUTPUT : sourcePort;
  }

  public String inputPort() {
    return targetPort == null ? Ports.INPUT : targetPort;
  }
}
