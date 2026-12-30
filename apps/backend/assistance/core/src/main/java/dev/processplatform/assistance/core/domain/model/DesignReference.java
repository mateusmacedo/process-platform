package dev.processplatform.assistance.core.domain.model;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * O item do desenho em que a explicação se apoia: um bloco, ou um ramo ou
 * campo dentro dele.
 */
public record DesignReference(Kind kind, String nodeId, String itemId) {

  public enum Kind {
    STEP("step"),
    BRANCH("branch"),
    FIELD("field");

    private final String value;

    Kind(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }

    static List<String> codes() {
      return Arrays.stream(values()).map(Kind::value).toList();
    }

    /** NOTE: só recebe código que a forma da resposta já conferiu. */
    static Kind of(String code) {
      return values()[codes().indexOf(code)];
    }
  }

  public DesignReference {
    Objects.requireNonNull(kind, "kind");
  }
}
