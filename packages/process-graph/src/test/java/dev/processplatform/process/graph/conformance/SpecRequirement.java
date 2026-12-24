package dev.processplatform.process.graph.conformance;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;

record SpecRequirement(String id, String part) {

  private static final String INDEX = "/conformance/requirements.tsv";
  private static final String COLUMN_SEPARATOR = "\t";

  static List<SpecRequirement> index() throws IOException {
    try (InputStream stream = SpecRequirement.class
        .getResourceAsStream(INDEX)) {
      Objects.requireNonNull(stream, INDEX);
      String text = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
      return text.lines()
          .skip(1)
          .filter(line -> !line.isBlank())
          .map(SpecRequirement::of)
          .toList();
    }
  }

  private static SpecRequirement of(String line) {
    String[] columns = line.split(COLUMN_SEPARATOR);
    return new SpecRequirement(columns[0], columns[1]);
  }
}
