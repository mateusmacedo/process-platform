import { render, screen, waitFor, within } from '@testing-library/react';

import {
  type FakeProcessApi,
  type FakeProcessSeed,
  fakeProcessApi,
} from '@/shared/api/process-api-fake';
import type { NodeType } from '@/shared/api/process-contract';
import { ProcessProviders } from '@/shared/process/process-providers-test-kit';
import type { WorkspaceDetailsReader } from '@/shared/process/workspace-directory';
import type { ActiveProcessStore } from './active-process-store';
import { payloadOfText, sampleDocument } from './document-payload';
import { BLOCK_SPECS } from './model/block-specs';
import type { Graph, InputLimit } from './model/blocks';
import { DOCUMENT_VERSION } from './model/document';
import { serializeDocument } from './model/draft';
import { sampleProcess } from './model/sample-process';
import { ProcessWorkspace } from './process-workspace';

/** O nome do processo que já tem uma versão publicada nos testes. */
export const PUBLISHED_NAME = 'Processo de exemplo';

/** O exemplo com outro nome na etapa, para distinguir os dois processos no canvas. */
export const purchaseGraph: Graph = {
  ...sampleProcess,
  nodes: sampleProcess.nodes.map((node) =>
    node.id === 'task-1'
      ? { ...node, data: { ...node.data, label: 'Etapa de compras' } }
      : node,
  ),
};

const INPUT_LIMITS: Readonly<Record<InputLimit, number | null>> = {
  none: 0,
  one: 1,
  many: null,
};

/** O catálogo de nós que o serviço devolve, com os mesmos tipos e limites que o painel conhece. */
export function panelNodeTypes(): NodeType[] {
  return BLOCK_SPECS.map((spec) => ({
    kind: spec.kind,
    inputLimit: INPUT_LIMITS[spec.input],
    outputMode: spec.output,
    ports: [],
    fields: [],
  }));
}

export function documentText(graph: Graph): string {
  return serializeDocument({ version: DOCUMENT_VERSION, lanes: [], graph });
}

/** O documento que o serviço guarda para um desenho. */
export function documentOf(graph: Graph) {
  return payloadOfText(documentText(graph)) ?? {};
}

/**
 * Dois processos: "Meu processo" (`p-1`, só rascunho, com a etapa de compras) e o exemplo já publicado (`p-2`, uma
 * versão igual ao rascunho).
 */
export function twoProcesses(): readonly FakeProcessSeed[] {
  return [
    { name: 'Meu processo', document: documentOf(purchaseGraph) },
    {
      name: PUBLISHED_NAME,
      document: sampleDocument(sampleProcess),
      versions: [{}],
    },
  ];
}

export interface WorkspaceSetup {
  /** O serviço simulado; sem ele, um com `twoProcesses`. */
  readonly api?: FakeProcessApi;
  readonly lastActive?: string | null;
  readonly url?: string;
  /** Espera o seletor de processos aparecer; `false` quando a leitura do catálogo vai falhar. */
  readonly waitReady?: boolean;
  /** Espera o editor montar; `false` quando não há processo para abrir. */
  readonly withEditor?: boolean;
  /** O workspace ativo; com `null`, sem nenhum. */
  readonly workspaceId?: string | null;
  /** As permissões da pessoa no workspace; por padrão, todas as de processo. */
  readonly permissions?: readonly string[];
  /** Os papéis e os membros do workspace; por padrão, o `access` do painel, que o teste não chama sem papel ou pessoa. */
  readonly people?: WorkspaceDetailsReader;
}

export interface RenderedWorkspace {
  readonly api: FakeProcessApi;
  readonly lastActive: () => string | null;
}

/** Espera a validação do desenho atual voltar: enquanto ela não volta, publicar fica desligado. */
export async function settleValidation() {
  await waitFor(
    () => expect(screen.queryByText('Validando o processo…')).toBeNull(),
    { timeout: 3000 },
  );
}

/** A página de processos sobre o serviço `process` simulado. */
export async function renderWorkspace(
  setup: WorkspaceSetup = {},
): Promise<RenderedWorkspace> {
  const api = setup.api ?? fakeProcessApi(twoProcesses());
  api.setNodeTypes(panelNodeTypes());
  let lastActive = setup.lastActive ?? null;
  const activeStore: ActiveProcessStore = {
    load: () => lastActive,
    save: (definitionId) => {
      lastActive = definitionId;
    },
  };
  window.history.replaceState(null, '', setup.url ?? '/processos');
  render(
    <ProcessProviders
      processes={api}
      workspaceId={setup.workspaceId}
      permissions={setup.permissions}
    >
      <ProcessWorkspace
        sample={sampleProcess}
        activeStore={activeStore}
        people={setup.people}
      />
    </ProcessProviders>,
  );
  await waitForWorkspace(setup);
  return { api, lastActive: () => lastActive };
}

/** Espera o que o `setup` pede: o seletor de processos e, com processo para abrir, o editor. */
async function waitForWorkspace(setup: WorkspaceSetup) {
  if (setup.waitReady === false) {
    return;
  }
  await screen.findByLabelText('Processo');
  if (setup.withEditor === false) {
    return;
  }
  await screen.findByLabelText('Canvas do processo');
  await settleValidation();
}

export function canvas() {
  return screen.getByLabelText('Canvas do processo');
}

export function processSelect() {
  return screen.getByLabelText('Processo') as HTMLSelectElement;
}

export function draftStatus() {
  return screen.getByText(/rascunho|Alterações|Salvando/i, {
    selector: 'output',
  }).textContent;
}

/** Espera o texto aparecer no canvas, que some e volta enquanto o editor troca de processo. */
export async function findCanvasText(text: string) {
  return waitFor(() => within(canvas()).getByText(text));
}

export function button(name: string) {
  return screen.getByRole('button', { name }) as HTMLButtonElement;
}
