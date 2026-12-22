package dev.processplatform.run.worker.adapters.out.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

class ConnectionDocumentTest {

  private final ObjectMapper mapper = new ObjectMapper();

  @Test
  void readsTheRateAndTheAllowedRecipientDomainsOfTheProcess()
      throws JsonProcessingException {
    ConnectionDocument mail = mapper.readValue("""
        {"connectionId":"c-mail","workspaceId":"w-1","name":"SES",
         "type":"email","destination":"respostas@example.com","capacity":2,
         "ratePerMinute":30,"idempotencyHeader":null,"authHeader":null,
         "allowedRecipientDomains":["example.com","example.org"],
         "secretConfigured":false,"createdAt":"2026-12-13T10:00:00Z",
         "updatedAt":"2026-12-13T10:00:00Z","revision":1}
        """, ConnectionDocument.class);

    assertEquals(30, mail.ratePerMinute());
    assertEquals(List.of("example.com", "example.org"),
        mail.allowedRecipientDomains());
    assertEquals("respostas@example.com", mail.destination());
  }

  @Test
  void leavesTheRateAndTheDomainsMissingWhenTheProcessDoesNotSendThem()
      throws JsonProcessingException {
    ConnectionDocument erp = mapper.readValue("""
        {"connectionId":"c-erp","name":"ERP","type":"http",
         "destination":"https://erp.example.com","capacity":5,
         "secretConfigured":true}
        """, ConnectionDocument.class);

    assertNull(erp.ratePerMinute());
    assertNull(erp.allowedRecipientDomains());
  }
}
