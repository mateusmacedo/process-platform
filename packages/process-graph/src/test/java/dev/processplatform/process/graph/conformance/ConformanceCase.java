package dev.processplatform.process.graph.conformance;

import java.util.Objects;

import org.junit.jupiter.api.function.Executable;

record ConformanceCase(String requirementId, String title, Executable body) {

  ConformanceCase {
    Objects.requireNonNull(requirementId, "requirementId");
    Objects.requireNonNull(title, "title");
    Objects.requireNonNull(body, "body");
  }

  String displayName() {
    return requirementId + " " + title;
  }
}
