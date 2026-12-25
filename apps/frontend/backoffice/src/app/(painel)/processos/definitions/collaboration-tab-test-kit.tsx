import { render, screen } from '@testing-library/react';
import { useRef, useState } from 'react';

import {
  type FakePartnerApi,
  fakePartner,
  fakePartnerApi,
} from '@/shared/api/partner-api-fake';
import {
  type FakeProcessApi,
  fakeProcessApi,
} from '@/shared/api/process-api-fake';
import { ProcessProviders } from '@/shared/process/process-providers-test-kit';

import {
  CallableProcessesProvider,
  type CallableSource,
  NO_CALLABLE_PROCESSES,
} from '../callable-processes';
import type { DeclarationChange } from '../declaration-commands';
import type { Collaboration } from '../model/collaboration';
import {
  nodeTypesWithSides,
  SHOP_GRAPH,
} from '../model/collaboration-test-kit';
import { type Declarations, EMPTY_DECLARATIONS } from '../model/declarations';
import type { ProcessIssue } from '../model/issues';
import { CollaborationTab } from './collaboration-tab';

export const COMPANY = fakePartner({
  partnerId: 'pe-aurora',
  name: 'Papelaria Aurora',
});
export const ROLE = fakePartner({
  partnerId: 'pr-banco',
  type: 'role',
  name: 'Banco',
});

export interface RenderTabParams {
  /** A colaboração do rascunho; sem ela, o processo não conversa com ninguém. */
  readonly initial?: Collaboration;
  readonly issues?: readonly ProcessIssue[];
  readonly readOnly?: boolean;
  readonly processName?: string;
  /** O cadastro de parceiros; sem ele, com uma empresa e um papel. */
  readonly partners?: FakePartnerApi;
  /** O serviço `process`; sem ele, com o catálogo de nós de verdade. */
  readonly processes?: FakeProcessApi;
  readonly callable?: CallableSource;
  readonly permissions?: readonly string[];
  /** O workspace ativo; com `null`, sem nenhum. */
  readonly workspaceId?: string | null;
}

export interface RenderedTab {
  /** A colaboração do rascunho depois das mudanças da tela. */
  readonly collaboration: () => Collaboration | undefined;
}

interface HarnessProps extends RenderTabParams {
  readonly partnerApi: FakePartnerApi;
  readonly seen: { current: Declarations };
}

function Harness({
  initial,
  issues = [],
  readOnly = false,
  processName,
  partnerApi,
  seen,
}: Readonly<HarnessProps>) {
  const [declarations, setDeclarations] = useState<Declarations>({
    ...EMPTY_DECLARATIONS,
    collaboration: initial,
  });
  const created = useRef(0);
  seen.current = declarations;
  return (
    <CollaborationTab
      declarations={declarations}
      graph={SHOP_GRAPH}
      issues={issues}
      readOnly={readOnly}
      processName={processName}
      partnerApi={partnerApi}
      editor={{
        changeDeclarations: ({ update }: DeclarationChange) =>
          setDeclarations(update),
        createId: () => `novo-${++created.current}`,
        pinDataKeys: () => {},
        canUndo: false,
        canRedo: false,
        undo: () => {},
        redo: () => {},
      }}
    />
  );
}

/** O serviço `process` com o catálogo de nós que diz o lado de cada tipo. */
export function processesWithSides(): FakeProcessApi {
  const api = fakeProcessApi();
  api.setNodeTypes(nodeTypesWithSides());
  return api;
}

/** A aba da colaboração sobre um rascunho em memória, com o desenho da loja. */
export function renderTab(params: RenderTabParams = {}): RenderedTab {
  const {
    partners = fakePartnerApi([COMPANY, ROLE]),
    processes = processesWithSides(),
    callable = NO_CALLABLE_PROCESSES,
  } = params;
  const seen: { current: Declarations } = { current: EMPTY_DECLARATIONS };
  render(
    <ProcessProviders
      processes={processes}
      permissions={params.permissions}
      workspaceId={params.workspaceId}
    >
      <CallableProcessesProvider value={callable}>
        <Harness {...params} partnerApi={partners} seen={seen} />
      </CallableProcessesProvider>
    </ProcessProviders>,
  );
  return { collaboration: () => seen.current.collaboration };
}

/** Um participante ou um fluxo da aba, pelo título dele. */
export function card(name: string): HTMLElement {
  return screen.getByRole('region', { name });
}

/** Espera a leitura dos parceiros e do catálogo de nós chegar à tela. */
export async function settleReadings() {
  await screen.findAllByRole('checkbox', { name: 'Papelaria Aurora' });
}
