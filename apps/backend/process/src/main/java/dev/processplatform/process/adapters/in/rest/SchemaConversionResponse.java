package dev.processplatform.process.adapters.in.rest;

import java.util.List;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.document.StructureWriter;
import dev.processplatform.process.graph.domain.model.SchemaConversion;
import dev.processplatform.process.graph.domain.model.SchemaOmission;

/**
 * O que saiu do arquivo: {@code structure} já no formato do documento, se ele
 * descreve uma lista de objetos, a descrição da raiz e o que não coube.
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record SchemaConversionResponse(JsonNode structure, boolean collection,
    @Schema(nullable = true) String description, List<Omission> omissions) {

  /** Um ponto que não coube; {@code path} vazio é a raiz do arquivo. */
  public record Omission(String code, String path, String message) {

    static Omission of(SchemaOmission omission) {
      return new Omission(omission.code(), omission.path(),
          omission.message());
    }
  }

  static SchemaConversionResponse of(SchemaConversion conversion) {
    return new SchemaConversionResponse(
        StructureWriter.write(conversion.structure()),
        conversion.collection(), conversion.description(),
        conversion.omissions().stream().map(Omission::of).toList());
  }
}
