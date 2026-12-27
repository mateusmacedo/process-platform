package dev.processplatform.process.adapters.out.contract;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.core.domain.model.ContractFile;
import dev.processplatform.process.core.domain.model.ContractProposal;
import dev.processplatform.process.core.domain.model.InvalidContract;
import dev.processplatform.process.document.InvalidSchema;
import dev.processplatform.process.graph.domain.model.ItemField;
import dev.processplatform.process.graph.domain.model.SchemaConversion;
import dev.processplatform.process.graph.domain.model.ServiceContract;

/**
 * Lê um JSON de exemplo, como o corpo que um sistema de fora manda: dele sai
 * uma mensagem com a estrutura, sem operação nenhuma.
 */
final class JsonExampleContracts {

  /** O nome do formato na origem da proposta. */
  static final String FORMAT = "json-example";

  private static final Pattern EXTENSION = Pattern.compile("\\.json$",
      Pattern.CASE_INSENSITIVE);

  private JsonExampleContracts() {
  }

  static ContractProposal propose(ContractFile file) {
    JsonNode example = ContractText
        .parseJson(ContractText.trimmed(file.content()));
    if (!example.isObject() || example.isEmpty()) {
      throw new InvalidContract(InvalidContract.Code.FORMAT_UNKNOWN,
          "O exemplo precisa ser um objeto JSON com ao menos um campo.");
    }
    ServiceContract.Source source = ContractNames.source(FORMAT, file,
        EXTENSION.matcher(file.name()).replaceFirst(""), null);
    OperationNotices notices = new OperationNotices("");
    ContractDeclarations declarations = new ContractDeclarations();
    declarations.addMessage(source.title(), fieldsOf(example, notices));
    notices.add(OperationNotices.VALUE_DROPPED,
        "Do exemplo só entraram os nomes e os tipos dos campos; nenhum valor"
            + " foi guardado.");
    return new ContractProposal(source, declarations.ofMessages(),
        notices.found(), new ContractProposal.Counts(0, 0, 0));
  }

  private static List<ItemField> fieldsOf(JsonNode example,
      OperationNotices notices) {
    try {
      return converted(example, notices);
    } catch (InvalidSchema | OperationRefused tooLarge) {
      throw new InvalidContract(InvalidContract.Code.NOT_READABLE,
          tooLarge.getMessage());
    }
  }

  private static List<ItemField> converted(JsonNode example,
      OperationNotices notices) {
    CallFields fields = new CallFields(example);
    fields.addBody(new ServiceOperation.Payload(ServiceOperation.JSON, false,
        JsonExampleSchema.of(example)), "valor");
    SchemaConversion conversion = fields.convert();
    notices.addOmitted(conversion, fields);
    List<ItemField> carried = List.copyOf(conversion.structure().fields());
    Set<String> names = carried.stream().map(ItemField::name)
        .collect(Collectors.toSet());
    fields.slots().stream().filter(slot -> names.contains(slot.field()))
        .forEach(notices::addRenamed);
    return carried;
  }
}
