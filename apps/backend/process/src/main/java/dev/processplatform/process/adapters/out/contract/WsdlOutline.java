package dev.processplatform.process.adapters.out.contract;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * O que se tira do WSDL direto da árvore: a ordem do arquivo, que a biblioteca
 * não guarda, e as contagens para os avisos.
 */
final class WsdlOutline {

  private static final String ANY = "*";
  private static final String NAME = "name";
  private static final String IMPORT = "import";
  private static final String SCHEMA_LOCATION = "schemaLocation";
  private static final Set<String> SOAP = Set.of(
      "http://schemas.xmlsoap.org/wsdl/soap/",
      "http://schemas.xmlsoap.org/wsdl/soap12/");

  private final Document document;

  WsdlOutline(Document document) {
    this.document = document;
  }

  /** Os nomes dos {@code binding}, na ordem do arquivo. */
  List<String> bindings() {
    List<String> names = new ArrayList<>();
    for (Node child = document.getDocumentElement()
        .getFirstChild(); child != null; child = child.getNextSibling()) {
      if (child instanceof Element element
          && isWsdl(element, "binding")) {
        names.add(element.getAttribute(NAME));
      }
    }
    return names;
  }

  /** O nome do primeiro serviço ou, sem ele, o do arquivo inteiro. */
  String title() {
    NodeList services = document
        .getElementsByTagNameNS(WsdlContracts.NAMESPACE, "service");
    Element named = services.getLength() > 0
        ? (Element) services.item(0)
        : document.getDocumentElement();
    return named.getAttribute(NAME);
  }

  /** Quantos arquivos ele cita, sem que nenhum seja buscado. */
  int externalReferences() {
    return located(WsdlContracts.NAMESPACE, IMPORT, "location")
        + located(XsdSchemas.NAMESPACE, IMPORT, SCHEMA_LOCATION)
        + located(XsdSchemas.NAMESPACE, "include", SCHEMA_LOCATION)
        + located(XsdSchemas.NAMESPACE, "redefine", SCHEMA_LOCATION);
  }

  private int located(String namespace, String name, String attribute) {
    NodeList elements = document.getElementsByTagNameNS(namespace, name);
    int found = 0;
    for (int index = 0; index < elements.getLength(); index++) {
      if (((Element) elements.item(index)).hasAttribute(attribute)) {
        found++;
      }
    }
    return found;
  }

  boolean hasAddress() {
    return SOAP.stream().anyMatch(namespace -> document
        .getElementsByTagNameNS(namespace, "address").getLength() > 0);
  }

  boolean hasPolicy() {
    return document.getElementsByTagNameNS(ANY, "Policy").getLength() > 0
        || document.getElementsByTagNameNS(ANY, "PolicyReference")
            .getLength() > 0;
  }

  private static boolean isWsdl(Element element, String name) {
    return WsdlContracts.NAMESPACE.equals(element.getNamespaceURI())
        && name.equals(element.getLocalName());
  }
}
