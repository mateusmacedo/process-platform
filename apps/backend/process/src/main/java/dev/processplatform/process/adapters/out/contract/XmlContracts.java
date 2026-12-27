package dev.processplatform.process.adapters.out.contract;

import java.io.StringReader;

import javax.xml.XMLConstants;
import javax.xml.namespace.QName;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import dev.processplatform.process.core.domain.model.InvalidContract;

/**
 * Os contratos em XML, que ainda não são lidos: o arquivo é reconhecido pela
 * raiz, e a recusa diz o que trazer no lugar.
 */
final class XmlContracts {

  private static final QName WSDL_1 = new QName(
      "http://schemas.xmlsoap.org/wsdl/", "definitions");
  private static final QName WSDL_2 = new QName("http://www.w3.org/ns/wsdl",
      "description");
  private static final String INSTEAD = " Se o serviço também atende por HTTP"
      + " com JSON, traga o contrato dele em OpenAPI 3.";

  private XmlContracts() {
  }

  /** A recusa certa para o que o arquivo é. */
  static InvalidContract refusalOf(String text) {
    QName root = rootOf(text);
    if (WSDL_1.equals(root)) {
      return notSupported("O arquivo é um WSDL 1.1, que não é lido." + INSTEAD);
    }
    if (WSDL_2.equals(root)) {
      return notSupported("O arquivo é um WSDL 2.0, que não é lido." + INSTEAD);
    }
    return DetectedContracts.unknownFormat();
  }

  /**
   * A raiz do arquivo; antes dela só cabem comentários e instruções.
   *
   * <p>
   * WHY: a falha do leitor cita um trecho do arquivo e não tem um tipo só; ela
   * não segue como causa, para o conteúdo não chegar ao log.
   */
  private static QName rootOf(String text) {
    try {
      XMLStreamReader reader = factory()
          .createXMLStreamReader(new StringReader(text));
      reader.nextTag();
      return reader.getName();
    } catch (XMLStreamException | RuntimeException unreadable) {
      throw new InvalidContract(InvalidContract.Code.NOT_READABLE,
          "O arquivo não é um XML válido, ou traz um DOCTYPE, que não é"
              + " aceito.");
    }
  }

  /**
   * WHY: o arquivo é de quem envia: nada que ele cite é buscado, em disco nem
   * na rede, e nenhuma entidade dele é aberta.
   */
  private static XMLInputFactory factory() {
    XMLInputFactory factory = XMLInputFactory.newDefaultFactory();
    factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
    factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
    factory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
    return factory;
  }

  private static InvalidContract notSupported(String message) {
    return new InvalidContract(InvalidContract.Code.FORMAT_NOT_SUPPORTED,
        message);
  }
}
