import type { ReactNode } from 'react';
import type { Session } from '@/core/session/session';
import { SessionProvider } from '@/core/session/session-context';
import { SwitchGuardProvider } from '@/core/session/switch-guards';
import { createFakeAssistanceApi } from '@/shared/api/assistance-api-fake';
import type { AutomationApi } from '@/shared/api/automation-api';
import type { BindingApi } from '@/shared/api/binding-api';
import type { BoardApi } from '@/shared/api/board-api';
import type { CardApi } from '@/shared/api/card-api';
import { fakeConnectionApi } from '@/shared/api/connection-api-fake';
import type { PanelApi } from '@/shared/api/panel-api';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import type { ProcessApi } from '@/shared/api/process-api';
import type { RunApi } from '@/shared/api/run-api';
import type { TaskApi } from '@/shared/api/task-api';

export const TEST_WORKSPACE_ID = 'w-1';

/** O que a pessoa do teste pode fazer com processos, quando o teste não restringe. */
export const PROCESS_PERMISSION_NAMES: readonly string[] = [
  'processes:read',
  'processes:create',
  'processes:update',
  'processes:publish',
];

/**
 * A API do painel de um teste que só usa os processos; o quadro, os cartões, os vínculos, as tarefas e as execuções
 * ficam sem rota. As conexões ficam num falso vazio, porque o editor as lê ao abrir.
 */
export function panelApiOf(processes: ProcessApi): PanelApi {
  return {
    board: {} as BoardApi,
    cards: {} as CardApi,
    processes,
    bindings: {} as BindingApi,
    tasks: {} as TaskApi,
    runs: {} as RunApi,
    connections: fakeConnectionApi(),
    automations: {} as AutomationApi,
    webhooks: {} as PanelApi['webhooks'],
    inboundIntegrations: {} as PanelApi['inboundIntegrations'],
    migrations: {} as PanelApi['migrations'],
    assistance: createFakeAssistanceApi(),
    explanations: {} as PanelApi['explanations'],
  };
}

/** A sessão de quem está logado no workspace do teste; com `null`, sem workspace ativo. */
export function testSession(
  workspaceId: string | null = TEST_WORKSPACE_ID,
  permissions: readonly string[] = PROCESS_PERMISSION_NAMES,
): Session {
  const workspace =
    workspaceId === null
      ? undefined
      : { id: workspaceId, name: 'Operações', permissions };
  return {
    status: 'ready',
    user: { displayName: 'Ana' },
    permissions: new Set(permissions),
    workspaces: workspace === undefined ? [] : [workspace],
    activeWorkspace: workspace,
    reload: () => undefined,
  };
}

export interface ProcessProvidersProps {
  /** Os processos do serviço. */
  readonly processes: ProcessApi;
  /** O workspace ativo; com `null`, sem nenhum. Sem ele, o do teste. */
  readonly workspaceId?: string | null;
  /** As permissões da pessoa no workspace; por padrão, todas as de processo. */
  readonly permissions?: readonly string[];
  readonly children: ReactNode;
}

/** A sessão e a API do painel, como o shell as entrega às telas de processos. */
export function ProcessProviders({
  processes,
  workspaceId = TEST_WORKSPACE_ID,
  permissions = PROCESS_PERMISSION_NAMES,
  children,
}: Readonly<ProcessProvidersProps>) {
  return (
    <SessionProvider value={testSession(workspaceId, permissions)}>
      <PanelApiProvider value={panelApiOf(processes)}>
        <SwitchGuardProvider>{children}</SwitchGuardProvider>
      </PanelApiProvider>
    </SessionProvider>
  );
}
