package dev.processplatform.assistance.persistence;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import dev.processplatform.assistance.core.RecordTooLarge;
import dev.processplatform.assistance.core.domain.model.SuggestionId;
import dev.processplatform.assistance.core.domain.model.WorkspaceId;
import dev.processplatform.outbox.LogContext;
import org.jboss.logging.Logger;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * O limite de 400 KB por item, conferido antes da escrita. Conta os nomes e os
 * valores em bytes, nos tipos que esta tabela usa: texto, número e booleano.
 */
final class ItemSize {

  private static final int LIMIT = 400 * 1024;
  private static final Logger LOG = Logger.getLogger(ItemSize.class);

  private ItemSize() {
  }

  static void require(Map<String, AttributeValue> attributes,
      WorkspaceId workspace, SuggestionId id) {
    long bytes = 0;
    for (Map.Entry<String, AttributeValue> attribute : attributes.entrySet()) {
      bytes += bytesOf(attribute.getKey()) + bytesOf(attribute.getValue());
    }
    if (bytes <= LIMIT) {
      return;
    }
    LOG.errorf("suggestion_record_too_large %s=%s %s=%s bytes=%d",
        LogContext.WORKSPACE_ID, workspace.value(), LogContext.SUGGESTION_ID,
        id.value(), bytes);
    throw new RecordTooLarge("o registro passa de 400 KB: " + bytes + " bytes");
  }

  private static long bytesOf(AttributeValue value) {
    if (value.s() != null) {
      return bytesOf(value.s());
    }
    return value.n() != null ? value.n().length() : 1;
  }

  private static long bytesOf(String text) {
    return text.getBytes(StandardCharsets.UTF_8).length;
  }
}
