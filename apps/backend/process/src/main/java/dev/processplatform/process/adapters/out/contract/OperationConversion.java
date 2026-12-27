package dev.processplatform.process.adapters.out.contract;

import static dev.processplatform.process.adapters.out.contract.OperationNotices.quoted;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.core.domain.model.ContractNotice;
import dev.processplatform.process.document.InvalidSchema;
import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.HttpBinding;
import dev.processplatform.process.graph.domain.model.ItemField;
import dev.processplatform.process.graph.domain.model.ListField;
import dev.processplatform.process.graph.domain.model.SchemaConversion;

/**
 * Converte as estruturas de uma operação e diz por que ela não pode ser
 * importada, quando a chamada nunca daria certo.
 */
final class OperationConversion {

  private static final String WHOLE_REQUEST = "corpo";
  private static final String WHOLE_RESPONSE = "resposta";

  /** O corpo de uma falha: {@code fields} vazio na que não descreve campos. */
  record ConvertedFailure(int status, String description,
      List<ItemField> fields) {
  }

  /** As estruturas da operação e o lugar de cada campo na chamada. */
  record Converted(List<ItemField> input, List<HttpBinding.InputField> places,
      List<ItemField> output, List<HttpBinding.OutputField> answers,
      List<ConvertedFailure> failures, List<ContractNotice> notices) {
  }

  private final ServiceOperation operation;
  private final JsonNode document;
  private final OperationNotices notices;
  private final List<ItemField> input = new ArrayList<>();
  private final List<HttpBinding.InputField> places = new ArrayList<>();
  private final List<ItemField> output = new ArrayList<>();
  private final List<HttpBinding.OutputField> answers = new ArrayList<>();

  private OperationConversion(ServiceOperation operation, JsonNode document) {
    this.operation = operation;
    this.document = document;
    this.notices = new OperationNotices(operation.sourceKey());
  }

  /** O motivo de a operação não poder ser importada, quando há um. */
  static Optional<String> refusalOf(ServiceOperation operation,
      JsonNode document) {
    try {
      new OperationConversion(operation, document).convertCall();
      return Optional.empty();
    } catch (OperationRefused refused) {
      return Optional.of(refused.getMessage());
    }
  }

  /**
   * As estruturas da operação.
   *
   * @throws OperationRefused
   *           na que não pode ser importada, com o mesmo motivo da lista
   */
  static Converted convert(ServiceOperation operation, JsonNode document) {
    return new OperationConversion(operation, document).convert();
  }

  private Converted convert() {
    convertCall();
    List<ConvertedFailure> failures = operation.failures().stream()
        .map(this::failure).toList();
    List<ContractNotice> all = new ArrayList<>(operation.notices());
    all.addAll(notices.found());
    return new Converted(input, places, output, answers, failures, all);
  }

  private void convertCall() {
    if (operation.refusal() != null) {
      throw new OperationRefused(operation.refusal());
    }
    try {
      convertInput();
      convertOutput();
    } catch (InvalidSchema refused) {
      throw new OperationRefused(refused.getMessage());
    }
  }

  private void convertInput() {
    CallFields fields = new CallFields(document);
    operation.parameters().forEach(fields::add);
    if (operation.request() != null) {
      fields.addBody(operation.request(), WHOLE_REQUEST);
    }
    if (fields.isEmpty()) {
      return;
    }
    SchemaConversion conversion = converted(fields);
    Map<String, ItemField> carried = byName(conversion);
    RequiredFields required = new RequiredFields(document,
        conversion.omissions());
    for (CallFields.Slot slot : fields.slots()) {
      ItemField field = carried.get(slot.field());
      if (slot.required()) {
        required.requireCarried(slot, field);
      }
      if (field != null && fits(slot, field)) {
        input.add(asCalled(slot, field));
        places.add(new HttpBinding.InputField(slot.field(), slot.place(),
            slot.name()));
        notices.addRenamed(slot);
      }
    }
  }

