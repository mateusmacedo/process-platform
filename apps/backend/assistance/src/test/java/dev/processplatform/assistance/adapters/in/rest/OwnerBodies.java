package dev.processplatform.assistance.adapters.in.rest;

/**
 * Corpos no formato do contrato de cada dono, com o cenário de
 * {@code PathSamples}. Trazem também campos que o cliente ignora e os
 * anuláveis como {@code null}.
 *
 * <p>
 * Contratos: {@code CardResponse} em board/openapi/openapi.yaml:623;
 * {@code RunResponse} em run/openapi/openapi.yaml:777,
 * {@code RunsResponse} em :979, {@code RunTimelineResponse} em :968 e
 * {@code TimelineEntryResponse} em :1113; {@code TaskResponse} em
 * task/openapi/openapi.yaml:498 e {@code TasksResponse} em :628;
 * {@code VersionResponse} em process/openapi/openapi.yaml:2172. O
 * {@code body} do fato é objeto livre no contrato, com os campos de
 * {@code RunFact.StepDecided} (run/core, RunFact.java:881).
 */
final class OwnerBodies {

  static final String CARD = """
      {"id":"c-1","boardId":"b-1","columnId":"col-1","number":42,
       "code":"PED-42","title":"Compra","description":"","typeId":null,
       "fields":{},"labelIds":[],"dueDate":null,"dueDone":false,
       "checklist":[],"assigneeId":null,"attachmentCount":0,"parentId":null,
       "blockedBy":[],"relatedCardIds":[]}
      """;

  static final String TASK = """
      {"taskId":"t-1","runId":"r-1","cardId":"c-1","boardId":"b-1",
       "processId":"p-1","processVersion":3,"step":"n-pedido",
       "stepName":"Pedido","state":"open","nodeKind":"decision",
       "eligible":true,"candidates":[{"kind":"role","id":"role-buyers"},
       {"kind":"anyone","id":null}],
       "claim":{"personId":"person-9","claimedAt":"2026-12-29T11:00:00Z"},
       "dueAt":null,"priority":5}
      """;

  static final String VERSION = """
      {"number":3,"hash":"h","sourceRevision":"7","author":"sub-ana",
       "at":"2026-12-28T10:00:00Z","active":true,"semantics":2,
       "processName":"Compra","operations":[],
       "document":{"version":2,"lanes":[],"graph":{"nodes":[
        {"id":"n-inicio","type":"start","position":{"x":0,"y":0},
         "data":{"label":"Início"}},
        {"id":"n-pedido","type":"human-task","position":{"x":0,"y":100},
         "data":{"label":"Pedido","key":"pedido","fields":[{"id":"campo-valor",
          "label":"Valor","type":"number","required":true,"key":"valor"}]}},
        {"id":"n-valor","type":"decision","position":{"x":0,"y":200},
         "data":{"label":"Valor do pedido","automatic":true,
          "defaultBranchId":"demais","branches":[
           {"id":"alto","label":"Valor alto",
            "condition":"etapas.pedido.valor > 1000"},
           {"id":"demais","label":"Demais"}]}},
        {"id":"n-fim","type":"end","position":{"x":0,"y":300},
         "data":{"label":"Fim"}}],
       "edges":[
        {"id":"a","source":"n-inicio","sourceHandle":"out","target":"n-pedido"},
        {"id":"b","source":"n-pedido","sourceHandle":"out","target":"n-valor"},
        {"id":"c","source":"n-valor","sourceHandle":"alto","target":"n-fim"},
        {"id":"d","source":"n-valor","sourceHandle":"demais","target":"n-fim"}
       ]}}}
      """;

  private OwnerBodies() {
  }

  static String run(String closing) {
    return """
        {"runId":"r-1","cardId":"c-1","boardId":"b-1","processId":"p-1",
         "processVersion":3,"processName":null,"bindingKey":"k",
         "bindingVersion":1,"milestones":[],"trigger":"manual",
         "startedBy":"sub-ana","startedAt":"2026-12-29T10:00:00Z",
         "lifecycle":"active",
         "activations":[{"activationId":"a-1","taskId":"t-1",
          "step":"n-pedido","stepName":"Pedido","waiting":"person",
          "incidentId":null,"childRunId":null}],
         "stepStates":{"states":{},"takenExits":["n-valor:demais"],
          "progress":{}},
         "data":{"n-pedido":{"values":{"valor":1000.0},"exit":null,
          "note":null,"inputs":{},"uncheckedFields":[]},
          "n-valor":{"values":{},"exit":"Demais","note":null,"inputs":{},
          "uncheckedFields":[]}},
         "pending":null,"closing":%s,"parentRunId":"r-parent",
         "parentActivationId":null,"migratedFrom":null,"migratedTo":null,
         "start":{"step":"n-inicio","stepName":"Início","kind":"manual"}}
        """.formatted(closing);
  }

  static String closing(String closedAt) {
    return """
        {"cause":"completed","outcome":null,"reason":"fim","closedAt":"%s",
         "termination":null}
        """.formatted(closedAt);
  }

  static String sparseRun() {
    return """
        {"runId":"r-1","cardId":"c-1","processId":"p-1","processVersion":3,
         "stepStates":null,"data":null,"closing":null,"start":null,
         "parentRunId":null,"migratedFrom":null}
        """;
  }

  static String decidedEntry() {
    return """
        {"eventId":"e-1","type":"run.step-decided.v1",
         "occurredAt":"2026-12-29T11:00:00Z","actor":"system",
         "correlationId":"co-1","causationId":"ca-1",
         "body":{"step":"n-valor","stepName":"Valor do pedido",
         "exits":["demais"]}}
        """;
  }

  static String childEntry() {
    return """
        {"eventId":"e-2","type":"run.child-started.v1",
         "occurredAt":"2026-12-29T11:01:00Z","actor":"system",
         "correlationId":"co-1","causationId":"ca-2",
         "body":{"activationId":"a-2","step":"n-pedido",
         "stepName":"Pedido","childRunId":"r-child"}}
        """;
  }

  static String runList(String cursor, String... runIds) {
    StringBuilder items = new StringBuilder();
    for (String runId : runIds) {
      items.append(items.isEmpty() ? "" : ",").append(run("null")
          .replace("\"runId\":\"r-1\"", "\"runId\":\"" + runId + "\""));
    }
    return page(items.toString(), cursor);
  }

  static String page(String items, String cursor) {
    String next = cursor == null ? "null" : "\"" + cursor + "\"";
    return "{\"items\":[" + items + "],\"nextCursor\":" + next + "}";
  }
}
