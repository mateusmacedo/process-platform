package dev.processplatform.board.adapters.in.rest;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ContentDispositionTest {

  @Test
  void namesTheFileInAsciiAndInUtf8() {
    assertEquals("attachment; filename=\"or_amento final.pdf\";"
        + " filename*=UTF-8''or%C3%A7amento%20final.pdf",
        ContentDisposition.attachment("orçamento final.pdf"));
  }

  @Test
  void keepsQuotesAndBackslashesOutOfTheAsciiName() {
    assertEquals("attachment; filename=\"_a_b_*.txt\";"
        + " filename*=UTF-8''%22a%5Cb%22%2A.txt",
        ContentDisposition.attachment("\"a\\b\"*.txt"));
  }

  @Test
  void replacesControlCharactersInTheAsciiName() {
    assertEquals("attachment; filename=\"a_b.txt\"; filename*=UTF-8''a%09b.txt",
        ContentDisposition.attachment("a\tb.txt"));
  }
}
