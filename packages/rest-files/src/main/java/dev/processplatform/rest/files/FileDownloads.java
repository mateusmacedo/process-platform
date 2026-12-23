package dev.processplatform.rest.files;

import org.jboss.resteasy.reactive.RestResponse;

import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;

/**
 * A resposta que entrega um arquivo enviado por uma pessoa: sempre como anexo
 * de bytes, sem deixar o navegador adivinhar o tipo nem guardar a cópia.
 */
public final class FileDownloads {

  private static final String NO_SNIFFING = "X-Content-Type-Options";
  private static final String NO_STORE = "no-store";

  private FileDownloads() {
  }

  public static RestResponse<byte[]> attachment(String fileName,
      byte[] content) {
    return RestResponse.ResponseBuilder.ok(content)
        .type(MediaType.APPLICATION_OCTET_STREAM_TYPE)
        .header(HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment(fileName))
        .header(NO_SNIFFING, "nosniff")
        .header(HttpHeaders.CACHE_CONTROL, NO_STORE).build();
  }
}
