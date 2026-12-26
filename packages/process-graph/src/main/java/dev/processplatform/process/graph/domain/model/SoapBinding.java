package dev.processplatform.process.graph.domain.model;

import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * O vínculo de uma operação chamada por SOAP: a versão do envelope, a ação e os
 * elementos XML da entrada, da saída e de cada {@code Fault}.
 *
 * <p>
 * NOTE: {@code action} falta ({@code null}) na operação sem ação declarada, e
 * {@code output}, na que não responde.
 */
public record SoapBinding(Version version, String action, Message input,
    Message output, List<Fault> faults) implements ServiceBinding.Transport {

  /** O nome do transporte no documento. */
  public static final String TRANSPORT = "soap";

  private static final String ACTIVITY = "soap.call";
  private static final Pattern SEPARATOR = Pattern.compile("\\.");
  /** O limite que mantém o nome vazio no fim, para "a." não passar por "a". */
  private static final int ALL_NAMES = -1;

  /** A versão do SOAP, que muda o envelope e o tipo do corpo. */
  public enum Version {
    V1_1("1.1"),
    V1_2("1.2");

    private final String value;

    Version(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }

    public static Optional<Version> fromValue(String value) {
      for (Version version : values()) {
        if (version.value.equals(value)) {
          return Optional.of(version);
        }
      }
      return Optional.empty();
    }
  }

  /**
   * O nome de um elemento XML. {@code namespace} falta ({@code null}) no
   * elemento sem espaço de nomes.
   */
  public record ElementName(String name, String namespace) {

    public ElementName {
      Objects.requireNonNull(name, "name");
    }
  }

  /**
   * O elemento do corpo do envelope e os campos dentro dele.
   *
   * <p>
   * INVARIANT: a ordem de {@code parts} é a dos elementos no envelope, porque a
   * sequência do XML Schema a exige.
   */
  public record Message(ElementName element, List<Part> parts) {

    public Message {
      Objects.requireNonNull(element, "element");
      parts = List.copyOf(parts);
    }

    private List<List<String>> paths() {
      return parts.stream().map(Part::names).toList();
    }
  }

  /**
   * O campo da mensagem do processo que um elemento leva; o ponto no caminho
   * separa o campo de dentro de um objeto.
   */
  public record Part(String path, ElementName element) {

    public Part {
      Objects.requireNonNull(path, "path");
      Objects.requireNonNull(element, "element");
    }

    /** Os nomes do caminho, do campo da mensagem até o de dentro. */
    List<String> names() {
      return List.of(SEPARATOR.split(path, ALL_NAMES));
    }
  }

  /** O detalhe de um {@code Fault} que devolve um erro do processo. */
  public record Fault(String errorRef, ElementName element) {

    public Fault {
      Objects.requireNonNull(errorRef, "errorRef");
      Objects.requireNonNull(element, "element");
    }
  }

  public SoapBinding {
    Objects.requireNonNull(version, "version");
    Objects.requireNonNull(input, "input");
    faults = List.copyOf(faults);
  }

  @Override
  public String value() {
    return TRANSPORT;
  }

  @Override
  public String activityName() {
    return ACTIVITY;
  }

  @Override
  public List<List<String>> inputPaths() {
    return input.paths();
  }

  @Override
  public List<List<String>> outputPaths() {
    return output == null ? List.of() : output.paths();
  }

  @Override
  public List<String> errorRefs() {
    return faults.stream().map(Fault::errorRef).toList();
  }

  @Override
  public Set<String> repeatedFaults() {
    Set<ElementName> seen = new HashSet<>();
    Set<String> repeated = new LinkedHashSet<>();
    for (Fault fault : faults) {
      if (!seen.add(fault.element())) {
        repeated.add(fault.element().name());
      }
    }
    return repeated;
  }
}
