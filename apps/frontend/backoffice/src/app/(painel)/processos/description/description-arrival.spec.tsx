import { act, fireEvent } from '@testing-library/react';

import { mockReactFlow } from '../react-flow-test-setup';
import {
  APPLY,
  ask,
  body,
  button,
  createdId,
  createForDescription,
  describing,
  finish,
  inPreview,
  openWorkspace,
  PACE_MS,
  PROPOSAL,
  pass,
  press,
  pressNow,
  previewReady,
  processesWith,
  reveal,
  type Screen,
  send,
  step,
  until,
} from './description-test-kit';

mockReactFlow();

const CANVAS = { width: 800, height: 600 };
const FAR_BLOCKS = 6;
const measured = {
  width: Object.getOwnPropertyDescriptor(HTMLElement.prototype, 'offsetWidth'),
  height: Object.getOwnPropertyDescriptor(
    HTMLElement.prototype,
    'offsetHeight',
  ),
};

/** WHY: o mock mede o canvas como 1×1, e a câmera não age num canvas sem espaço. */
function measureCanvas() {
  for (const side of ['width', 'height'] as const) {
    const property = side === 'width' ? 'offsetWidth' : 'offsetHeight';
    Object.defineProperty(HTMLElement.prototype, property, {
      configurable: true,
      get(this: HTMLElement) {
        return this.classList.contains('react-flow__renderer')
          ? CANVAS[side]
          : measured[side]?.get?.call(this);
      },
    });
  }
}

function restoreMeasures() {
  Object.defineProperty(HTMLElement.prototype, 'offsetWidth', {
    ...measured.width,
  });
  Object.defineProperty(HTMLElement.prototype, 'offsetHeight', {
    ...measured.height,
  });
}

const originalMatchMedia = window.matchMedia;

function preferReducedMotion() {
  window.matchMedia = ((query: string) => ({
    matches: query.includes('prefers-reduced-motion'),
    media: query,
    addEventListener: () => undefined,
    removeEventListener: () => undefined,
    addListener: () => undefined,
    removeListener: () => undefined,
  })) as unknown as typeof window.matchMedia;
}

afterEach(() => {
  restoreMeasures();
  window.matchMedia = originalMatchMedia;
  vi.useRealTimers();
  window.sessionStorage.clear();
  window.history.replaceState(null, '', '/');
});

interface Drawn {
  readonly id: string;
  readonly name: string;
  readonly place: string;
  readonly proposed: boolean;
}

function drawn(screen: Screen): readonly Drawn[] {
  const nodes =
    screen.view.container.querySelectorAll<HTMLElement>('.react-flow__node');
  return [...nodes].map((node) => ({
    id: node.dataset.id ?? '',
    name: node.getAttribute('aria-label') ?? '',
    place: node.style.transform,
    proposed: node.classList.contains('process-editor__proposed'),
  }));
}

function announced(): string {
  return body()
    .getAllByRole('status')
    .map((region) => region.textContent)
    .join(' ');
}

interface Frame {
  readonly nodes: readonly Drawn[];
  readonly status: string;
}

async function revealed(screen: Screen): Promise<readonly Frame[]> {
  const frames: Frame[] = [];
  for (let passed = 0; passed < PROPOSAL.length * 2; passed += 1) {
    await pass(PACE_MS);
    frames.push({ nodes: drawn(screen), status: announced() });
  }
  return frames;
}

/** A proposta inteira já no serviço, e um quadro da tela a cada passo da revelação. */
async function watched(screen: Screen): Promise<readonly Frame[]> {
  send(screen);
  finish(screen);
  return revealed(screen);
}

/** Como `watched`, com a geração ainda em curso: nada é organizado. */
async function arriving(screen: Screen): Promise<readonly Frame[]> {
  send(screen);
  return revealed(screen);
}

/** WHY: o React Flow só enquadra no quadro seguinte do navegador, que o relógio falso não adianta. */
function nextFrame() {
  return act(
    () =>
      new Promise<void>((resolve) => {
        requestAnimationFrame(() => requestAnimationFrame(() => resolve()));
      }),
  );
}

/** WHY: com animação, o jsdom derruba o desenho no primeiro quadro; o e2e cobre a câmera animada num navegador. */
async function arrivedInStillCanvas(): Promise<Screen> {
  preferReducedMotion();
  measureCanvas();
  const screen = await describing();
  await arriving(screen);
  await nextFrame();
  return screen;
}

