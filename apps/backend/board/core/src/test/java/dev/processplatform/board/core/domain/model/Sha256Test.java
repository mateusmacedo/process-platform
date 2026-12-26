package dev.processplatform.board.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

class Sha256Test {

  @Test
  void digestsTheTextInHexadecimal() {
    assertEquals(
        "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
        Sha256.of("abc"));
  }

  @Test
  void tellsOneTextFromAnother() {
    assertNotEquals(Sha256.of("b-1/purchases/1"),
        Sha256.of("b-1/purchases/2"));
  }
}
