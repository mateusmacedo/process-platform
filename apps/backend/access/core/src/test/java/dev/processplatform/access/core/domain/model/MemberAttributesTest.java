package dev.processplatform.access.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.access.core.AccessError;
import dev.processplatform.access.core.AccessError.Code;

class MemberAttributesTest {

  private static AccessError refusalOf(Map<String, String> values) {
    AccessError refused = assertThrows(AccessError.class,
        () -> new MemberAttributes(values));
    assertEquals(Code.INVALID_INPUT, refused.code());
    return refused;
  }

  private static Map<String, String> numbered(int howMany) {
    Map<String, String> values = new HashMap<>();
    for (int index = 0; index < howMany; index++) {
      values.put("chave_" + index, "valor");
    }
    return values;
  }

  @Test
  void keepsTheValuesTrimmedInTheOrderOfTheKeys() {
    MemberAttributes attributes = new MemberAttributes(
        Map.of("regiao", " Sul ", "filial", "Curitiba"));

    assertEquals(List.of("filial", "regiao"),
        List.copyOf(attributes.values().keySet()));
    assertEquals("Sul", attributes.values().get("regiao"));
  }

  @Test
  void startsWithoutAttributes() {
    assertTrue(MemberAttributes.none().values().isEmpty());
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"", "Regiao", "região", "1regiao", "_regiao",
      "centro de custo", "regiao\n",
      "a12345678901234567890123456789012345678901"})
  void refusesAKeyOutOfTheFormat(String key) {
    refusalOf(Collections.singletonMap(key, "Sul"));
  }

  @Test
  void acceptsTheLongestKey() {
    String longest = "a".repeat(40);

    assertEquals(Set.of(longest),
        new MemberAttributes(Map.of(longest, "Sul")).values().keySet());
  }

  @ParameterizedTest
  @NullSource
  @ValueSource(strings = {"", "  "})
  void refusesAnAttributeWithoutValueNamingTheKey(String value) {
    AccessError refused = refusalOf(
        Collections.singletonMap("regiao", value));

    assertTrue(refused.getMessage().contains("regiao"));
  }

  @Test
  void refusesAValueOverTheLimitWithoutRepeatingIt() {
    String value = "x".repeat(MemberAttributes.MAX_VALUE_LENGTH + 1);

    AccessError refused = refusalOf(Map.of("regiao", value));

    assertTrue(refused.getMessage().contains("regiao"));
    assertFalse(refused.getMessage().contains("xxx"));
  }

  @Test
  void limitsHowManyAttributesAMemberHas() {
    assertEquals(MemberAttributes.MAX_ATTRIBUTES,
        new MemberAttributes(numbered(MemberAttributes.MAX_ATTRIBUTES))
            .values().size());
    refusalOf(numbered(MemberAttributes.MAX_ATTRIBUTES + 1));
  }

  @Test
  void tellsTheKeysThatCameLeftOrChanged() {
    MemberAttributes before = new MemberAttributes(
        Map.of("regiao", "Sul", "filial", "Curitiba", "turno", "manha"));
    MemberAttributes after = new MemberAttributes(
        Map.of("regiao", "Norte", "turno", "manha", "alcada", "2"));

    assertEquals(List.of("alcada", "filial", "regiao"),
        List.copyOf(after.changedSince(before)));
    assertEquals(Set.of(), after.changedSince(after));
  }
}
