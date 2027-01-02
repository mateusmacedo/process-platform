package dev.processplatform.assistance.core.domain.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Uma atividade automática do catálogo de processos, só com o que a proposta
 * usa: como citá-la, para que serve e o que ela recebe.
 *
 * <p>
 * INVARIANT: a conexão que a atividade exige fica de fora, porque quem a
 * escolhe é a pessoa, e nada dela vai ao modelo (ADR 0065).
 *
 * @param ref
 *          o nome com a versão, como o bloco o guarda
 * @param guided
 *          se a entrada depende de uma operação que a pessoa escolhe no editor
 */
public record CatalogActivity(String ref, String title, String description,
    boolean guided, List<Input> inputs) {

  /** O tipo de entrada que só se preenche no editor: objeto ou lista. */
  public static final String STRUCTURED = "structured";

  private static final String GUIDED_KEY = "guided";

  public CatalogActivity {
    Objects.requireNonNull(ref, "ref");
    Objects.requireNonNull(title, "title");
    Objects.requireNonNull(description, "description");
    inputs = List.copyOf(inputs);
  }

  /** Um campo da entrada, com o tipo no vocabulário dos campos da etapa. */
  public record Input(String key, String title, String description,
      String type, boolean required, List<String> options) {

    public Input {
      Objects.requireNonNull(key, "key");
      Objects.requireNonNull(title, "title");
      Objects.requireNonNull(description, "description");
      Objects.requireNonNull(type, "type");
      options = List.copyOf(options);
    }

    boolean isWritable() {
      return !STRUCTURED.equals(type);
    }

    private Map<String, Object> toValues() {
      Map<String, Object> values = new LinkedHashMap<>();
      values.put(ContractFields.KEY, key);
      values.put(ContractFields.LABEL, title);
      values.put(ContractFields.DESCRIPTION, description);
      values.put(ContractFields.FIELD_TYPE, type);
      values.put(ContractFields.REQUIRED, required);
      values.put(ContractFields.OPTIONS, options);
      return values;
    }

    private static Input ofValues(ShapedObject values) {
      return new Input(values.text(ContractFields.KEY),
          values.text(ContractFields.LABEL),
          values.text(ContractFields.DESCRIPTION),
          values.text(ContractFields.FIELD_TYPE),
          values.flag(ContractFields.REQUIRED),
          values.texts(ContractFields.OPTIONS));
    }
  }

  Optional<Input> input(String key) {
    return inputs.stream().filter(input -> input.key().equals(key))
        .findFirst();
  }

  static Optional<CatalogActivity> find(List<CatalogActivity> catalog,
      String ref) {
    return catalog.stream().filter(activity -> activity.ref().equals(ref))
        .findFirst();
  }

  /** A atividade em valores comuns, para o modelo e para a tabela. */
  public Map<String, Object> toValues() {
    Map<String, Object> values = new LinkedHashMap<>();
    values.put(ContractFields.ACTIVITY, ref);
    values.put(ContractFields.LABEL, title);
    values.put(ContractFields.DESCRIPTION, description);
    values.put(GUIDED_KEY, guided);
    values.put(ContractFields.INPUTS,
        inputs.stream().<Object>map(Input::toValues).toList());
    return values;
  }

  public static CatalogActivity ofValues(Map<String, Object> written) {
    ShapedObject values = new ShapedObject(written);
    List<Input> inputs = new ArrayList<>();
    for (ShapedObject input : values.objects(ContractFields.INPUTS)) {
      inputs.add(Input.ofValues(input));
    }
    return new CatalogActivity(values.text(ContractFields.ACTIVITY),
        values.text(ContractFields.LABEL),
        values.text(ContractFields.DESCRIPTION), values.flag(GUIDED_KEY),
        inputs);
  }
}
