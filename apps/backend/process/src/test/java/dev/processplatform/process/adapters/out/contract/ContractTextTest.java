package dev.processplatform.process.adapters.out.contract;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.process.core.domain.model.InvalidContract;

class ContractTextTest {

  private static InvalidContract refusalOf(String text) {
    return assertThrows(InvalidContract.class, () -> ContractText.parse(text));
  }

  private static String nested(int levels) {
    return "[".repeat(levels) + "]".repeat(levels);
  }

  @Test
  void readsTheSameTreeFromJsonAndFromYaml() {
    assertEquals(ContractText.parse("{\"a\": {\"b\": [1, \"x\"]}}"),
        ContractText.parse("a:\n  b: [1, x]"));
  }

  @Test
  void trimsTheByteOrderMark() {
    assertEquals("{}", ContractText.trimmed("\uFEFF {} \n"));
  }

  @Test
  void opensTheRepeatedAnchor() {
    assertEquals(1, ContractText.parse("a: &x {k: 1}\nb: *x").at("/b/k")
        .asInt());
  }

  /** WHY: poucas linhas como estas abrem em milhões de itens. */
  @Test
  void refusesTheAnchorsThatMultiplyTheFile() {
    String repeated = "base: &b [" + "x, ".repeat(999) + "x]\nall:"
        + "\n  - *b".repeat(500);

    InvalidContract refused = refusalOf(repeated);

    assertEquals(InvalidContract.Code.NOT_READABLE, refused.code());
    assertTrue(refused.getMessage().contains("demais"), refused::getMessage);
  }

  @ParameterizedTest
  @ValueSource(strings = {
      "a: &a [x]\nb: &b [*a]\nc: *b",
      "a: &a {k: 1}\nb: &b {in: {deep: *a}}\nc: [*b]",
      "a: &a {k: 1}\nb: &b {<<: *a, j: 2}\nc: {<<: *b}"})
  void refusesTheAnchorThatRepeatsAnother(String nested) {
    InvalidContract refused = refusalOf(nested);

    assertEquals(InvalidContract.Code.NOT_READABLE, refused.code());
    assertTrue(refused.getMessage().startsWith("A linha 3 "),
        refused::getMessage);
  }

  @Test
  void opensTheAnchorThatUsesAnotherWithoutBeingRepeated() {
    assertEquals(
        ContractText.parse("{\"a\": [1], \"b\": [[1], [1]], \"c\": [1]}"),
        ContractText.parse("a: &a [1]\nb: &b [*a, *a]\nc: *a"));
  }

  @Test
  void refusesTheFileThatIsTooDeep() {
    assertEquals(InvalidContract.Code.NOT_READABLE,
        refusalOf(nested(101)).code());
    assertEquals(InvalidContract.Code.NOT_READABLE,
        refusalOf("a: " + nested(101)).code());
  }

  @Test
  void readsTheFileAtTheDepthLimit() {
    assertTrue(ContractText.parse(nested(100)).isArray());
  }

  @Test
  void refusesTheFileWithTooManyItems() {
    String items = "[" + "0,".repeat(400_000) + "0]";

    assertTrue(refusalOf(items).getMessage().contains("demais"));
  }

  @ParameterizedTest
  @ValueSource(strings = {"{\"s3gr3d0\": ", "s3gr3d0: [a", "a: *s3gr3d0",
      "a: 1\n---\ns3gr3d0: 2", "{} s3gr3d0"})
  void refusesTheBrokenFileWithoutRepeatingIt(String text) {
    InvalidContract refused = refusalOf(text);

    assertEquals(InvalidContract.Code.NOT_READABLE, refused.code());
    assertFalse(refused.getMessage().contains("s3gr3d0"),
        refused::getMessage);
    assertNull(refused.getCause());
  }

  @Test
  void saysWhereTheFileIsBroken() {
    assertTrue(refusalOf("{\n\"a\": ?}").getMessage().contains("linha 2"));
  }
}
