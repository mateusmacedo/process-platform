package dev.processplatform.process.adapters.out.contract;

import static dev.processplatform.process.adapters.out.contract.Proposals.assertAccepted;
import static dev.processplatform.process.adapters.out.contract.Proposals.codesOf;
import static dev.processplatform.process.adapters.out.contract.Proposals.fieldsOf;
import static dev.processplatform.process.adapters.out.contract.Proposals.only;
import static dev.processplatform.process.adapters.out.contract.Proposals.propose;
import static dev.processplatform.process.adapters.out.contract.Proposals.requiredIn;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import dev.processplatform.process.core.domain.model.ContractFile;
import dev.processplatform.process.core.domain.model.ContractProposal;
import dev.processplatform.process.graph.domain.model.ActivityField;
import dev.processplatform.process.graph.domain.model.ItemField;
import dev.processplatform.process.graph.domain.model.ListField;
import dev.processplatform.process.graph.domain.model.SoapBinding;

class XsdStructureTest {

  private static final String INPUT = "item-in-1";
  private static final String OUTPUT = "item-out-1";
  private static final String SKU = "<xs:element name=\"sku\" type=\"xs:string\"/>";

  private static ContractProposal proposed(ContractFile file) {
    ContractProposal proposal = propose(file, Wsdls.KEY);
    assertAccepted(proposal);
    return proposal;
  }

  private static SoapBinding soapOf(ContractProposal proposal) {
    return (SoapBinding) proposal.declarations().serviceContracts().getFirst()
        .bindings().getFirst().transport();
  }

  private static List<String> pathsOf(SoapBinding.Message message) {
    return message.parts().stream().map(SoapBinding.Part::path).toList();
  }

  private static List<String> namesIn(ContractProposal proposal, String item) {
    return fieldsOf(proposal, item).stream().map(ItemField::name).toList();
  }

  private static String typeOf(ItemField field) {
    return ((ActivityField) field).type().name();
  }

  /** WHY: o serviço confere a ordem da sequência, e o formulário a muda. */
  @Test
  void keepsTheOrderOfTheSequenceInTheParts() {
    String many = IntStream.rangeClosed(1, 32).mapToObj(
        number -> "<xs:element name=\"c%d\" type=\"xs:string\" minOccurs=\"%d\"/>"
            .formatted(number, number > 30 ? 1 : 0))
        .collect(Collectors.joining());

    ContractProposal proposal = proposed(Wsdls.withFields(many));

    assertEquals(30, fieldsOf(proposal, INPUT).size());
    assertEquals(List.of("c31", "c32"), requiredIn(proposal, INPUT));
    List<String> expected = Stream
        .concat(IntStream.rangeClosed(1, 28).boxed(), Stream.of(31, 32))
        .map(number -> "c" + number).toList();
    assertEquals(expected, pathsOf(soapOf(proposal).input()));
  }

  /** WHY: só o elemento qualificado ou de fora leva o espaço de nomes. */
  @Test
  void keepsTheNamespaceOfEachElement() {
    ContractProposal proposal = proposed(Wsdls.withFields("""
        <xs:element name="solto" type="xs:string"/>
        <xs:element name="proprio" type="xs:string" form="qualified"/>
        <xs:element ref="l:Nota"/>
        """, "<xs:element name=\"Nota\" type=\"xs:string\"/>"));

    SoapBinding.Message input = soapOf(proposal).input();
    assertEquals(new SoapBinding.ElementName("Pedido", Wsdls.NAMESPACE),
        input.element());
    assertEquals(List.of(new SoapBinding.ElementName("solto", null),
        new SoapBinding.ElementName("proprio", Wsdls.NAMESPACE),
        new SoapBinding.ElementName("Nota", Wsdls.NAMESPACE)),
        input.parts().stream().map(SoapBinding.Part::element).toList());
  }

