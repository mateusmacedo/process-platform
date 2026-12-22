package dev.processplatform.access.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.AccessError.Code;

class ProfileTest {

  @Test
  void aNewPersonKeepsTheTrimmedNameAndEmail() {
    Profile profile = Profile.forNewPerson(" Bia Lima ", " bia@example.com ");

    assertEquals(new Profile("Bia Lima", "bia@example.com"), profile);
  }

  @Test
  void aNewPersonNeedsAValidNameAndEmail() {
    assertInvalid(null, "bia@example.com");
    assertInvalid("  ", "bia@example.com");
    assertInvalid("x".repeat(Profile.MAX_NAME_LENGTH + 1), "bia@example.com");
    assertInvalid("Bia", null);
    assertInvalid("Bia", "bia");
    assertInvalid("Bia", "bia@example");
    assertInvalid("Bia", "a@b@example.com");
    assertInvalid("Bia", "bia lima@example.com");
    assertInvalid("Bia", "x".repeat(Profile.MAX_EMAIL_LENGTH) + "@example.com");
  }

  private static void assertInvalid(String name, String email) {
    AccessError refused = assertThrows(AccessError.class,
        () -> Profile.forNewPerson(name, email));

    assertEquals(Code.INVALID_INPUT, refused.code());
  }
}
