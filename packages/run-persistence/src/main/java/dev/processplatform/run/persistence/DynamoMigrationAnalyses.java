package dev.processplatform.run.persistence;

import java.util.Map;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.MigrationAnalysis;
import dev.processplatform.run.core.domain.model.MigrationAnalysisId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.MigrationAnalyses;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryRequest;

/**
 * As análises na partição própria: o cabeçalho é gravado com a condição de
 * revisão, e depois cada entrada, sob a guarda do cabeçalho.
 */
@ApplicationScoped
public class DynamoMigrationAnalyses implements MigrationAnalyses {

  private final DynamoDbAsyncClient dynamo;
  private final String table;

  @Inject
  public DynamoMigrationAnalyses(DynamoDbAsyncClient dynamo,
      TableName tableName) {
    this.dynamo = dynamo;
    this.table = tableName.value();
  }

  @Override
  public Uni<Optional<MigrationAnalysis>> find(WorkspaceId workspace,
      MigrationAnalysisId id) {
    QueryRequest.Builder query = QueryRequest.builder().tableName(table)
        .keyConditionExpression("pk = :pk")
        .expressionAttributeValues(Map.of(":pk",
            RunTable.text(MigrationItems.analyses(workspace, id))));
    return MigrationWrites.allItems(dynamo, query)
        .map(MigrationItems::analysisOf);
  }

  /**
   * NOTE: as entradas são gravadas depois do cabeçalho; se a gravação parar
   * no meio, a repetição do passo regrava as mesmas chaves, sem duplicar.
   */
  @Override
  public Uni<MigrationAnalysis> save(WorkspaceId workspace,
      MigrationAnalysis analysis) {
    return MigrationWrites.conditional(dynamo, MigrationWrites.over(table,
        MigrationItems.analysisImage(workspace, analysis),
        analysis.revision().value()))
        .chain(() -> Multi.createFrom().iterable(analysis.entries())
            .onItem().transformToUniAndConcatenate(entry -> Uni.createFrom()
                .completionStage(() -> dynamo.putItem(
                    PutItemRequest.builder().tableName(table)
                        .item(MigrationItems.entryImage(workspace,
                            analysis.id(), entry))
                        .build())))
            .collect().asList())
        .replaceWith(analysis);
  }
}
