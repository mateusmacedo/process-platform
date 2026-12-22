package dev.processplatform.run.persistence;

import static dev.processplatform.run.persistence.RunTable.number;
import static dev.processplatform.run.persistence.RunTable.text;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import dev.processplatform.run.core.domain.model.BoardId;
import dev.processplatform.run.core.domain.model.CardId;
import dev.processplatform.run.core.domain.model.Incident;
import dev.processplatform.run.core.domain.model.ListedIncident;
import dev.processplatform.run.core.domain.model.ProcessRef;
import dev.processplatform.run.core.domain.model.ProcessRun;
import dev.processplatform.run.core.domain.model.RunFact;
import dev.processplatform.run.core.domain.model.RunId;
import dev.processplatform.run.core.domain.model.WorkspaceId;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.TransactWriteItem;

/**
 * NOTE: o item de cada incidente, na partição da execução, com a execução, o
 * cartão, o quadro e o processo de origem e o incidente inteiro em texto JSON
 * ({@link RunParts}); o aberto leva as chaves do índice esparso {@code gsi4},
 * e o resolvido e o fechado saem dele. A gravação da execução regrava o item
 * de cada incidente que os fatos da mudança citam e, no encerramento, o de
 * todos, que fecham juntos.
 */
final class IncidentItems {

  static final String INDEX = "gsi4";
  private static final String INDEX_PARTITION = "gsi4pk";
  private static final String INDEX_SORT = "gsi4sk";
  private static final String WORKSPACE = "workspaceId";
  private static final String RUN = "runId";
  private static final String CARD = "cardId";
  private static final String BOARD = "boardId";
  private static final String PROCESS = "processId";
  private static final String PROCESS_VERSION = "processVersion";
  private static final String PROCESS_NAME = "processName";
  private static final String INCIDENT = "incidentId";
  private static final String STATE = "state";
  private static final String BODY = "incident";

  private IncidentItems() {
  }

  /** As gravações dos itens dos incidentes que a mudança alcança. */
  static List<TransactWriteItem> writes(String table, WorkspaceId workspace,
      ProcessRun run, List<RunFact> facts) {
    Set<String> cited = new HashSet<>();
    boolean closing = false;
    for (RunFact fact : facts) {
      if (fact instanceof RunFact.AboutIncident about) {
        cited.add(about.incidentId());
      }
      closing = closing || fact instanceof RunFact.RunClosed
          || fact instanceof RunFact.RunMigrated;
    }
    List<TransactWriteItem> writes = new ArrayList<>();
    for (Incident incident : run.incidents()) {
      if (closing || cited.contains(incident.id().value())) {
        writes.add(TransactWriteItem.builder().put(put -> put.tableName(table)
            .item(of(workspace, run, incident))).build());
      }
    }
    return writes;
  }

  static Map<String, AttributeValue> of(WorkspaceId workspace, ProcessRun run,
      Incident incident) {
    Map<String, AttributeValue> item = new HashMap<>(RunTable.keyOf(
        RunTable.run(workspace, run.id()),
        RunTable.INCIDENT_PREFIX + incident.id().value()));
    if (incident.isOpen()) {
      item.put(INDEX_PARTITION, text(RunTable.openIncidents(workspace)));
      item.put(INDEX_SORT, text(RunTable.sortable(incident.openedAt())
          + RunTable.SEPARATOR + run.id().value() + RunTable.SEPARATOR
          + incident.id().value()));
    }
    item.put(WORKSPACE, text(workspace.value()));
    item.put(RUN, text(run.id().value()));
    item.put(CARD, text(run.card().value()));
    item.put(BOARD, text(run.board().value()));
    item.put(PROCESS, text(run.process().processId()));
    item.put(PROCESS_VERSION, number(run.process().version()));
    run.processName().ifPresent(name -> item.put(PROCESS_NAME, text(name)));
    item.put(INCIDENT, text(incident.id().value()));
    item.put(STATE, text(incident.state().value()));
    item.put(BODY, text(RunParts.incident(incident)));
    return item;
  }

  static ListedIncident toListed(Map<String, AttributeValue> item) {
    return new ListedIncident(new RunId(item.get(RUN).s()),
        new CardId(item.get(CARD).s()), new BoardId(item.get(BOARD).s()),
        new ProcessRef(item.get(PROCESS).s(),
            Integer.parseInt(item.get(PROCESS_VERSION).n())),
        Optional.ofNullable(item.get(PROCESS_NAME)).map(AttributeValue::s),
        RunParts.incident(item.get(BODY).s()));
  }
}