  /** WHY: as ferramentas geram um esquema por espaço de nomes, sem ordem. */
  @Test
  void readsWhatIsInAnotherSchemaOfTheSameFile() {
    ContractProposal proposal = proposed(Wsdls.withOtherSchema("""
        <xs:element ref="o:Nota"/>
        <xs:element name="entrega" type="o:Endereco"/>
        <xs:group ref="o:Contato"/>
        """, """
        <xs:element name="Nota" type="xs:string"/>
        <xs:complexType name="Endereco"><xs:sequence>
          <xs:element name="rua" type="o:Rua"/></xs:sequence></xs:complexType>
        <xs:simpleType name="Rua"><xs:restriction base="xs:string"/>
        </xs:simpleType>
        <xs:group name="Contato"><xs:sequence>
          <xs:element name="email" type="xs:string"/></xs:sequence></xs:group>
        """));

    String other = "urn:outro";
    assertEquals(
        List.of(new SoapBinding.Part("Nota",
            new SoapBinding.ElementName("Nota", other)),
            new SoapBinding.Part("entrega",
                new SoapBinding.ElementName("entrega", null)),
            new SoapBinding.Part("entrega.rua",
                new SoapBinding.ElementName("rua", other)),
            new SoapBinding.Part("email",
                new SoapBinding.ElementName("email", other))),
        soapOf(proposal).input().parts());
  }

  @ParameterizedTest
  @CsvSource({"xs:string,TEXT", "xs:token,TEXT", "xs:base64Binary,TEXT",
      "xs:decimal,NUMBER", "xs:int,NUMBER", "xs:double,NUMBER",
      "xs:boolean,BOOLEAN", "xs:date,DATE", "xs:dateTime,TEXT",
      "xs:time,TEXT"})
  void readsEachBuiltInType(String type, String expected) {
    ContractProposal proposal = proposed(Wsdls.withFields(
        "<xs:element name=\"valor\" type=\"" + type + "\"/>"));

    assertEquals(expected, typeOf(fieldsOf(proposal, INPUT).getFirst()));
  }

  @Test
  void readsTheOptionsOfTheOutermostType() {
    ContractProposal proposal = proposed(Wsdls.withFields(
        "<xs:element name=\"forma\" type=\"l:Curta\"/>", """
            <xs:simpleType name="Forma"><xs:restriction base="xs:string">
              <xs:enumeration value="pix"/><xs:enumeration value="boleto"/>
              <xs:enumeration value="cartao"/></xs:restriction></xs:simpleType>
            <xs:simpleType name="Curta"><xs:restriction base="l:Forma">
              <xs:enumeration value="pix"/><xs:enumeration value="boleto"/>
            </xs:restriction></xs:simpleType>
            """));

    ActivityField field = (ActivityField) fieldsOf(proposal, INPUT)
        .getFirst();
    assertEquals(ActivityField.Type.CHOICE, field.type());
    assertEquals(List.of("pix", "boleto"), field.options());
  }

  @Test
  void tellsTheRulesOfTheValueThatAreNotKept() {
    ContractProposal proposal = proposed(Wsdls.withFields(
        """
            <xs:element name="placa"><xs:simpleType><xs:restriction base="xs:string">
              <xs:pattern value="[A-Z]+"/><xs:length value="7"/>
              <xs:minLength value="1"/><xs:maxLength value="9"/>
              <xs:whiteSpace value="collapse"/></xs:restriction></xs:simpleType>
            </xs:element>
            <xs:element name="nota"><xs:simpleType><xs:restriction base="xs:int">
              <xs:minInclusive value="0"/><xs:maxInclusive value="10"/>
              </xs:restriction></xs:simpleType></xs:element>
            <xs:element name="peso"><xs:simpleType><xs:restriction base="xs:int">
              <xs:minExclusive value="0"/><xs:maxExclusive value="10"/>
              </xs:restriction></xs:simpleType></xs:element>
            <xs:element name="lista"><xs:simpleType><xs:list itemType="xs:int"/>
            </xs:simpleType></xs:element>
            """));

    assertEquals(List.of("placa", "nota", "peso", "lista"),
        namesIn(proposal, INPUT));
    assertEquals("TEXT", typeOf(fieldsOf(proposal, INPUT).getLast()));
    assertTrue(!proposal.notices().isEmpty());
  }

