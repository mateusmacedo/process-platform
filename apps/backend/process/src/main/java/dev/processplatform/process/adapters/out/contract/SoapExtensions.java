package dev.processplatform.process.adapters.out.contract;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import javax.wsdl.Binding;
import javax.wsdl.BindingOperation;
import javax.wsdl.extensions.soap.SOAPBinding;
import javax.wsdl.extensions.soap.SOAPBody;
import javax.wsdl.extensions.soap.SOAPHeader;
import javax.wsdl.extensions.soap.SOAPOperation;
import javax.wsdl.extensions.soap12.SOAP12Binding;
import javax.wsdl.extensions.soap12.SOAP12Body;
import javax.wsdl.extensions.soap12.SOAP12Header;
import javax.wsdl.extensions.soap12.SOAP12Operation;

import dev.processplatform.process.graph.domain.model.SoapBinding.Version;

/**
 * O que o WSDL diz do SOAP, igual para as duas versões, que na biblioteca são
 * tipos sem nada em comum.
 */
final class SoapExtensions {

  /** A versão, o estilo e o protocolo do {@code binding} inteiro. */
  record Envelope(Version version, String style, String protocol) {
  }

  /** A ação e o estilo de uma operação; os dois podem faltar. */
  record Action(String uri, String style) {
  }

  /**
   * O corpo do envelope. {@code parts} é {@code null} quando vale a mensagem
   * inteira.
   */
  record Body(String use, List<String> parts) {
  }

  private SoapExtensions() {
  }

  static Optional<Envelope> envelopeOf(Binding binding) {
    for (Object extension : binding.getExtensibilityElements()) {
      if (extension instanceof SOAPBinding soap) {
        return Optional.of(new Envelope(Version.V1_1, soap.getStyle(),
            soap.getTransportURI()));
      }
      if (extension instanceof SOAP12Binding soap) {
        return Optional.of(new Envelope(Version.V1_2, soap.getStyle(),
            soap.getTransportURI()));
      }
    }
    return Optional.empty();
  }

  static List<BindingOperation> operationsOf(Binding binding) {
    List<BindingOperation> operations = new ArrayList<>();
    for (Object operation : binding.getBindingOperations()) {
      operations.add((BindingOperation) operation);
    }
    return operations;
  }

  static Action actionOf(BindingOperation operation) {
    for (Object extension : operation.getExtensibilityElements()) {
      if (extension instanceof SOAPOperation soap) {
        return new Action(soap.getSoapActionURI(), soap.getStyle());
      }
      if (extension instanceof SOAP12Operation soap) {
        return new Action(soap.getSoapActionURI(), soap.getStyle());
      }
    }
    return new Action(null, null);
  }

  static Optional<Body> bodyIn(List<?> extensions) {
    for (Object extension : extensions) {
      if (extension instanceof SOAPBody soap) {
        return Optional.of(new Body(soap.getUse(), namesIn(soap.getParts())));
      }
      if (extension instanceof SOAP12Body soap) {
        return Optional.of(new Body(soap.getUse(), namesIn(soap.getParts())));
      }
    }
    return Optional.empty();
  }

  private static List<String> namesIn(List<?> parts) {
    return parts == null
        ? null
        : parts.stream().map(String::valueOf).toList();
  }

  /** Os nomes das partes que o serviço espera no cabeçalho do envelope. */
  static List<String> headersIn(List<?> extensions) {
    List<String> names = new ArrayList<>();
    for (Object extension : extensions) {
      if (extension instanceof SOAPHeader soap) {
        names.add(soap.getPart());
      }
      if (extension instanceof SOAP12Header soap) {
        names.add(soap.getPart());
      }
    }
    return names;
  }
}
