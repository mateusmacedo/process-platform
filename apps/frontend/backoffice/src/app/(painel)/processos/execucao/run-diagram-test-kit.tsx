import { render, screen } from '@testing-library/react';
import { Activity } from 'react';

import type { Session } from '@/core/session/session';
import type { PanelApi } from '@/shared/api/panel-api';
import type { FakeProcessSeed } from '@/shared/api/process-api-fake';
import {
  type FakeServiceBoard,
  serviceCard,
} from '@/shared/process/board-service-records';
import { begin } from '@/shared/process/engine-test-kit';
import { linearPlan } from '@/shared/process/engine-test-plans';
import type { ProcessRun } from '@/shared/process/run';

import { payloadOfText } from '../document-payload';
import { DOCUMENT_VERSION } from '../model/document';
import { serializeDocument } from '../model/draft';
import { block, link } from '../model/test-graph';
import {
  ServiceProviders,
  type ServiceServer,
  serviceServer,
} from '../service-test-kit';
import { RunDiagram } from './run-diagram';

/** Execução parada na etapa `a` do roteiro em linha (start > a > b > end). */
export const diagramRun = begin(linearPlan);

/** Desenho publicado com os mesmos ids do roteiro em linha. */
const documentText = serializeDocument({
  version: DOCUMENT_VERSION,
  lanes: [],
  graph: {
    nodes: [
      block({ id: 'start', type: 'start', data: { label: 'Início' } }),
      block({ id: 'a', type: 'task', data: { label: 'Separar' } }),
      block({ id: 'b', type: 'task', data: { label: 'Entregar' } }),
      block({ id: 'end', type: 'end', data: { label: 'Fim' } }),
    ],
    edges: [
      link({ source: 'start', target: 'a' }),
      link({ source: 'a', target: 'b' }),
      link({ source: 'b', target: 'end' }),
    ],
  },
});

const diagramDocument = payloadOfText(documentText) ?? {};

/** O processo do serviço, com o desenho publicado na versão da execução (e nas anteriores, com o mesmo desenho). */
const diagramProcess: FakeProcessSeed = {
  id: diagramRun.definitionId,
  name: 'Entrega',
  document: diagramDocument,
  versions: Array.from({ length: diagramRun.version }, () => ({
    document: diagramDocument,
  })),
};

/** O quadro `board-1` com o card `QD-1 Atender o pedido`, que segue a execução dada; sem ela, o card fica sem processo. */
export function boardWith(process: ProcessRun | undefined): FakeServiceBoard {
  const card = serviceCard({
    id: 'card-1',
    title: 'Atender o pedido',
    number: 1,
    process,
  });
  return {
    id: 'board-1',
    name: 'Quadro principal',
    columns: [{ id: 'doing', cards: [card] }],
  };
}

/** Os serviços com o card em `diagramRun` e o processo com o desenho da versão dela. */
export function diagramServer(): ServiceServer {
  return serviceServer({
    boards: [boardWith(diagramRun)],
    processes: [diagramProcess],
  });
}

export function openAddress(search: string): void {
  window.history.replaceState(null, '', `/processos/execucao${search}`);
}

export interface RouteProps {
  readonly visible: boolean;
  readonly api: PanelApi;
  /** Sem ela, a sessão no workspace do serviço simulado. */
  readonly session?: Session;
}

/** Rota que o Next esconde ao navegar para outra, sem desmontar. */
export function Route({ visible, api, session }: Readonly<RouteProps>) {
  return (
    <Activity mode={visible ? 'visible' : 'hidden'}>
      <ServiceProviders api={api} session={session}>
        <RunDiagram />
      </ServiceProviders>
    </Activity>
  );
}

/** O diagrama visível sobre o serviço dado; sem ele, o de `diagramServer`. */
export function renderDiagram(
  setup: ServiceServer = diagramServer(),
): ServiceServer {
  render(<Route visible api={setup.api} />);
  return setup;
}

export async function alertText(): Promise<string | null> {
  return (await screen.findByRole('alert')).textContent;
}

export function backLink(name: string): HTMLElement {
  return screen.getByRole('link', { name });
}