  @Test
  void readsTheTypeWrittenInsideTheOther() {
    ContractProposal proposal = proposed(Wsdls.withFields("""
        <xs:element name="nota"><xs:simpleType><xs:restriction>
          <xs:simpleType><xs:restriction base="xs:int"/></xs:simpleType>
          <xs:minInclusive value="0"/>
        </xs:restriction></xs:simpleType></xs:element>
        """));

    assertEquals("NUMBER", typeOf(fieldsOf(proposal, INPUT).getFirst()));
  }

  @Test
  void putsTheFieldsOfTheBaseBeforeTheOnesOfTheExtension() {
    ContractProposal proposal = proposed(Wsdls.withPedido(
        """
            <xs:complexType><xs:complexContent><xs:extension base="l:Base">
              <xs:sequence><xs:element name="depois" type="xs:string"/>
              </xs:sequence></xs:extension></xs:complexContent></xs:complexType>
            """,
        """
            <xs:complexType name="Base"><xs:sequence>
              <xs:element name="antes" type="xs:string"/></xs:sequence>
            </xs:complexType>
            """));

    assertEquals(List.of("antes", "depois"),
        pathsOf(soapOf(proposal).input()));
  }

  @Test
  void readsTheRestrictionAsItIsWritten() {
    ContractProposal proposal = proposed(Wsdls.withPedido("""
        <xs:complexType><xs:complexContent><xs:restriction base="l:Base">
          <xs:all><xs:element name="fica" type="xs:string"/></xs:all>
        </xs:restriction></xs:complexContent></xs:complexType>
        """, """
        <xs:complexType name="Base"><xs:sequence>
          <xs:element name="fica" type="xs:string"/>
          <xs:element name="sai" type="xs:string" minOccurs="0"/>
        </xs:sequence></xs:complexType>
        """));

    assertEquals(List.of("fica"), pathsOf(soapOf(proposal).input()));
  }

  @Test
  void opensTheChoiceInOptionalFieldsAndSaysOnlyOneGoes() {
    ContractProposal proposal = proposed(Wsdls.withFields("""
        <xs:choice><xs:element name="cpf" type="xs:string"/>
          <xs:element name="cnpj" type="xs:string"/></xs:choice>
        """ + SKU));

    assertEquals(List.of("cpf", "cnpj", "sku"), namesIn(proposal, INPUT));
    assertEquals(List.of("sku"), requiredIn(proposal, INPUT));
    assertEquals(List.of("choice-optional"), codesOf(proposal.notices()));
  }

  @Test
  void readsTheNamedGroupInItsPlace() {
    ContractProposal proposal = proposed(Wsdls.withFields(
        SKU + "<xs:group ref=\"l:Endereco\" minOccurs=\"0\"/>", """
            <xs:group name="Endereco"><xs:sequence>
              <xs:element name="rua" type="xs:string"/>
              <xs:element name="cep" type="xs:string"/>
            </xs:sequence></xs:group>
            """));

    assertEquals(List.of("sku", "rua", "cep"),
        pathsOf(soapOf(proposal).input()));
    assertEquals(List.of("sku"), requiredIn(proposal, INPUT));
  }

  @Test
  void readsTheRepeatedElementAsAList() {
    ContractProposal proposal = proposed(Wsdls.withFields("""
        <xs:element name="itens" maxOccurs="unbounded"><xs:complexType>
          <xs:sequence><xs:element name="codigo" type="xs:string"/>
          </xs:sequence></xs:complexType></xs:element>
        """));

    assertTrue(
        fieldsOf(proposal, INPUT).getFirst() instanceof ListField);
    assertEquals(List.of("itens", "itens.codigo"),
        pathsOf(soapOf(proposal).input()));
  }

