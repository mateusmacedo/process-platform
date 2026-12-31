import {
  act,
  type BoundFunctions,
  fireEvent,
  type queries,
  type RenderResult,
  render,
  within,
} from '@testing-library/react';

import { SessionProvider } from '@/core/session/session-context';
import { SwitchGuardProvider } from '@/core/session/switch-guards';
import {
  createFakeAssistanceApi,
  type FakeAssistanceApi,
} from '@/shared/api/assistance-api-fake';
import type { SuggestionOperation } from '@/shared/api/assistance-contract';
import { PanelApiProvider } from '@/shared/api/panel-api-context';
import {
  type FakeProcessApi,
  fakeProcessApi,
} from '@/shared/api/process-api-fake';
import {
  PROCESS_PERMISSION_NAMES,
  panelApiOf,
  testSession,
} from '@/shared/process/process-providers-test-kit';

import { panelNodeTypes } from '../block-catalog-test-kit';
import type { Lane } from '../model/document';
import { sampleProcess } from '../model/sample-process';
import { ProcessWorkspace } from '../process-workspace';
import { twoProcesses } from '../workspace-test-kit';

export const TEXT = 'Os pedidos de valor alto passam pela Diretoria.';
export const PACE_MS = 250;
const SPARE_STEPS = 1;
const FIRST_READ_MS = 1_000;
export const APPLY = 'Aplicar ao rascunho';

interface Setup {
  readonly processes?: FakeProcessApi;
  readonly assistance?: FakeAssistanceApi;
  readonly enabled?: boolean;
  readonly permissions?: readonly string[];
  readonly lastActive?: string;
  readonly workspaceId?: string;
  readonly personId?: string;
}

function newAssistance(enabled: boolean): FakeAssistanceApi {
  const assistance = createFakeAssistanceApi();
  if (enabled) {
    assistance.enable('w-1');
  }
  return assistance;
}

function sessionOf({ workspaceId = 'w-1', personId, permissions }: Setup) {
  const session = testSession(
    workspaceId,
    permissions ?? PROCESS_PERMISSION_NAMES,
  );
  return personId === undefined
    ? session
    : { ...session, user: { displayName: 'Ana', personId } };
}

function spiedAssistance(fake: FakeAssistanceApi) {
  return {
    ...fake,
    requestSuggestion: vi.fn(fake.requestSuggestion),
    readSuggestion: vi.fn(fake.readSuggestion),
    stopSuggestion: vi.fn(fake.stopSuggestion),
    resolveSuggestion: vi.fn<FakeAssistanceApi['resolveSuggestion']>(
      (command) => fake.resolveSuggestion(command),
    ),
  };
}

export interface Screen {
  readonly view: RenderResult;
  readonly scope: BoundFunctions<typeof queries>;
  readonly processes: FakeProcessApi;
  readonly fake: FakeAssistanceApi;
  readonly assistance: ReturnType<typeof spiedAssistance>;
}

export async function openWorkspace(setup: Setup = {}): Promise<Screen> {
  const processes = setup.processes ?? fakeProcessApi(twoProcesses());
  processes.setNodeTypes(panelNodeTypes());
  const fake = setup.assistance ?? newAssistance(setup.enabled ?? true);
  const assistance = spiedAssistance(fake);
  window.history.replaceState(null, '', '/processos');
  const view = render(
    <SessionProvider value={sessionOf(setup)}>
      <PanelApiProvider value={{ ...panelApiOf(processes), assistance }}>
        <SwitchGuardProvider>
          <ProcessWorkspace
            sample={sampleProcess}
            activeStore={{
              load: () => setup.lastActive ?? null,
              save: () => undefined,
            }}
          />
        </SwitchGuardProvider>
      </PanelApiProvider>
    </SessionProvider>,
  );
  const scope = within(view.container);
  const canvas = () => scope.getByLabelText('Canvas do processo');
  await (vi.isFakeTimers()
    ? until(canvas)
    : scope.findByLabelText('Canvas do processo'));
  return { view, scope, processes, fake, assistance };
}

export function body() {
  return within(document.body);
}

export async function pass(milliseconds: number) {
  await act(async () => {
    await vi.advanceTimersByTimeAsync(milliseconds);
  });
}

/** WHY: cada leitura que falha descreve a página inteira no erro, e isso é caro; o passo é o ritmo da tela. */
export async function until<T>(read: () => T): Promise<T> {
  for (let attempt = 0; attempt < 20; attempt += 1) {
    try {
      return read();
    } catch {
      await pass(PACE_MS);
    }
  }
  return read();
}

/** WHY: a promessa faz o `act` esperar o que o clique dispara. */
function click(button: HTMLElement) {
  return act(() => Promise.resolve(fireEvent.click(button)));
}

export async function press(name: string | RegExp, scope = body()) {
  const button = await until(() => scope.getByRole('button', { name }));
  await click(button);
}

