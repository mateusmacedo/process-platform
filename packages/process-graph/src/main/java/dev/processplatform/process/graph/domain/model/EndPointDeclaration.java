package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * O ponto de acesso de um serviço, o {@code EndPoint} do BPMN: um elemento
 * raiz sem conteúdo próprio, que cada ferramenta estende. Aqui ele diz qual
 * conexão do workspace serve o contrato importado.
 *
 * <p>
 * NOTE: só o id, a documentação e as extensões são do BPMN. {@code name} e
 * {@code connectionId} são da plataforma e podem faltar ({@code null}); o
 * endereço e o segredo ficam na conexão, e nunca aqui.
 */
public record EndPointDeclaration(String id, String name, String connectionId,
    List<Documentation> documentation, Map<String, Object> extensionElements)
    implements
      BaseElement {

  public EndPointDeclaration {
    Objects.requireNonNull(id, "id");
    documentation = List.copyOf(documentation);
    extensionElements = Extensions.copy(extensionElements);
  }

  /** A conexão escolhida, vazia enquanto ninguém escolheu uma. */
  public Optional<String> connection() {
    return Optional.ofNullable(RunStep.filled(connectionId));
  }
}
