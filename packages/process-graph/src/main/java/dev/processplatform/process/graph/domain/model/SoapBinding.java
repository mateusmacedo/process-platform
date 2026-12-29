package dev.processplatform.process.graph.domain.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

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
      requireElement(element);
      parts = List.copyOf(parts);
    }

    private Message onlyWith(List<List<String>> places) {
      return new Message(element, parts.stream()
          .filter(part -> places.contains(part.names())).toList());
    }

    private List<List<String>> paths() {
      return parts.stream().map(Part::names).toList();
    }

    /** NOTE: a parte sem a de fora é outro problema: a de fora falta. */
    private List<String> detachedParts() {
      List<List<String>> paths = paths();
      List<String> detached = new ArrayList<>();
      List<String> open = List.of();
      for (Part part : parts) {
        List<String> outside = part.outside();
        if (paths.contains(outside) && !startsWith(open, outside)) {
          detached.add(part.path());
        } else {
          open = part.names();
        }
      }
      return detached;
    }

    private static boolean startsWith(List<String> names,
        List<String> prefix) {
      return names.size() >= prefix.size()
          && names.subList(0, prefix.size()).equals(prefix);
    }
  }

  /**
   * O campo da mensagem do processo que um elemento leva; o ponto no caminho
   * separa o campo de dentro de um objeto ou do item de uma lista.
   */
  public record Part(String path, ElementName element) {

    public Part {
      Objects.requireNonNull(path, "path");
      requireElement(element);
    }

    /** Os nomes do caminho, do campo da mensagem até o de dentro. */
    List<String> names() {
      return List.of(SEPARATOR.split(path, ALL_NAMES));
    }

    /** Os nomes do campo que envolve este; vazio no campo da mensagem. */
    private List<String> outside() {
      List<String> names = names();
      return names.subList(0, names.size() - 1);
    }
  }

  /** O detalhe de um {@code Fault} que devolve um erro do processo. */
  public record Fault(String errorRef, ElementName element) {

    public Fault {
      Objects.requireNonNull(errorRef, "errorRef");
      requireElement(element);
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

  /**
   * Cada nível tem o seu elemento: o do objeto envolve os dos campos dele, e o
   * da lista se repete em cada item. O de fora vem antes dos de dentro.
   */
  @Override
  public List<List<String>> placesOf(List<ItemField> fields) {
    List<List<String>> places = new ArrayList<>();
    for (ItemField field : fields) {
      places.add(List.of(field.name()));
      for (List<String> inside : placesOf(insideOf(field))) {
        places.add(Stream.concat(Stream.of(field.name()), inside.stream())
            .toList());
      }
    }
    return places;
  }

  /** O mesmo vínculo, só com as partes dos campos dados. */
  public SoapBinding carrying(List<ItemField> fieldsIn,
      List<ItemField> fieldsOut) {
    return new SoapBinding(version, action, input.onlyWith(placesOf(fieldsIn)),
        output == null ? null : output.onlyWith(placesOf(fieldsOut)), faults);
  }

  private static void requireElement(ElementName element) {
    Objects.requireNonNull(element, "element");
  }

  private static List<ItemField> insideOf(ItemField field) {
    return switch (field) {
      case ActivityField simple -> List.of();
      case ObjectField object -> object.fields();
      case ListField list -> switch (list.item()) {
        case ListField.SimpleItem simple -> List.of();
        case ListField.ObjectItem(List<ItemField> fields) -> fields;
      };
    };
  }

  /**
   * Os caminhos de dentro que não vêm logo depois do de fora, onde o elemento
   * que os envolve já estaria fechado.
   */
  public Set<String> detachedParts() {
    Set<String> detached = new LinkedHashSet<>(input.detachedParts());
    if (output != null) {
      detached.addAll(output.detachedParts());
    }
    return detached;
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
