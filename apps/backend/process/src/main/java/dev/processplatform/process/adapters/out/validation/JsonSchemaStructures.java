package dev.processplatform.process.adapters.out.validation;

import dev.processplatform.process.core.ProcessError;
import dev.processplatform.process.core.domain.port.out.SchemaConverter;
import dev.processplatform.process.document.InvalidSchema;
import dev.processplatform.process.document.JsonSchemaConverter;
import dev.processplatform.process.graph.domain.model.SchemaConversion;
import jakarta.enterprise.context.ApplicationScoped;

/** A conversão de JSON Schema da lib {@code process-document}. */
@ApplicationScoped
public class JsonSchemaStructures implements SchemaConverter {

  @Override
  public SchemaConversion convert(String schema) {
    try {
      return JsonSchemaConverter.convert(schema);
    } catch (InvalidSchema refused) {
      throw ProcessError.invalidInput(refused.getMessage());
    }
  }
}
