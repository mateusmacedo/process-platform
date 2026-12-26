package dev.processplatform.run.core.domain.model;

/**
 * Por que uma execução não migra. O código é estável e o texto é o que a
 * tela mostra no relatório da análise.
 */
public enum MigrationBlock {
  RUN_NOT_PAUSED("run_not_paused",
      "A execução não está pausada em um ponto seguro."),
  REQUEST_PENDING("request_pending",
      "Há um pedido pendente na execução."),
  INCIDENT_OPEN("incident_open",
      "Há um incidente aberto na execução."),
  AD_HOC_ACTIVITY_OPEN("ad_hoc_activity_open",
      "Há uma atividade avulsa aberta na execução. Conclua ou cancele antes de"
          + " migrar."),
  RUN_IS_CHILD("run_is_child",
      "A execução é filha de outra; a migração é feita na execução mãe."),
  CHILD_RUN_IN_PROGRESS("child_run_in_progress",
      "A execução tem uma execução filha em curso."),
  NOT_SINGLE_WAITING_STEP("not_single_waiting_step",
      "A execução não espera em exatamente uma etapa."),
  ACTIVATION_ID_INVALID("activation_id_invalid",
      "A ficha em espera não tem um número válido."),
  MILESTONE_OR_CAPACITY_WAIT("milestone_or_capacity_wait",
      "A etapa aguarda marco ou vaga, e essa espera não migra."),
  STEP_UNKNOWN("step_unknown",
      "A etapa em espera não existe na versão de origem."),
  INSIDE_BLOCK("inside_block",
      "A etapa está dentro de um bloco (subprocesso, para cada ou laço)."),
  IN_PARALLEL_BRANCH("in_parallel_branch",
      "A etapa está num ramo paralelo, à espera dos outros ramos."),
  AUTOMATIC_STEP("automatic_step",
      "A etapa é automática; retomá-la repetiria o efeito."),
  SEMANTICS_DIFFER("semantics_differ",
      "A etapa espera de outro jeito entre a versão de origem e a de destino."),
  PAUSE_GATE_RESIDUE("pause_gate_residue",
      "Há uma etapa ativa sem ficha aberta; a pausa não está limpa."),
  NODE_UNMAPPED("node_unmapped",
      "A etapa atual não tem correspondente no mapa do plano."),
  TARGET_NOT_RESUMABLE("target_not_resumable",
      "A etapa de destino não aceita a retomada nesta versão."),
  TARGET_INACTIVE("target_inactive",
      "A versão de destino não está ativa."),
  ASSIGNEE_UNRESOLVED("assignee_unresolved",
      "O responsável da tarefa aberta não foi encontrado."),
  DATA_INVALID("data_invalid",
      "Os dados levados não validam na versão de destino."),
  DATA_MISSING("data_missing",
      "A versão de destino lê dado de uma etapa que não tem dado."),
  REPETITION_IN_PROGRESS("repetition_in_progress",
      "Uma etapa que se repete está em curso. Conclua as instâncias dela antes"
          + " de migrar.");

  private final String code;
  private final String message;

  MigrationBlock(String code, String message) {
    this.code = code;
    this.message = message;
  }

  public String code() {
    return code;
  }

  public String message() {
    return message;
  }
}
