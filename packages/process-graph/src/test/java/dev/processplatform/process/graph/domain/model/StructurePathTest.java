package dev.processplatform.process.graph.domain.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class StructurePathTest {

  private static final List<ItemField> ORDER = StructureGraphs.order()
      .fields();

  private static StructurePath read(String... names) {
    return StructurePath.of(ORDER, List.of(names));
  }

  @Test
  void followsTheObjectsUntilTheField() {
    StructurePath city = read("cliente", "endereco", "cidade");

    assertEquals("cidade", city.field().orElseThrow().name());
    assertEquals("cliente.endereco.cidade", city.read());
    assertEquals(Optional.of(StructureGraphs.customer()),
        read("cliente").field());
  }

  @Test
  void stopsAtTheFirstNameTheStructureDoesNotHave() {
    assertEquals(new StructurePath(Optional.empty(), "cliente.telefone"),
        read("cliente", "telefone", "ramal"));
    assertEquals(new StructurePath(Optional.empty(), "prazo"),
        read("prazo"));
  }

  @Test
  void aListAndASimpleFieldHaveNothingInside() {
    assertEquals(new StructurePath(Optional.empty(), "itens.sku"),
        read("itens", "sku"));
    assertEquals(new StructurePath(Optional.empty(), "numero.valor"),
        read("numero", "valor"));
    assertEquals(Optional.of(StructureGraphs.items()),
        read("itens").field());
  }
}