async function finished(screen: Screen) {
  finish(screen);
  await reveal();
  await nextFrame();
}

function newcomers(before: Frame | undefined, after: Frame) {
  const known = new Set(before?.nodes.map((node) => node.id));
  return after.nodes.filter((node) => !known.has(node.id));
}

function viewOf(screen: Screen): string | undefined {
  return screen.view.container.querySelector<HTMLElement>(
    '.react-flow__viewport',
  )?.style.transform;
}

function numbers(transform: string | undefined): readonly number[] {
  return (transform?.match(/-?[\d.]+/g) ?? []).map(Number);
}

/**
 * WHY: o canvas enquadra sozinho o primeiro bloco, então a vista de partida é a do segundo; com a transição em curso a vista fica a meio caminho,
 * sem nenhum bloco no centro.
 */
function centered(screen: Screen, node: Drawn): boolean {
  const [x = 0, y = 0, zoom = 1] = numbers(viewOf(screen));
  const [left = 0, top = 0] = numbers(node.place);
  return (
    Math.abs(x + left * zoom - CANVAS.width / 2) < 5 &&
    Math.abs(y + top * zoom - CANVAS.height / 2) < 5
  );
}

function farBlocks() {
  return Array.from(
    { length: FAR_BLOCKS },
    (_, index) => [step(`x${index}`, 'end', `Outro fim ${index}`), ''] as const,
  );
}

interface SavedNode {
  readonly id: string;
  readonly data: {
    readonly label: string;
    readonly process: { readonly nodes: readonly SavedNode[] };
  };
}

interface Saved {
  readonly graph: { readonly nodes: readonly SavedNode[] };
}

const SUBPROCESS = {
  nodes: [
    {
      id: 'sub',
      type: 'subprocess',
      position: { x: 0, y: 0 },
      data: { label: 'Compra', process: { nodes: [], edges: [] } },
    },
  ],
  edges: [],
};

