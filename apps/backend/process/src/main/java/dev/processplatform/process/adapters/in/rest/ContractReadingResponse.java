package dev.processplatform.process.adapters.in.rest;

import java.util.List;

import org.eclipse.microprofile.openapi.annotations.media.Schema;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;

import dev.processplatform.process.core.domain.model.ContractIndex;
import dev.processplatform.process.core.domain.model.ContractNotice;
import dev.processplatform.process.core.domain.model.ContractOperation;
import dev.processplatform.process.core.domain.model.ContractProposal;
import dev.processplatform.process.core.domain.model.ContractReading;
import dev.processplatform.process.document.GraphDocument;
import dev.processplatform.process.graph.domain.model.Declarations;
import dev.processplatform.process.graph.domain.model.Graph;
import dev.processplatform.process.graph.domain.model.ServiceContract;

/**
 * O que saiu do arquivo. Na lista, {@code operations} tem todas as operações e
 * {@code declarations} é nulo. Na proposta, {@code operations} vem vazia e
 * {@code declarations} já está no formato do documento, pronta para entrar no
 * rascunho.
 */
@JsonInclude(JsonInclude.Include.ALWAYS)
public record ContractReadingResponse(ContractSource source,
    List<ListedOperation> operations,
    @Schema(nullable = true) JsonNode declarations, List<Notice> notices) {

  private static final String DOCUMENT_MEMBER = "declarations";

  /** O formato, o título e a versão do arquivo. */
  public record ContractSource(String format, String title,
      @Schema(nullable = true) String version) {

    static ContractSource of(ServiceContract.Source source) {
      return new ContractSource(source.format(), source.title(),
          source.version());
    }
  }

  /**
   * Uma operação do arquivo. {@code sourceKey} é a chave que o pedido seguinte
   * devolve; com {@code refusal}, ela não pode ser escolhida.
   */
  public record ListedOperation(String sourceKey, String name,
      String transport, String summary,
      @Schema(nullable = true) String refusal) {

    static ListedOperation of(ContractOperation operation) {
      return new ListedOperation(operation.sourceKey(), operation.name(),
          operation.transport(), operation.summary(), operation.refusal());
    }
  }

  /** O que não entrou; {@code path} vazio é o arquivo inteiro. */
  public record Notice(String code, String path, String message) {

    static Notice of(ContractNotice notice) {
      return new Notice(notice.code(), notice.path(), notice.message());
    }
  }

  static ContractReadingResponse of(ContractReading reading) {
    return switch (reading) {
      case ContractIndex index -> listed(index);
      case ContractProposal proposal -> proposed(proposal);
    };
  }

  private static ContractReadingResponse listed(ContractIndex index) {
    return new ContractReadingResponse(ContractSource.of(index.source()),
        index.operations().stream().map(ListedOperation::of).toList(), null,
        noticesOf(index));
  }

  private static ContractReadingResponse proposed(ContractProposal proposal) {
    return new ContractReadingResponse(ContractSource.of(proposal.source()),
        List.of(), written(proposal.declarations()), noticesOf(proposal));
  }

  private static List<Notice> noticesOf(ContractReading reading) {
    return reading.notices().stream().map(Notice::of).toList();
  }

  /**
   * WHY: a proposta sai pelo escritor do documento, para os nomes dos membros
   * serem os que a leitura do rascunho aceita.
   */
  private static JsonNode written(Declarations declarations) {
    Graph graph = new Graph(List.of(), List.of(), List.of(), declarations);
    return GraphDocument.newDocument(graph).get(DOCUMENT_MEMBER);
  }
}
