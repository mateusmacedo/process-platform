package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Como uma operação do processo vira uma chamada do serviço, para onde aponta o
 * {@code implementationRef} da operação: o lugar e o nome de cada campo no
 * transporte.
 *
 * <p>
 * NOTE: {@code sourceKey} é a chave da operação no arquivo de origem; serve à
 * reimportação, e nunca à execução.
 *
 * <p>
 * INVARIANT: o vínculo guarda nome e lugar, e nunca um valor: não há onde
 * gravar um segredo, um exemplo ou um valor padrão do arquivo importado.
 */
public record ServiceBinding(String id, String sourceKey, Transport transport)
    implements
      BaseElement {

  /**
   * O que muda de um transporte para o outro, com o que os dois respondem do
   * mesmo jeito a quem confere o vínculo contra a operação.
   */
  public sealed interface Transport permits HttpBinding, SoapBinding {

    /** O nome do transporte, como o documento o grava. */
    String value();

    /** O nome da atividade do catálogo que fala este transporte. */
    String activityName();

    /**
     * Os campos da mensagem de entrada que têm lugar na chamada, cada um pelos
     * nomes a seguir por dentro da estrutura dela.
     */
    List<List<String>> inputPaths();

    /** Os da mensagem de saída que têm lugar na resposta, do mesmo jeito. */
    List<List<String>> outputPaths();

    /**
     * Os caminhos que os campos de uma mensagem ocupam neste transporte, do
     * mesmo jeito: cada um deles precisa de um lugar no vínculo.
     */
    List<List<String>> placesOf(List<ItemField> fields);

    /** Os erros do processo que uma resposta de falha devolve. */
    List<String> errorRefs();

    /** As respostas de falha ligadas a mais de um erro, como a tela as diz. */
    Set<String> repeatedFaults();
  }

  public ServiceBinding {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(sourceKey, "sourceKey");
    Objects.requireNonNull(transport, "transport");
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
