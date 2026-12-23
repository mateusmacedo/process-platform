package dev.processplatform.task.adapters.in.rest;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.rest.files.Base64Content;
import dev.processplatform.task.core.TaskError;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/**
 * O arquivo enviado para um campo da tarefa: o campo, o nome e o conteúdo em
 * base64. O tipo de mídia sai da extensão do nome.
 */
public record TaskFileRequest(@NotBlank String fieldId, @NotNull String name,
    @NotNull @Schema(format = "byte",
        description = "O conteúdo do arquivo em base64") String content) {

  byte[] bytes() {
    return Base64Content.decode(content).orElseThrow(() -> TaskError
        .invalidInput("O conteúdo do arquivo precisa estar em base64"));
  }
}