  private static final String REPEATED = """
      <xs:sequence maxOccurs="unbounded">
        <xs:element name="a" type="xs:string"/>
        <xs:element name="b" type="xs:string"/></xs:sequence>
      """;

  /** WHY: na volta o grupo se alterna; no pedido só sai uma volta. */
  @Test
  void repeatsTheGroupOnlyInTheAnswer() {
    ContractProposal sent = proposed(Wsdls.withFields(REPEATED));
    ContractProposal answered = proposed(Wsdls.answering(REPEATED));

    assertTrue(fieldsOf(sent, INPUT).stream()
        .noneMatch(ListField.class::isInstance));
    assertTrue(fieldsOf(answered, OUTPUT).stream()
        .allMatch(ListField.class::isInstance));
    assertEquals(List.of("group-repetition-dropped"),
        codesOf(sent.notices()));
    assertEquals(List.of("group-repetition-dropped"),
        codesOf(answered.notices()));
  }

  @Test
  void demandsTheNillableOnlyInTheRequest() {
    String nillable = "<xs:element name=\"fim\" type=\"xs:string\" nillable=\"true\"/>";

    assertEquals(List.of("fim"),
        requiredIn(proposed(Wsdls.withFields(nillable)), INPUT));
    assertEquals(List.of(),
        requiredIn(proposed(Wsdls.answering(nillable)), OUTPUT));
  }

  @Test
  void tellsTheElementWhoseNameChanged() {
    ContractProposal proposal = proposed(Wsdls.withFields(
        "<xs:element name=\"data.fim\" type=\"xs:string\"/>"));

    SoapBinding.Part part = soapOf(proposal).input().parts().getFirst();
    assertEquals("data.fim", part.element().name());
    assertEquals(fieldsOf(proposal, INPUT).getFirst().name(), part.path());
    assertEquals(List.of("field-renamed"), codesOf(proposal.notices()));
  }

  @Test
  void readsTheTextOfTheElementThatHasAttributes() {
    ContractProposal proposal = proposed(Wsdls.answering("""
        <xs:element name="total"><xs:complexType><xs:simpleContent>
          <xs:extension base="xs:decimal">
            <xs:attribute name="moeda" type="xs:string" use="required"/>
          </xs:extension></xs:simpleContent></xs:complexType></xs:element>
        """));

    assertEquals("NUMBER", typeOf(fieldsOf(proposal, OUTPUT).getFirst()));
    assertEquals(List.of("attribute-dropped"), codesOf(proposal.notices()));
  }

  static Stream<Arguments> refusedInTheRequest() {
    return Stream.of(
        Arguments.of("exige os atributos \"moeda\"", """
            <xs:element name="total"><xs:complexType><xs:simpleContent>
              <xs:restriction base="l:Valor">
                <xs:attribute name="moeda" type="xs:string" use="required"/>
              </xs:restriction></xs:simpleContent></xs:complexType></xs:element>
            """),
        Arguments.of("exige os atributos \"Marca\"", """
            <xs:element name="a"><xs:complexType>
              <xs:attributeGroup ref="l:Marca"/></xs:complexType></xs:element>
            """),
        Arguments.of("conteúdo livre (any)", "<xs:any/>"),
        Arguments.of("não diz o tipo", "<xs:element name=\"a\"/>"),
        Arguments.of("não diz o que o elemento guarda",
            "<xs:element name=\"a\" type=\"xs:anyType\"/>"),
        Arguments.of("uma das variações de \"Forma\"",
            "<xs:element name=\"a\" type=\"l:Forma\"/>"),
        Arguments.of("uma das variações de \"Meio\"",
            "<xs:element ref=\"l:Meio\"/>"),
        Arguments.of("se repete dentro dela mesma",
            "<xs:element name=\"a\" type=\"l:Arvore\"/>"),
        Arguments.of("se repete dentro dela mesma",
            "<xs:group ref=\"l:Volta\"/>"),
        Arguments.of("definido por ele mesmo",
            "<xs:element name=\"a\" type=\"l:Eu\"/>"),
        Arguments.of("campos demais",
            "<xs:element name=\"a\" type=\"l:T9\"/>"),
        Arguments.of("O grupo \"Falta\"", "<xs:group ref=\"l:Falta\"/>"),
        Arguments.of("O tipo \"Falta\"",
            "<xs:element name=\"a\" type=\"l:Falta\"/>"),
        Arguments.of("O tipo \"Falta\"", """
            <xs:element name="a"><xs:simpleType>
              <xs:restriction base="l:Falta"/></xs:simpleType></xs:element>
            """), Arguments.of("O tipo \"Falta\"", """
            <xs:element name="a"><xs:complexType><xs:complexContent>
              <xs:extension base="l:Falta"/></xs:complexContent>
            </xs:complexType></xs:element>
            """), Arguments.of("aparece mais de uma vez", SKU + SKU));
  }

