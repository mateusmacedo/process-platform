package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Objects;

/**
 * A chamada que a etapa guiada por operação faz, já resolvida das definições
 * do processo ({@link OperationCallCompiler}): os campos das duas mensagens, o
 * lugar de cada um no transporte e o código do erro de cada falha. Quem executa
 * a leva pronta a quem chama o serviço, que não lê o desenho.
 *
 * <p>
 * NOTE: {@code ref} é o id da operação no desenho. Só os campos simples entram,
 * porque a chamada ainda não leva objeto nem lista. O destino e o segredo são
 * da conexão do bloco, e não estão aqui.
 */
public record OperationCall(String ref, List<ActivityField> input,
    List<ActivityField> output, Transport transport) {

  /** O que muda de um transporte para o outro. */
  public sealed interface Transport permits Http, Soap {
  }

  /**
   * A chamada por HTTP, com os lugares do vínculo ({@link HttpBinding}).
   *
   * <p>
   * NOTE: {@code contentType} falta ({@code null}) na chamada sem corpo.
   */
  public record Http(HttpBinding.Method method, String path,
      String contentType, List<HttpBinding.InputField> input,
      List<HttpBinding.OutputField> output, List<HttpFault> faults)
      implements
        Transport {

    public Http {
      Objects.requireNonNull(method, "method");
      Objects.requireNonNull(path, "path");
      input = List.copyOf(input);
      output = List.copyOf(output);
      faults = List.copyOf(faults);
    }
  }

  /** O estado da resposta que falha com o código de um erro do processo. */
  public record HttpFault(int status, String code) {

    public HttpFault {
      Objects.requireNonNull(code, "code");
    }
  }

  /**
   * A chamada por SOAP, com os elementos do vínculo ({@link SoapBinding}).
   *
   * <p>
   * NOTE: {@code action} falta ({@code null}) na operação sem ação, e
   * {@code output}, na que não responde.
   */
  public record Soap(SoapBinding.Version version, String action,
      SoapBinding.Message input, SoapBinding.Message output,
      List<SoapFault> faults) implements Transport {

    public Soap {
      Objects.requireNonNull(version, "version");
      Objects.requireNonNull(input, "input");
      faults = List.copyOf(faults);
    }
  }

  /** O detalhe do {@code Fault} que falha com o código de um erro. */
  public record SoapFault(SoapBinding.ElementName element, String code) {

    public SoapFault {
      Objects.requireNonNull(element, "element");
      Objects.requireNonNull(code, "code");
    }
  }

  public OperationCall {
    Objects.requireNonNull(ref, "ref");
    input = List.copyOf(input);
    output = List.copyOf(output);
    Objects.requireNonNull(transport, "transport");
  }
}
