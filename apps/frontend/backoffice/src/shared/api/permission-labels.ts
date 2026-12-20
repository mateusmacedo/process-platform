/** Os nomes de tela das permissões do catálogo do `access`; um código novo aparece como veio até ganhar nome aqui. */
const PERMISSION_LABELS: Readonly<Record<string, string>> = {
  'workspace:manage': 'Administrar o espaço',
  'roles:manage': 'Gerenciar papéis',
  'members:manage': 'Gerenciar membros',
  'boards:read': 'Ver quadros',
  'boards:create': 'Criar quadros',
  'boards:update': 'Alterar quadros',
  'boards:delete': 'Excluir quadros',
  'processes:read': 'Ver processos',
  'processes:create': 'Criar processos',
  'processes:update': 'Alterar processos',
  'processes:publish': 'Publicar processos',
  'executions:read': 'Ver execuções',
  'executions:start': 'Iniciar execuções',
  'executions:manage': 'Gerenciar execuções',
  'executions:migrate': 'Migrar execuções',
  'tasks:read': 'Ver tarefas',
  'tasks:assign': 'Atribuir tarefas',
  'tasks:complete': 'Concluir tarefas',
};

export function permissionLabel(code: string): string {
  return PERMISSION_LABELS[code] ?? code;
}
