package dev.processplatform.run.persistence;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import dev.processplatform.run.core.domain.model.ListedIncident;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import dev.processplatform.run.core.domain.port.out.Incidents;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import software.amazon.awssdk.services.dynamodb.DynamoDbAsyncClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;

/**
 * NOTE: os incidentes abertos do workspace pelo índice esparso {@code gsi4}
 * da tabela do serviço (ADR 0043), na mesma paginação da lista de execuções
 * ({@link RunListing}); a leitura do índice é eventual, e o item do índice
 * traz o incidente inteiro.
 */
@ApplicationScoped
public class DynamoIncidents implements Incidents {

  private final DynamoDbAsyncClient dynamo;
  private final String table;

  public DynamoIncidents(DynamoDbAsyncClient dynamo, TableName tableName) {
    this.dynamo = dynamo;
    this.table = tableName.value();
  }

  @Override
  public Uni<Page> listOpen(WorkspaceId workspace, String cursor, int limit) {
    RunListing reading = new RunListing(IncidentItems.INDEX,
        RunTable.openIncidents(workspace), Optional.empty());
    return Uni.createFrom()
        .deferred(() -> Uni.createFrom().completionStage(
            dynamo.query(reading.query(table, limit, cursor))))
        .map(response -> {
          List<ListedIncident> found = new ArrayList<>();
          for (Map<String, AttributeValue> item : response.items()) {
            found.add(IncidentItems.toListed(item));
          }
          return new Page(found,
              reading.cursorAfter(response.lastEvaluatedKey()));
        });
  }
}
