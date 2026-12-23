package dev.processplatform.task.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import org.junit.jupiter.api.Test;

class FileContentTest {

  @Test
  void isTheSameWhenTheBytesAreTheSame() {
    FileContent content = new FileContent(new byte[]{1, 2});

    assertEquals(new FileContent(new byte[]{1, 2}), content);
    assertEquals(new FileContent(new byte[]{1, 2}).hashCode(),
        content.hashCode());
    assertNotEquals(new FileContent(new byte[]{1, 3}), content);
    assertNotEquals(null, content);
  }

  @Test
  void doesNotFollowTheArrayItCameFrom() {
    byte[] bytes = {1, 2};
    FileContent content = new FileContent(bytes);

    bytes[0] = 9;
    content.bytes()[1] = 9;

    assertArrayEquals(new byte[]{1, 2}, content.bytes());
  }

  @Test
  void describesOnlyTheSize() {
    assertEquals("FileContent[size=2]",
        new FileContent(new byte[]{1, 2}).toString());
  }
}