describe('Descrever processo: a chegada', () => {
  it('cresce um bloco por vez, e cada um fica onde nasceu', async () => {
    const frames = await arriving(await describing());

    const born = new Map<string, string>();
    frames.forEach((frame, index) => {
      expect(newcomers(frames[index - 1], frame).length).toBeLessThan(2);
      for (const node of frame.nodes) {
        expect(node.place).toBe(born.get(node.id) ?? node.place);
        born.set(node.id, node.place);
      }
    });
    expect(born.size).toBe(4);
    expect(new Set(born.values()).size).toBe(4);
  });

  it('não move nenhum bloco enquanto revela uma proposta já terminada no serviço', async () => {
    const frames = await watched(await describing());

    const last = frames.findIndex((frame) => frame.nodes.length === 4);
    const born = new Map<string, string>();
    for (const node of frames.slice(0, last + 1).flatMap((f) => f.nodes)) {
      expect(node.place).toBe(born.get(node.id) ?? node.place);
      born.set(node.id, node.place);
    }
    expect(born.size).toBe(4);
  });

  it('anuncia cada bloco quando ele entra', async () => {
    const frames = await watched(await describing());

    const labels = ['Início', 'Informar pedido', 'Aprovação Diretoria', 'Fim'];
    const spoken = frames.flatMap((frame, index) =>
      newcomers(frames[index - 1], frame).map(() => frame.status),
    );
    expect(spoken).toHaveLength(labels.length);
    labels.forEach((label, index) => {
      expect(spoken[index]).toContain(label);
    });
  });

  it('marca cada bloco da prévia como proposta, e só eles', async () => {
    const screen = await openWorkspace();
    await createForDescription(screen);
    await pressNow('Inserir Anotação');
    await ask();

    const frames = await watched(screen);

    const nodes = frames.at(-1)?.nodes ?? [];
    const proposed = nodes.filter((node) => node.proposed);
    expect(proposed).toHaveLength(4);
    for (const node of proposed) {
      expect(node.name).toMatch(/^Proposta: /);
    }
    expect(nodes.filter((node) => !node.proposed)).toHaveLength(1);
    expect(nodes.find((node) => !node.proposed)?.name).not.toMatch(/Proposta/);
  });

  it('não move o foco em nenhuma parte nem no fim', async () => {
    const screen = await describing();
    const manual = body().getByRole('button', { name: 'Continuar à mão' });
    manual.focus();

    const frames = await watched(screen);

    expect(frames.at(-1)?.nodes).toHaveLength(4);
    expect(document.activeElement).toBe(manual);
  });

  it('com movimento reduzido segue gradual', async () => {
    preferReducedMotion();
    const screen = await describing();

    const frames = await watched(screen);

    const counts = frames.map((frame) => frame.nodes.length);
    expect(new Set(counts.filter((count) => count > 0))).toEqual(
      new Set([1, 2, 3, 4]),
    );
  });

  it('com movimento reduzido a câmera vai ao bloco sem animação', async () => {
    preferReducedMotion();
    measureCanvas();
    const screen = await describing();
    send(screen, [...PROPOSAL, ...farBlocks()]);
    finish(screen);
    await until(() => expect(drawn(screen)).toHaveLength(2));
    const still = viewOf(screen);

    for (let passed = 0; passed < 24 && viewOf(screen) === still; passed += 1) {
      await pass(PACE_MS);
    }

    expect(viewOf(screen)).not.toBe(still);
    expect(drawn(screen).some((node) => centered(screen, node))).toBe(true);
  });

  it('aplica dentro do subprocesso em que o pedido foi feito', async () => {
    const screen = await openWorkspace({
      processes: processesWith(SUBPROCESS),
    });
    await createForDescription(screen);
    const open = await body().findByRole('button', {
      name: 'Abrir Compra',
    });
    await act(async () => {
      fireEvent.click(open);
    });
    await ask();
    send(screen);
    finish(screen);
    await reveal();
    expect(inPreview('Aprovação Diretoria')).toBe(true);

    await press(APPLY);
    await press('Salvar rascunho');
    await pass(1000);

    const saved = screen.processes.draftOf(createdId(screen.processes))
      ?.document as unknown as Saved;
    expect(saved.graph.nodes.map((node) => node.id)).toEqual(['sub']);
    expect(
      saved.graph.nodes[0]?.data.process.nodes.map((node) => node.data.label),
    ).toContain('Aprovação Diretoria');
  });
});

const GAP_QUESTION = {
  question: 'Que valor exige aprovação da Diretoria?',
  options: ['mil'],
  nodeId: '',
};
const NEXT_ROUND = [[step('n1', 'start', 'Início'), '']] as const;
const REMOVED = /Saíram da proposta/;

/** A primeira rodada pronta, com os quatro blocos e uma pergunta à espera. */
async function askedRound(): Promise<Screen> {
  const screen = await describing();
  send(screen);
  screen.fake.addPart('s-1', {
    kind: 'question',
    content: { operations: [], openQuestions: [GAP_QUESTION] },
  });
  finish(screen);
  await reveal(PROPOSAL.length + 1);
  await until(() => body().getByText('1 de 1'));
  return screen;
}

/** A pergunta respondida e o pedido seguinte no ar, ainda sem nenhuma parte. */
async function answeredRound(): Promise<Screen> {
  const screen = await askedRound();
  await press('mil');
  await reveal(0);
  return screen;
}

function applyOffered(): boolean {
  return body().queryByRole('button', { name: APPLY }) !== null;
}

describe('Descrever processo: a prévia pronta', () => {
  it('é organizada no mesmo lugar em que o aplicar a deixa', async () => {
    const screen = await previewReady();
    const shown = drawn(screen).map((node) => node.place);

    await press(APPLY);
    await until(() =>
      expect(drawn(screen).some((node) => node.proposed)).toBe(false),
    );

    expect(drawn(screen).map((node) => node.place)).toEqual(shown);
  });

  it('com pergunta pendente fica em coluna, como chegou', async () => {
    const screen = await askedRound();

    const columns = drawn(screen).map((node) => numbers(node.place)[0]);
    expect(columns).toHaveLength(4);
    expect(new Set(columns).size).toBe(1);
  });
});

