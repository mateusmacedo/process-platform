/**
 * O texto de tela de cada motivo que impede a migração de uma execução. Os códigos e os textos vêm do `MigrationBlock`
 * do núcleo do `run`; um código que o painel não conhece cai no próprio código, para a tela não esconder o motivo.
 */
const MIGRATION_BLOCK_TEXTS: Readonly<Record<string, string>> = {
  run_not_paused: 'A execução não está pausada em um ponto seguro.',
  request_pending: 'Há um pedido pendente na execução.',
  incident_open: 'Há um incidente aberto na execução.',
  ad_hoc_activity_open:
    'Há uma atividade avulsa aberta na execução. Conclua ou cancele antes de migrar.',
  run_is_child:
    'A execução é filha de outra; a migração é feita na execução mãe.',
  child_run_in_progress: 'A execução tem uma execução filha em curso.',
  not_single_waiting_step: 'A execução não espera em exatamente uma etapa.',
  activation_id_invalid: 'A ficha em espera não tem um número válido.',
  milestone_or_capacity_wait:
    'A etapa aguarda marco ou vaga, e essa espera não migra.',
  step_unknown: 'A etapa em espera não existe na versão de origem.',
  inside_block:
    'A etapa está dentro de um bloco (subprocesso, para cada ou laço).',
  in_parallel_branch:
    'A etapa está num ramo paralelo, à espera dos outros ramos.',
  automatic_step: 'A etapa é automática; retomá-la repetiria o efeito.',
  semantics_differ:
    'A etapa espera de outro jeito entre a versão de origem e a de destino.',
  pause_gate_residue:
    'Há uma etapa ativa sem ficha aberta; a pausa não está limpa.',
  node_unmapped: 'A etapa atual não tem correspondente no mapa do plano.',
  target_not_resumable:
    'A etapa de destino não aceita a retomada nesta versão.',
  target_inactive: 'A versão de destino não está ativa.',
  assignee_unresolved: 'O responsável da tarefa aberta não foi encontrado.',
  data_invalid: 'Os dados levados não validam na versão de destino.',
  data_missing: 'A versão de destino lê dado de uma etapa que não tem dado.',
  repetition_in_progress:
    'Uma etapa que se repete está em curso. Conclua as instâncias dela antes de migrar.',
};

/** O texto de tela de um motivo; um código desconhecido volta como está. */
export function migrationBlockText(code: string): string {
  return Object.hasOwn(MIGRATION_BLOCK_TEXTS, code)
    ? (MIGRATION_BLOCK_TEXTS[code] as string)
    : code;
}
