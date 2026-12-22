package dev.processplatform.board.adapters.in.rest;

import java.util.Base64;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import dev.processplatform.board.core.BoardError;
import dev.processplatform.board.core.domain.model.Attachment;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * O arquivo anexado ao cartão: o nome, o tipo de mídia (sem ele, o arquivo é
 * {@code application/octet-stream}) e o conteúdo em base64, de até 500 KB
 * depois de decodificado.
 */
public record AttachmentFileRequest(
    @NotBlank @Size(max = Attachment.NAME_MAX_LENGTH) String name,
    @Size(max = 255) String mediaType,
    @NotNull @Schema(format = "byte",
        description = "O conteúdo do arquivo em base64") String content) {

  byte[] bytes() {
    try {
      return Base64.getDecoder().decode(content);
    } catch (IllegalArgumentException notBase64) {
      throw BoardError
          .invalidInput("O conteúdo do anexo precisa estar em base64");
    }
  }
}