describe('Descrever processo: a pessoa no comando do desenho', () => {
  it.each([
    [
      'aumenta o zoom pelo botão',
      () => fireEvent.click(body().getByLabelText('Aumentar o zoom')),
    ],
    [
      'arrasta o minimapa',
      () => fireEvent.pointerDown(body().getByLabelText('Minimapa')),
    ],
    [
      'gira a roda sobre o minimapa',
      () => fireEvent.wheel(body().getByLabelText('Minimapa')),
    ],
  ])('a câmera não enquadra depois que ela %s', async (_, takeOver) => {
    const screen = await arrivedInStillCanvas();
    act(() => {
      takeOver();
    });
    await nextFrame();
    const chosen = viewOf(screen);

    await finished(screen);

    expect(button(APPLY).disabled).toBe(false);
    expect(viewOf(screen)).toBe(chosen);
  });

  it('um toque no desenho não prende a câmera, que enquadra quando a geração termina', async () => {
    const screen = await arrivedInStillCanvas();
    fireEvent.pointerDown(screen.scope.getByLabelText('Canvas do processo'));
    const arrived = viewOf(screen);

    await finished(screen);

    expect(viewOf(screen)).not.toBe(arrived);
  });

  it('a raia da prévia não muda de largura, e a do rascunho volta a mudar', async () => {
    const screen = await openWorkspace({
      processes: processesWith({ nodes: [], edges: [] }, [
        { id: 'sales', name: 'Vendas', width: 320 },
      ]),
    });
    await createForDescription(screen);
    const resizer = () =>
      body().queryByRole('separator', { name: 'Largura da raia Vendas' });
    expect(resizer()).not.toBeNull();

    await ask();
    send(screen);
    finish(screen);
    await reveal();
    expect(inPreview('Aprovação Diretoria')).toBe(true);
    expect(resizer()).toBeNull();

    await press(APPLY);
    expect(resizer()).not.toBeNull();
  });
});

describe('Descrever processo: entre as rodadas de perguntas', () => {
  it('mantém o desenho anterior até a primeira parte nova', async () => {
    const screen = await answeredRound();
    expect(drawn(screen)).toHaveLength(4);

    send(screen, NEXT_ROUND, 's-2');

    await until(() => expect(drawn(screen)).toHaveLength(1));
  });

  it('não deixa aplicar o desenho anterior, que some quando o pedido é cancelado', async () => {
    const screen = await answeredRound();
    expect(drawn(screen)).toHaveLength(4);
    expect(applyOffered()).toBe(false);
    expect(body().queryByRole('region', { name: 'Proposta' })).toBeNull();

    await press(/^cancelar/i);

    expect(drawn(screen)).toHaveLength(0);
    expect(applyOffered()).toBe(false);
  });

  it('não deixa aplicar o desenho anterior, que some quando o pedido seguinte falha', async () => {
    const screen = await answeredRound();
    expect(drawn(screen)).toHaveLength(4);

    screen.fake.finish('s-2', { status: 'failed', failure: 'timed_out' });

    await until(() => expect(drawn(screen)).toHaveLength(0));
    expect(applyOffered()).toBe(false);
  });

  it('descarta o desenho anterior quando a pessoa edita à mão', async () => {
    const screen = await answeredRound();
    expect(drawn(screen)).toHaveLength(4);

    await press('Inserir Anotação');

    expect(drawn(screen)).toHaveLength(1);
    expect(drawn(screen)[0]?.proposed).toBe(false);
    expect(applyOffered()).toBe(false);
  });

  it('só diz o que saiu da proposta com a geração terminada', async () => {
    const screen = await answeredRound();
    expect(body().queryByText(REMOVED)).toBeNull();

    send(screen, NEXT_ROUND, 's-2');
    await until(() => expect(drawn(screen)).toHaveLength(1));
    expect(body().queryByText(REMOVED)).toBeNull();

    finish(screen, 's-2');

    await until(() =>
      expect(body().getByText(REMOVED).textContent).toContain(
        'Aprovação Diretoria',
      ),
    );
  });

  it('não diz que saiu o que só não chegou, quando a pessoa para a geração', async () => {
    const screen = await answeredRound();
    send(screen, NEXT_ROUND, 's-2');
    await until(() => expect(drawn(screen)).toHaveLength(1));

    await press(/ficar com o que existe/);
    await reveal();

    expect(body().getByText(/a proposta está incompleta/)).toBeTruthy();
    expect(body().queryByText(REMOVED)).toBeNull();
  });
});
