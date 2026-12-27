package dev.processplatform.process.adapters.out.contract;

import java.io.IOException;
import java.io.StringReader;

import javax.xml.XMLConstants;
import javax.xml.namespace.QName;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import dev.processplatform.process.core.domain.model.ContractFile;
import dev.processplatform.process.core.domain.model.InvalidContract;
import org.w3c.dom.Document;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.helpers.DefaultHandler;

/**
 * Os contratos em XML: o arquivo é reconhecido pela raiz, e a recusa do que não
 * é lido diz o que trazer no lugar.
 */
final class XmlContracts {

  private static final QName WSDL_1 = new QName(WsdlContracts.NAMESPACE,
      "definitions");
  private static final QName WSDL_2 = new QName("http://www.w3.org/ns/wsdl",
      "description");
  private static final String NO_DOCTYPE = "http://apache.org/xml/features/disallow-doctype-decl";
  private static final String MAX_DEPTH = "jdk.xml.maxElementDepth";
  private static final int MAX_NESTING = 100;

  /**
   * WHY: sem um tratador, o leitor de XML escreve na saída de erro a linha que
   * falhou, com um trecho do arquivo. Este só interrompe a leitura.
   */
  private static final ErrorHandler SILENT = new DefaultHandler();

  private XmlContracts() {
  }

  static ServiceDescription read(ContractFile file, String text) {
    QName root = rootOf(text);
    if (WSDL_1.equals(root)) {
      return WsdlContracts.read(file, documentOf(text));
    }
    if (WSDL_2.equals(root)) {
      throw new InvalidContract(InvalidContract.Code.FORMAT_NOT_SUPPORTED,
          "O arquivo é um WSDL 2.0, que não é lido. Traga o contrato do serviço"
              + " em WSDL 1.1 ou, se ele também atende por HTTP com JSON, em"
              + " OpenAPI 3.");
    }
    throw DetectedContracts.unknownFormat();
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
      XMLStreamReader reader = streams()
          .createXMLStreamReader(new StringReader(text));
      reader.nextTag();
      return reader.getName();
    } catch (XMLStreamException | RuntimeException unreadable) {
      throw notReadable();
    }
  }

  /** NOTE: a falha não segue como causa, como na raiz. */
  private static Document documentOf(String text) {
    try {
      DocumentBuilder builder = documents().newDocumentBuilder();
      builder.setErrorHandler(SILENT);
      return builder.parse(new InputSource(new StringReader(text)));
    } catch (SAXException | IOException unreadable) {
      throw notReadable();
    } catch (ParserConfigurationException missing) {
      throw new IllegalStateException("O leitor de XML não aceita os limites",
          missing);
    }
  }

  /**
   * WHY: o arquivo é de quem envia: nada que ele cite é buscado, em disco nem
   * na rede, e nenhuma entidade dele é aberta.
   */
  private static XMLInputFactory streams() {
    XMLInputFactory factory = XMLInputFactory.newDefaultFactory();
    factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
    factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
    factory.setProperty(XMLConstants.ACCESS_EXTERNAL_DTD, "");
    return factory;
  }

  /** WHY: as mesmas proteções da raiz, e um teto para o aninhamento. */
  private static DocumentBuilderFactory documents()
      throws ParserConfigurationException {
    DocumentBuilderFactory factory = DocumentBuilderFactory
        .newDefaultNSInstance();
    factory.setFeature(NO_DOCTYPE, true);
    factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
    factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
    factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
    factory.setAttribute(MAX_DEPTH, Integer.toString(MAX_NESTING));
    return factory;
  }

  static InvalidContract notReadable() {
    return new InvalidContract(InvalidContract.Code.NOT_READABLE,
        "O arquivo não é um XML válido, ou traz um DOCTYPE, que não é"
            + " aceito.");
  }
}
