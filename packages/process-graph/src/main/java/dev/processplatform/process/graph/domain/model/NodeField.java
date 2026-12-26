package dev.processplatform.process.graph.domain.model;

import java.util.List;
import java.util.Optional;

/**
 * Os campos de configuração que um nó pode ter, na ordem do painel, com o
 * nome gravado no documento, o tipo, o rótulo das mensagens de validação e o
 * nome que a comparação de revisões mostra.
 *
 * <p>
 * NOTE: o título e a raia valem para qualquer nó e ficam no próprio
 * {@link Node}; {@code options} só existe nos campos de escolha.
 */
public enum NodeField {
  DESCRIPTION("description", FieldType.TEXT, "Descrição", "descrição"),
  BRANCHES("branches", FieldType.BRANCHES, "Ramos", "caminhos"),
  DEFAULT_BRANCH_ID("defaultBranchId", FieldType.BRANCH_REFERENCE,
      "Caminho padrão", "caminho padrão"),
  TRIGGER("trigger", FieldType.CHOICE, "Gatilho", "gatilho de início",
      "manual", "message", "schedule"),
  SCHEDULE("schedule", FieldType.SCHEDULE, "Agendamento", "agendamento"),
  TRIGGER_MESSAGE("triggerMessage", FieldType.TEXT, "Mensagem que inicia",
      "mensagem de início"),
  ROLE("role", FieldType.TEXT, "Papel responsável", "papel"),
  ASSIGNEE("assignee", FieldType.ASSIGNEE, "Responsável", "responsável"),
  INSTRUCTIONS("instructions", FieldType.LONG_TEXT, "Instruções",
      "instruções"),
  EXPECTED_RESULT("expectedResult", FieldType.TEXT, "Resultado esperado",
      "resultado esperado"),
  DUE_IN("dueIn", FieldType.DURATION, "Prazo de atendimento", "prazo"),
  ON_EXPIRY("onExpiry", FieldType.CHOICE, "No vencimento",
      "política de vencimento", "expired-path", "open-incident", "reassign"),
  EXPIRY_ASSIGNEE("expiryAssignee", FieldType.ASSIGNEE,
      "Responsável na reatribuição", "responsável na reatribuição"),
  SYSTEM("system", FieldType.TEXT, "Sistema", "sistema"),
  OPERATION("operation", FieldType.TEXT, "Operação", "operação"),
  INPUTS("inputs", FieldType.TEXT, "Entradas", "entradas"),
  OUTPUTS("outputs", FieldType.TEXT, "Saídas esperadas", "saídas"),
  RECIPIENT("recipient", FieldType.TEXT, "Destinatário", "destinatário"),
  CHANNEL("channel", FieldType.CHOICE, "Canal", "canal", "email", "sms",
      "messaging-app", "in-app"),
  CONTENT("content", FieldType.TEXT, "Conteúdo ou modelo", "conteúdo"),
  ACTIVITY_TYPE("activityType", FieldType.ACTIVITY_REFERENCE, "Atividade",
      "atividade"),
  CONNECTION_ID("connectionId", FieldType.CONNECTION_REFERENCE, "Conexão",
      "conexão"),
  INPUT_MAPPINGS("inputMappings", FieldType.DATA_MAPPINGS,
      "Entrada da atividade", "entrada da atividade"),
  EVENT_NAME("eventName", FieldType.TEXT, "Evento aguardado",
      "evento esperado"),
  DEADLINE("deadline", FieldType.DURATION, "Prazo", "prazo da espera"),
  TIMER_MODE("timerMode", FieldType.CHOICE, "Tipo de espera",
      "tipo de espera", "duration", "until"),
  DURATION("duration", FieldType.DURATION, "Duração", "duração"),
  UNTIL("until", FieldType.DATE_TIME, "Data e horário", "data da espera"),
  PAIR_ID("pairId", FieldType.NODE_REFERENCE, "Abertura correspondente",
      "par da junção"),
  EXCEPTION_TRIGGER("exceptionTrigger", FieldType.CHOICE,
      "Gatilho da exceção", "gatilho da exceção", "error", "timeout"),
  TIMEOUT("timeout", FieldType.DURATION, "Tempo limite", "tempo limite"),
  INTERRUPTING("interrupting", FieldType.BOOLEAN, "Interrompe a atividade",
      "interrupção da atividade"),
  EVENT_DEFINITIONS("eventDefinitions", FieldType.EVENT_DEFINITIONS,
      "Definições do evento", "definições do evento"),
  EVENT_DEFINITION_REFS("eventDefinitionRefs",
      FieldType.EVENT_DEFINITION_REFERENCES, "Definições referidas",
      "definições referidas"),
  EVENT_INPUTS("eventInputs", FieldType.EVENT_INPUTS, "Dados lançados",
      "dados lançados"),
  EVENT_OUTPUTS("eventOutputs", FieldType.EVENT_OUTPUTS, "Dados capturados",
      "dados capturados"),
  MESSAGE_REF("messageRef", FieldType.MESSAGE_REFERENCE, "Mensagem",
      "mensagem"),
  OUTPUT_KEY("outputKey", FieldType.DATA_KEY, "Chave dos dados recebidos",
      "chave dos dados recebidos"),
  OPERATION_REF("operationRef", FieldType.OPERATION_REFERENCE,
      "Operação do serviço", "operação do serviço"),
  GOAL("goal", FieldType.TEXT, "Objetivo", "objetivo"),
  PROCESS("process", FieldType.GRAPH, "Canvas interno",
      "desenho do subprocesso"),
  CALLED("called", FieldType.CALLED_PROCESS, "Chamada a outro processo",
      "outros dados"),
  CANCEL_PROPAGATION("cancelPropagation", FieldType.CHOICE,
      "Se a execução mãe for cancelada", "propagação do cancelamento",
      "cancel", "let-finish"),
  OUTCOME("outcome", FieldType.CHOICE, "Desfecho", "desfecho", "completed",
      "rejected", "cancelled", "expired", "other"),
  OUTCOME_LABEL("outcomeLabel", FieldType.TEXT, "Nome do desfecho",
      "nome do desfecho"),
  FIELDS("fields", FieldType.STEP_FIELDS, "Campos a preencher", "campos"),
  COMPENSATION("compensation", FieldType.LONG_TEXT, "O que desfazer",
      "compensação"),
  COMPENSATION_ASSIGNEE("compensationAssignee", FieldType.ASSIGNEE,
      "Quem desfaz", "responsável da compensação"),
  KEY("key", FieldType.DATA_KEY, "Chave nas expressões",
      "chave nas expressões"),
  AUTOMATIC("automatic", FieldType.BOOLEAN,
      "Decidir sozinho pelas condições", "decisão automática"),
  DATA_INPUTS("dataInputs", FieldType.DATA_MAPPINGS, "Dados de entrada",
      "dados de entrada"),
  DATA_OUTPUTS("dataOutputs", FieldType.DATA_MAPPINGS, "Dados de saída",
      "dados de saída"),
  MILESTONE("milestone", FieldType.TEXT, "Marco do quadro",
      "marco do quadro"),
  MAX_PASSES("maxPasses", FieldType.NUMBER, "Máximo de passagens",
      "máximo de passagens"),
  SOURCE("source", FieldType.TEXT, "Lista de origem", "lista de origem"),
  MAX_CONCURRENCY("maxConcurrency", FieldType.NUMBER,
      "Itens ao mesmo tempo", "itens ao mesmo tempo"),
  SUBJECT("subject", FieldType.TEXT, "Assunto", "assunto"),
  PRIORITY("priority", FieldType.TEXT, "Prioridade", "prioridade"),
  CANDIDATES("candidates", FieldType.CANDIDATES, "Candidatos", "candidatos"),
  COLLECTION("collection", FieldType.BOOLEAN, "É uma lista", "lista"),
  ITEM_REF("itemRef", FieldType.ITEM_REFERENCE, "Item de dados",
      "item de dados"),
  SCRIPT_FORMAT("scriptFormat", FieldType.TEXT, "Formato do script",
      "formato do script"),
  SCRIPT("script", FieldType.LONG_TEXT, "Script", "script"),
  REPETITION("repetition", FieldType.REPETITION, "Repetição", "repetição");

  private final String jsonName;
  private final FieldType type;
  private final String label;
  private final String changeText;
  private final List<String> options;

  NodeField(String jsonName, FieldType type, String label, String changeText,
      String... options) {
    this.jsonName = jsonName;
    this.type = type;
    this.label = label;
    this.changeText = changeText;
    this.options = List.of(options);
  }

  public String jsonName() {
    return jsonName;
  }

  public FieldType type() {
    return type;
  }

  public String label() {
    return label;
  }

  /** Nome do campo na lista do que mudou entre duas revisões. */
  public String changeText() {
    return changeText;
  }

  public List<String> options() {
    return options;
  }

  public static Optional<NodeField> fromJsonName(String name) {
    for (NodeField field : values()) {
      if (field.jsonName.equals(name)) {
        return Optional.of(field);
      }
    }
    return Optional.empty();
  }
}