export async function pressNow(name: string, scope = body()) {
  const button = await scope.findByRole('button', { name });
  await click(button);
}

export async function createForDescription(screen: Screen) {
  fireEvent.click(
    await screen.scope.findByRole('button', { name: 'Descrever processo' }),
  );
  const dialog = await body().findByRole('dialog');
  fireEvent.change(within(dialog).getByLabelText('Nome do processo'), {
    target: { value: 'Compras com alçada' },
  });
  await click(
    within(dialog).getByRole('button', { name: 'Criar rascunho e descrever' }),
  );
  await body().findByRole('textbox', { name: /descri/i });
}

export async function ask() {
  vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout', 'Date'] });
  fireEvent.change(body().getByRole('textbox', { name: /descri/i }), {
    target: { value: TEXT },
  });
  await press(/^gerar/i);
}

export async function describing(setup: Setup = {}): Promise<Screen> {
  const screen = await openWorkspace(setup);
  await createForDescription(screen);
  await ask();
  return screen;
}

export function operation(
  values: Partial<SuggestionOperation> & Pick<SuggestionOperation, 'type'>,
): SuggestionOperation {
  return {
    id: '',
    nodeId: '',
    port: '',
    targetId: '',
    edgeId: '',
    branchId: '',
    fieldId: '',
    kind: '',
    label: '',
    source: '',
    fieldType: '',
    key: '',
    required: false,
    options: [],
    dataNodeId: '',
    dataKey: '',
    operator: '',
    value: '',
    assignee: '',
    ...values,
  };
}

export function step(id: string, kind: string, label: string) {
  return operation({ type: 'addStep', id, kind, label });
}

export function connect(nodeId: string, port: string, targetId: string) {
  return operation({ type: 'connect', nodeId, port, targetId });
}

export const PROPOSAL: readonly (readonly [SuggestionOperation, string])[] = [
  [step('n1', 'start', 'Início'), ''],
  [step('n2', 'human-task', 'Informar pedido'), 'informa o valor'],
  [connect('n1', 'out', 'n2'), ''],
  [step('n3', 'approval', 'Aprovação Diretoria'), ''],
  [connect('n2', 'out', 'n3'), ''],
  [step('n4', 'end', 'Fim'), ''],
  [connect('n3', 'approved', 'n4'), ''],
  [operation({ type: 'setAssignee', nodeId: 'n3', assignee: 'Diretoria' }), ''],
];

export function send(
  screen: Screen,
  proposed: typeof PROPOSAL = PROPOSAL,
  suggestion = 's-1',
) {
  for (const [added, sourceExcerpt] of proposed) {
    screen.fake.addPart(suggestion, {
      kind: 'operation',
      sourceExcerpt,
      content: { operations: [added], openQuestions: [] },
    });
  }
}

export function finish(screen: Screen, suggestion = 's-1') {
  screen.fake.finish(suggestion, { status: 'ready' });
}

export function preview() {
  return within(body().getByRole('region', { name: /proposta/i }));
}

export function inPreview(label: string) {
  return body()
    .queryByRole('region', { name: /proposta/i })
    ?.textContent?.includes(label);
}

/** WHY: a revelação agenda a parte seguinte depois do render, então cada passo entrega uma; sem canal, a primeira leitura só vem depois de um segundo. */
export async function reveal(parts: number = PROPOSAL.length) {
  await pass(FIRST_READ_MS);
  for (let step = 0; step < parts + SPARE_STEPS; step += 1) {
    await pass(PACE_MS);
  }
}

export async function previewReady(setup: Setup = {}): Promise<Screen> {
  const screen = await describing(setup);
  send(screen);
  finish(screen);
  await reveal();
  await until(() => preview().getByText('Aprovação Diretoria'));
  return screen;
}

export function button(name: string) {
  return body().getByRole('button', { name }) as HTMLButtonElement;
}

export function canvasText() {
  return body().getByLabelText('Canvas do processo').textContent;
}

export function createdId(processes: FakeProcessApi) {
  return processes.summaries().at(-1)?.id as string;
}

export function savedDraft(processes: FakeProcessApi) {
  return JSON.stringify(processes.draftOf(createdId(processes))?.document);
}

export function saves(processes: FakeProcessApi) {
  return processes.calls.filter((call) => call.startsWith('saveDraft'));
}

export function resolutionsOf(screen: Screen) {
  return screen.assistance.resolveSuggestion.mock.calls.map(
    ([command]) => command.body,
  );
}

/** O serviço em que o rascunho criado para a descrição já nasce com este desenho. */
export function processesWith(
  graph: object,
  lanes: readonly Lane[] = [],
): FakeProcessApi {
  const processes = fakeProcessApi(twoProcesses());
  return {
    ...processes,
    createProcess: (command) =>
      processes.createProcess({
        ...command,
        document: { version: 2, lanes, graph },
      }),
  };
}
