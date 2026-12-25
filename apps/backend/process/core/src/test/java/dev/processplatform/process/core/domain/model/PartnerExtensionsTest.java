package dev.processplatform.process.core.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import dev.processplatform.process.core.ProcessError;

class PartnerExtensionsTest {

  private static Map<String, Object> freeForm() {
    Map<String, Object> address = new LinkedHashMap<>();
    address.put("cidade", "Recife");
    address.put("complemento", null);
    Map<String, Object> values = new LinkedHashMap<>();
    values.put("cnpj", "00.000.000/0001-00");
    values.put("filiais", 3);
    values.put("limite", 1.5);
    values.put("ativo", true);
    values.put("contatos", Arrays.asList("ana@example.com", null, 7));
    values.put("endereco", address);
    return values;
  }

  @Test
  void keepsEveryKindOfValueInTheGivenOrder() {
    PartnerExtensions extensions = PartnerExtensions.of(freeForm());

    assertEquals(freeForm(), extensions.values());
    assertEquals(List.copyOf(freeForm().keySet()),
        List.copyOf(extensions.values().keySet()));
  }

  @Test
  void doesNotFollowChangesMadeToTheReceivedObject() {
    Map<String, Object> received = freeForm();
    List<Object> contacts = new ArrayList<>(List.of("ana@example.com"));
    received.put("contatos", contacts);
    PartnerExtensions extensions = PartnerExtensions.of(received);

    contacts.add("bia@example.com");
    received.put("cnpj", "outro");

    assertEquals(List.of("ana@example.com"),
        extensions.values().get("contatos"));
    assertEquals("00.000.000/0001-00", extensions.values().get("cnpj"));
  }

  @Test
  void refusesChangesToTheKeptValues() {
    Map<String, Object> values = PartnerExtensions.of(freeForm()).values();

    assertThrows(UnsupportedOperationException.class,
        () -> values.put("novo", 1));
  }

  @Test
  void readsAMissingObjectAsNoExtension() {
    assertSame(PartnerExtensions.none(), PartnerExtensions.of(null));
    assertEquals(PartnerExtensions.none(), PartnerExtensions.of(Map.of()));
    assertEquals(Map.of(), PartnerExtensions.none().values());
  }

  @Test
  void refusesExtensionsAboveTheLimit() {
    Map<String, Object> tooLong = Map.of("texto",
        "a".repeat(PartnerExtensions.MAX_SIZE));

    ProcessError refused = assertThrows(ProcessError.class,
        () -> PartnerExtensions.of(tooLong));

    assertEquals(ProcessError.Code.INVALID_INPUT, refused.code());
  }

  @Test
  void countsEmptyValuesInTheLimit() {
    List<Object> empties = new ArrayList<>();
    for (int index = 0; index < PartnerExtensions.MAX_SIZE; index++) {
      empties.add(List.of());
    }
    Map<String, Object> tooMany = Map.of("vazios", empties);

    assertThrows(ProcessError.class, () -> PartnerExtensions.of(tooMany));
  }
}
