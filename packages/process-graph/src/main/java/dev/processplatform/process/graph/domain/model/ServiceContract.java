package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * O contrato de serviço importado de um arquivo, para onde aponta o
 * {@code implementationRef} da interface: de onde veio, o ponto de acesso que o
 * serve e um vínculo por operação.
 *
 * <p>
 * NOTE: {@code endPointRef} é exatamente um e fica vazio só no rascunho em que
 * ninguém o escolheu ainda.
 *
 * <p>
 * WHY: o contrato não é um elemento do BPMN e não aceita documentação nem
 * extensões: a extensão é conteúdo livre, e nela caberia o segredo que o
 * vínculo não pode guardar.
 */
public record ServiceContract(String id, String name, Source source,
    String endPointRef, List<ServiceBinding> bindings) implements BaseElement {

  /**
   * De onde o contrato veio, para a tela dizer: o formato, o título e a versão
   * escritos no arquivo. O arquivo e o endereço do servidor não são guardados.
   *
   * <p>
   * NOTE: {@code title} e {@code version} faltam ({@code null}) no arquivo que
   * não os traz.
   */
  public record Source(String format, String title, String version) {

    public Source {
      Objects.requireNonNull(format, "format");
    }
  }

  public ServiceContract {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(source, "source");
    Objects.requireNonNull(endPointRef, "endPointRef");
    bindings = List.copyOf(bindings);
  }

  /** O vínculo que a operação aponta, quando ele é deste contrato. */
  public Optional<ServiceBinding> bindingOf(OperationDeclaration operation) {
    return bindings.stream()
        .filter(binding -> binding.id().equals(operation.implementationRef()))
        .findFirst();
  }

  @Override
  public List<Documentation> documentation() {
    return List.of();
  }

  @Override
  public Map<String, Object> extensionElements() {
    return Map.of();
  }
}
