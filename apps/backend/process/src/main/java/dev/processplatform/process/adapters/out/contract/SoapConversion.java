package dev.processplatform.process.adapters.out.contract;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;

import dev.processplatform.process.core.domain.model.ContractNotice;
import dev.processplatform.process.document.InvalidSchema;
import dev.processplatform.process.graph.domain.model.ItemField;
import dev.processplatform.process.graph.domain.model.SchemaConversion;
import dev.processplatform.process.graph.domain.model.SoapBinding;

/**
 * Converte as estruturas de uma operação SOAP e diz por que ela não pode ser
 * importada, quando a chamada nunca daria certo.
 */
final class SoapConversion {

  /** NOTE: o esquema de cada elemento já sai aberto, sem referência. */
  private static final JsonNode NO_DOCUMENT = JsonNodeFactory.instance
      .objectNode();

  private final SoapOperation operation;
  private final SoapOperation.Content content;
  private final OperationNotices notices;

  SoapConversion(SoapOperation operation) {
    this.operation = operation;
    this.content = operation.content();
    this.notices = new OperationNotices(operation.sourceKey());
  }

  SoapCall convert() {
    XsdStructure.Read request = XsdStructure.read(content.request(),
        operation.schemas(), XsdStructure.Direction.REQUEST, notices);
    if (request.isValue()) {
      throw new OperationRefused("O pedido é um valor solto dentro do envelope,"
          + " e a chamada precisa de um elemento por campo.");
    }
    XsdStructure.Read response = response();
    SoapBinding.Message output = response == null
        ? null
        : new SoapBinding.Message(XsdStructure.nameOf(content.response()),
            response.parts());
    SoapBinding binding = new SoapBinding(operation.version(),
        operation.action(),
        new SoapBinding.Message(XsdStructure.nameOf(content.request()),
            request.parts()),
        output, List.of());
    List<ItemField> input = inputOf(request);
    List<ItemField> answered = response == null
        ? List.of()
        : outputOf(response);
    List<ProposedCall.DeclaredError> errors = content.faults().stream()
        .map(this::errorOf).toList();
    List<ContractNotice> found = new ArrayList<>(content.notices());
    found.addAll(notices.found());
    return new SoapCall(binding, input, answered, errors,
        content.faults().stream()
            .map(fault -> XsdStructure.nameOf(fault.element())).toList(),
        found);
  }

  private XsdStructure.Read response() {
    if (content.response() == null) {
      return null;
    }
    XsdStructure.Read response = XsdStructure.read(content.response(),
        operation.schemas(), XsdStructure.Direction.RESPONSE, notices);
    if (response.isValue()) {
      notices.add(OperationNotices.STRUCTURE_NOT_CARRIED,
          "A resposta é um valor solto dentro do envelope, que o processo não"
              + " recebe.");
    }
    return response;
  }

  private List<ItemField> inputOf(XsdStructure.Read request) {
    if (!request.hasFields()) {
      return List.of();
    }
    CallFields fields = fieldsOf(request);
    SchemaConversion conversion = converted(fields);
    Map<String, ItemField> carried = conversion.structure().fields().stream()
        .collect(Collectors.toMap(ItemField::name, Function.identity()));
    RequiredFields required = new RequiredFields(NO_DOCUMENT,
        conversion.omissions());
    fields.slots().stream().filter(CallFields.Slot::required).forEach(
        slot -> required.requireCarried(slot, carried.get(slot.field())));
    return List.copyOf(conversion.structure().fields());
  }

  private List<ItemField> outputOf(XsdStructure.Read response) {
    return response.hasFields()
        ? List.copyOf(converted(fieldsOf(response)).structure().fields())
        : List.of();
  }

  private static CallFields fieldsOf(XsdStructure.Read read) {
    CallFields fields = new CallFields(NO_DOCUMENT);
    fields.addBody(new ServiceOperation.Payload(ServiceOperation.JSON, true,
        read.schema()), "corpo");
    return fields;
  }

  private SchemaConversion converted(CallFields fields) {
    try {
      SchemaConversion conversion = fields.convert();
      notices.addOmitted(conversion, fields);
      return conversion;
    } catch (InvalidSchema refused) {
      throw new OperationRefused(refused.getMessage());
    }
  }

  private ProposedCall.DeclaredError errorOf(SoapOperation.Fault fault) {
    List<ItemField> fields = detailOf(fault);
    if (!fields.isEmpty()) {
      notices.addTo(fault.name(), OperationNotices.STRUCTURE_NOT_CARRIED,
          "O processo recebe o código do erro, e não o detalhe do erro "
              + OperationNotices.quoted(fault.name()) + ".");
    }
    return new ProposedCall.DeclaredError(fault.name(),
        ContractNames.errorCode(operation.name(), fault.name()), fault.name(),
        fields);
  }

  /**
   * NOTE: o detalhe só documenta o erro. O que não dá para ler dele não recusa
   * a operação nem vira aviso, porque nada do detalhe chega ao processo.
   */
  private List<ItemField> detailOf(SoapOperation.Fault fault) {
    try {
      XsdStructure.Read detail = XsdStructure.read(fault.element(),
          operation.schemas(), XsdStructure.Direction.RESPONSE,
          new OperationNotices(operation.sourceKey()));
      return detail.hasFields()
          ? List.copyOf(fieldsOf(detail).convert().structure().fields())
          : List.of();
    } catch (OperationRefused | InvalidSchema unreadable) {
      return List.of();
    }
  }
}