  private void convertOutput() {
    if (operation.response() == null) {
      return;
    }
    CallFields fields = new CallFields(document);
    fields.addBody(operation.response(), WHOLE_RESPONSE);
    Map<String, ItemField> carried = byName(converted(fields));
    for (CallFields.Slot slot : fields.slots()) {
      ItemField field = carried.get(slot.field());
      if (field != null) {
        output.add(field);
        answers.add(new HttpBinding.OutputField(slot.field(), slot.name()));
        notices.addRenamed(slot);
      }
    }
  }

  private SchemaConversion converted(CallFields fields) {
    SchemaConversion conversion = fields.convert();
    notices.addOmitted(conversion, fields);
    return conversion;
  }

  private ConvertedFailure failure(ServiceOperation.Failure failure) {
    List<ItemField> fields = failure.schema() == null
        ? List.of()
        : fieldsOf(failure.schema());
    if (!fields.isEmpty()) {
      notices.addTo(Integer.toString(failure.status()),
          OperationNotices.STRUCTURE_NOT_CARRIED,
          "O processo recebe o código do erro, e não o corpo da resposta "
              + failure.status() + ".");
    }
    return new ConvertedFailure(failure.status(), failure.description(),
        fields);
  }

  /**
   * NOTE: o corpo da falha só documenta o erro. O que não dá para converter
   * dele não recusa a operação nem vira aviso, porque nada do corpo chega ao
   * processo.
   */
  private List<ItemField> fieldsOf(JsonNode schema) {
    try {
      return SchemaParts.of(schema, document).declaredFields().isEmpty()
          ? List.of()
          : convertedBody(schema);
    } catch (OperationRefused | InvalidSchema unreadable) {
      return List.of();
    }
  }

  private List<ItemField> convertedBody(JsonNode schema) {
    CallFields fields = new CallFields(document);
    fields.addBody(
        new ServiceOperation.Payload(ServiceOperation.JSON, false, schema),
        WHOLE_RESPONSE);
    return List.copyOf(fields.convert().structure().fields());
  }

  /**
   * WHY: fora do corpo em JSON, a chamada leva um texto por campo ou repete o
   * nome dele para cada valor de uma lista simples.
   */
  private boolean fits(CallFields.Slot slot, ItemField field) {
    boolean inJson = slot.place() == HttpBinding.Place.BODY
        && !operation.request().isForm();
    boolean repeated = slot.repeats() && isListOfValues(field);
    if (inJson || repeated || field instanceof ActivityField) {
      return true;
    }
    String subject = "O campo " + quoted(slot.field()) + " é um objeto ou uma"
        + " lista, e fora do corpo em JSON a chamada só leva lista de valores"
        + " simples, na consulta ou no formulário e com o nome repetido";
    if (slot.required()) {
      throw new OperationRefused(subject + ", e ele é obrigatório.");
    }
    notices.addTo(slot.field(), OperationNotices.PARAMETER_DROPPED,
        subject + "; ele ficou de fora.");
    return false;
  }

  /**
   * WHY: o caminho sempre precisa do valor, mesmo quando o tipo do campo aceita
   * nulo e o conversor o deixa opcional.
   */
  private static ItemField asCalled(CallFields.Slot slot, ItemField field) {
    if (slot.place() == HttpBinding.Place.PATH
        && field instanceof ActivityField simple) {
      return new ActivityField(simple.name(), simple.title(), simple.type(),
          true, simple.options());
    }
    return field;
  }

  private static boolean isListOfValues(ItemField field) {
    return field instanceof ListField list
        && list.item() instanceof ListField.SimpleItem;
  }

  private static Map<String, ItemField> byName(SchemaConversion conversion) {
    Map<String, ItemField> found = new HashMap<>();
    for (ItemField field : conversion.structure().fields()) {
      found.put(field.name(), field);
    }
    return found;
  }
}
