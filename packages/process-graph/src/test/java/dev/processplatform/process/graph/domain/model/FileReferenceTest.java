package dev.processplatform.process.graph.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class FileReferenceTest {

  private static final FileReference CONTRACT = new FileReference("f-1",
      "t-1", "contrato.pdf", "application/pdf", 1500);

  private static Map<String, Object> with(String member, Object value) {
    Map<String, Object> members = new HashMap<>(CONTRACT.toValue());
    members.put(member, value);
    return members;
  }

  @Test
  void readsBackWhatItWrites() {
    assertEquals(Optional.of(CONTRACT),
        FileReference.of(CONTRACT.toValue()));
    assertEquals(Optional.of(CONTRACT),
        FileReference.of(with("size", 1500.0)));
  }

  @Test
  void isNotAnyOtherValue() {
    Map<String, Object> withoutSize = new HashMap<>(CONTRACT.toValue());
    withoutSize.remove("size");
    for (Object other : Arrays.asList(null, "f-1", List.of(), Map.of(),
        withoutSize, with("bucket", "b"), with("fileId", " "),
        with("taskId", 1), with("name", null), with("mediaType", ""),
        with("size", "1500"), with("size", 0), with("size", 1.5),
        with("size", FileRules.MAX_BYTES + 1))) {
      assertEquals(Optional.empty(), FileReference.of(other));
    }
  }
}