  private static final String OTHERS = """
      <xs:complexType name="Valor"><xs:simpleContent>
        <xs:extension base="xs:decimal"/></xs:simpleContent></xs:complexType>
      <xs:attributeGroup name="Marca">
        <xs:attribute name="id" type="xs:string" use="required"/>
      </xs:attributeGroup>
      <xs:complexType name="Forma" abstract="true"><xs:sequence/>
      </xs:complexType>
      <xs:element name="Meio" type="xs:string" abstract="true"/>
      <xs:complexType name="Arvore"><xs:sequence>
        <xs:element name="filho" type="l:Arvore"/></xs:sequence>
      </xs:complexType>
      <xs:group name="Volta"><xs:sequence><xs:group ref="l:Volta"/>
      </xs:sequence></xs:group>
      <xs:simpleType name="Eu"><xs:restriction base="l:Eu"/></xs:simpleType>
      """ + growing();

  /** Cada tipo tem quatro do anterior: 4 elevado a 9 elementos no maior. */
  private static String growing() {
    StringBuilder types = new StringBuilder(
        "<xs:complexType name=\"T0\"><xs:sequence/></xs:complexType>");
    for (int level = 1; level < 10; level++) {
      types.append(
          "<xs:complexType name=\"T%d\"><xs:sequence>".formatted(level));
      for (int member = 0; member < 4; member++) {
        types.append("<xs:element name=\"m%d\" type=\"l:T%d\"/>"
            .formatted(member, level - 1));
      }
      types.append("</xs:sequence></xs:complexType>");
    }
    return types.toString();
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("refusedInTheRequest")
  void refusesTheRequestThatNeedsWhatTheCallCannotSend(String reason,
      String elements) {
    String refusal = only(Wsdls.withFields(elements, OTHERS)).refusal();

    assertTrue(refusal != null && refusal.contains(reason), refusal);
  }

  /** WHY: o que o serviço não exige sai com aviso, e a operação serve. */
  @ParameterizedTest
  @ValueSource(strings = {
      "<xs:element name=\"a\" minOccurs=\"0\" type=\"l:Arvore\"/>",
      "<xs:element name=\"a\" minOccurs=\"0\" type=\"l:Falta\"/>",
      "<xs:element name=\"a\" minOccurs=\"0\" type=\"xs:anyType\"/>",
      "<xs:element name=\"a\" minOccurs=\"0\" type=\"l:Forma\"/>"})
  void leavesTheOptionalElementThatCannotBeReadOut(String element) {
    ContractProposal proposal = proposed(
        Wsdls.withFields(SKU + element, OTHERS));

    assertEquals(List.of("sku"), pathsOf(soapOf(proposal).input()));
    assertEquals(List.of("element-dropped"), codesOf(proposal.notices()));
  }

  /** WHY: o primeiro filho recusado não pode soltar a guarda do segundo. */
  @Test
  void leavesEachChildThatRepeatsTheTypeOut() {
    ContractProposal proposal = proposed(Wsdls.withFields(
        "<xs:element name=\"no\" type=\"l:No\"/>", """
            <xs:complexType name="No"><xs:sequence>
              <xs:element name="nome" type="xs:string"/>
              <xs:element name="esquerda" type="l:No" minOccurs="0"/>
              <xs:element name="direita" type="l:No" minOccurs="0"/>
            </xs:sequence></xs:complexType>
            """));

    assertEquals(List.of("no", "no.nome"), pathsOf(soapOf(proposal).input()));
    assertEquals(List.of("element-dropped", "element-dropped"),
        codesOf(proposal.notices()));
  }

  @Test
  void keepsTheAnswerWithoutWhatCannotBeRead() {
    ContractProposal proposal = proposed(Wsdls.answering(SKU + """
        <xs:any/><xs:element name="extra" type="l:Falta"/>
        <xs:element name="nada" type="xs:string" maxOccurs="0" minOccurs="0"/>
        <xs:element name="sku" type="xs:string"/>
        """));

    assertEquals(List.of("sku"), pathsOf(soapOf(proposal).output()));
    assertEquals(List.of("any-dropped", "element-dropped",
        "element-dropped"),
        codesOf(proposal.notices()));
  }

  @Test
  void sendsTheRequestWithoutTheOptionalFreeContent() {
    ContractProposal proposal = proposed(
        Wsdls.withFields(SKU + "<xs:any minOccurs=\"0\"/>"));

    assertEquals(List.of("any-dropped"), codesOf(proposal.notices()));
  }

  @Test
  void tellsTheGroupOfAttributesThatIsNotDemanded() {
    ContractProposal proposal = proposed(
        Wsdls.withPedido("<xs:complexType><xs:sequence>" + SKU + """
            </xs:sequence><xs:attributeGroup ref="l:Marca"/>
            <xs:attributeGroup ref="l:Falta"/></xs:complexType>
            """, """
            <xs:attributeGroup name="Marca">
              <xs:attribute name="id" type="xs:string"/></xs:attributeGroup>
            """));

    assertEquals(List.of("attribute-dropped"), codesOf(proposal.notices()));
    assertTrue(proposal.notices().getFirst().message()
        .contains("\"Marca\", \"Falta\""));
  }

  @Test
  void leavesTheProhibitedAttributeAloneAndTellsTheOptionalOne() {
    ContractProposal proposal = proposed(
        Wsdls.withPedido("<xs:complexType><xs:sequence>" + SKU + """
            </xs:sequence><xs:attribute name="velho" use="prohibited"/>
            <xs:attribute name="versao" type="xs:string"/></xs:complexType>
            """, ""));

    assertEquals(List.of("attribute-dropped"), codesOf(proposal.notices()));
    assertTrue(!proposal.notices().getFirst().message().contains("velho"));
  }

  @Test
  void proposesTheRequestWithoutFields() {
    ContractProposal proposal = proposed(
        Wsdls.withPedido("<xs:complexType/>", ""));

    assertEquals(List.of(), pathsOf(soapOf(proposal).input()));
  }

  @Test
  void refusesTheRequestThatIsOneValue() {
    String refusal = only(Wsdls.withPedido("""
        <xs:simpleType><xs:restriction base="xs:string"/></xs:simpleType>
        """, "")).refusal();

    assertTrue(refusal.contains("valor solto"), refusal);
  }

  @Test
  void answersNothingWhenTheResponseIsOneValue() {
    ContractProposal proposal = proposed(Wsdls.withTypes("""
        <xs:element name="Pedido"><xs:complexType/></xs:element>
        <xs:element name="Compra" type="xs:string"/>
        """));

    assertEquals(List.of("structure-not-carried"),
        codesOf(proposal.notices()));
    assertNull(proposal.declarations().interfaces().getFirst().operations()
        .getFirst().outMessageRef());
  }
}
