package dev.processplatform.integration.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.processplatform.integration.core.domain.model.WebhookEvent;
import java.util.Arrays;
import java.util.List;
import org.eclipse.microprofile.openapi.annotations.media.Schema;
import org.junit.jupiter.api.Test;

class WebhookEventNameTest {

  @Test
  void theContractListsEveryEventTheServiceKnows() {
    List<String> known = Arrays.stream(WebhookEvent.values())
        .map(WebhookEvent::value).toList();

    List<String> listed = List.of(
        WebhookEventName.class.getAnnotation(Schema.class).enumeration());

    assertEquals(known, listed);
  }
}
