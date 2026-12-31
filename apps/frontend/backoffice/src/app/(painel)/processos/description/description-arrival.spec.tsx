import { act, fireEvent } from '@testing-library/react';

import { mockReactFlow } from '../react-flow-test-setup';
import {
  APPLY,
  ask,
  body,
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

/** A proposta inteira já no serviço, e um quadro da tela a cada passo da revelação. */
async function watched(screen: Screen): Promise<readonly Frame[]> {
  send(screen);
  finish(screen);
  const frames: Frame[] = [];
  for (let passed = 0; passed < PROPOSAL.length * 2; passed += 1) {
    await pass(PACE_MS);
    frames.push({ nodes: drawn(screen), status: announced() });
  }
  return frames;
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
    const frames = await watched(await describing());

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
