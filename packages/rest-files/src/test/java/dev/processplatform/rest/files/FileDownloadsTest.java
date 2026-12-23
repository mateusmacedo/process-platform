package dev.processplatform.rest.files;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;

import org.jboss.resteasy.reactive.RestResponse;
import org.junit.jupiter.api.Test;

class FileDownloadsTest {

  @Test
  void repliesAsAnAttachmentThatTheBrowserNeitherSniffsNorStores() {
    byte[] content = {1, 2};

    RestResponse<byte[]> response = FileDownloads.attachment("a.pdf", content);

    assertArrayEquals(content, response.getEntity());
    assertEquals("application/octet-stream",
        response.getMediaType().toString());
    assertTrue(response.getHeaderString("Content-Disposition")
        .startsWith("attachment; filename=\"a.pdf\""));
    assertEquals("nosniff",
        response.getHeaderString("X-Content-Type-Options"));
    assertEquals("no-store", response.getHeaderString("Cache-Control"));
  }

  @Test
  void readsBase64AndRefusesAnythingElse() {
    assertArrayEquals(new byte[]{1, 2},
        Base64Content.decode("AQI=").orElseThrow());
    assertEquals(Optional.empty(), Base64Content.decode("não é base64"));
  }
}
