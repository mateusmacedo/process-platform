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
  'executions:override-check': 'Concluir sem a conferência por API',
  'tasks:read': 'Ver tarefas',
  'tasks:assign': 'Atribuir tarefas',
  'tasks:complete': 'Concluir tarefas',
  'suggestions:read': 'Ver sugestões de outras pessoas',
  'suggestions:manage': 'Cancelar sugestões de outras pessoas',
};

export function permissionLabel(code: string): string {
  return PERMISSION_LABELS[code] ?? code;
}

/** O que a permissão deixa fazer, para as que o nome sozinho não explica. */
const PERMISSION_HINTS: Readonly<Record<string, string>> = {
  'suggestions:read':
    'Ver os pedidos à operação assistida feitos por outras pessoas do espaço.',
  'suggestions:manage':
    'Cancelar ou parar pedidos de outras pessoas. Pede também a permissão de vê-los.',
};

export function permissionHint(code: string): string | undefined {
  return PERMISSION_HINTS[code];
}
