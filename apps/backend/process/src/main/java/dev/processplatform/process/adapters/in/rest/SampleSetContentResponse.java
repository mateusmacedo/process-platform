package dev.processplatform.process.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.enums.SchemaType;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import dev.processplatform.process.core.domain.model.SampleSet;
import dev.processplatform.process.core.domain.model.StoredSampleSet;

/** Um conjunto de exemplo com os valores, para a simulação enviar. */
public record SampleSetContentResponse(String sampleSetId, String name,
    String author, String updatedAt, String expiresAt, long revision,
    @JsonInclude(JsonInclude.Include.NON_NULL) JsonNode start, JsonNode input,
    @Schema(type = SchemaType.ARRAY,
        implementation = JsonNode.class) JsonNode answers) {

  static SampleSetContentResponse of(StoredSampleSet stored) {
    SampleSet set = stored.set();
    JsonNode content = ProcessDocuments.toJson(stored.content());
    return new SampleSetContentResponse(set.id().value(), set.name(),
        set.author().value(), set.updatedAt().toString(),
        set.expiresAt().toString(), set.revision(), content.get("start"),
        content.get("input"), content.get("answers"));
  }
}
