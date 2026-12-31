import { succeeded } from '@/shared/api/api-result';

import { mockReactFlow } from '../react-flow-test-setup';
import {
  body,
  createdId,
  describing,
  finish,
  inPreview,
  openWorkspace,
  reveal,
  type Screen,
  send,
  step,
  TEXT,
} from './description-test-kit';

mockReactFlow();

afterEach(() => {
  vi.useRealTimers();
  window.sessionStorage.clear();
  window.history.replaceState(null, '', '/');
});

const ANA = 'p-ana';

async function interrupted() {
  const screen = await describing({ personId: ANA });
  send(screen, [
    [step('n2', 'human-task', 'Informar pedido'), 'informa o valor'],
    [step('n3', 'approval', 'Aprovação Diretoria'), 'valor alto'],
  ]);
  await reveal(2);
  return screen;
}

interface Reload {
  readonly personId?: string;
  readonly workspaceId?: string;
  readonly assistance?: Screen['fake'];
}

/** A aba recarregada: a tela monta de novo, com o mesmo serviço e o mesmo `sessionStorage`. */
async function reload(before: Screen, values: Reload = {}) {
  vi.useFakeTimers({ toFake: ['setTimeout', 'clearTimeout', 'Date'] });
  const screen = await openWorkspace({
    processes: before.processes,
    assistance: values.assistance ?? before.fake,
    personId: values.personId ?? ANA,
    workspaceId: values.workspaceId,
    lastActive: createdId(before.processes),
  });
  await reveal(2);
  return screen;
}

function proposal() {
  return body().queryByRole('region', { name: /proposta/i });
}

function stored(): string {
  return JSON.stringify(Object.entries(window.sessionStorage));
}

describe('Descrever processo: retomar depois de recarregar', () => {
  it('volta o pedido aberto neste rascunho, com as partes já recebidas', async () => {
    const first = await interrupted();
    first.view.unmount();

    const again = await reload(first);

    expect(proposal()).not.toBeNull();
    expect(inPreview('Informar pedido')).toBe(true);
    expect(inPreview('Aprovação Diretoria')).toBe(true);
    expect(again.assistance.requestSuggestion).not.toHaveBeenCalled();
  });

  it('guarda o processo e a chave do pedido, sem o texto da descrição', async () => {
    const screen = await interrupted();

    const [sent] = screen.assistance.requestSuggestion.mock.calls[0] ?? [];
    expect(stored()).toContain(sent?.idempotencyKey);
    expect(stored()).toContain(createdId(screen.processes));
    expect(stored()).not.toContain(TEXT);
  });

  it('não volta o pedido para outra pessoa na mesma aba', async () => {
    const first = await interrupted();
    first.view.unmount();
    // WHY: o filtro por pessoa é do serviço, e o falso não guarda quem pediu.
    const nothingOpen = {
      ...first.fake,
      listOpenSuggestions: async () => succeeded([]),
    };

    const other = await reload(first, {
      personId: 'p-bruno',
      assistance: nothingOpen,
    });
    const seenByOther = proposal();
    other.view.unmount();
    await reload(first);

    expect(seenByOther).toBeNull();
    expect(proposal()).not.toBeNull();
  });

  it('não volta o pedido em outro espaço', async () => {
    const first = await interrupted();
    first.view.unmount();
    first.fake.enable('w-2');

    const elsewhere = await reload(first, { workspaceId: 'w-2' });
    const seenElsewhere = proposal();
    elsewhere.view.unmount();
    await reload(first);

    expect(seenElsewhere).toBeNull();
    expect(proposal()).not.toBeNull();
  });

  it('volta a proposta que ficou pronta enquanto a página recarregava', async () => {
    const first = await interrupted();
    first.view.unmount();
    finish(first);

    await reload(first);

    expect(proposal()).not.toBeNull();
    expect(inPreview('Informar pedido')).toBe(true);
    expect(inPreview('Aprovação Diretoria')).toBe(true);
  });

  it('não põe no lugar do pedido guardado outro que esteja aberto', async () => {
    const first = await interrupted();
    first.view.unmount();
    const [sent] = first.assistance.requestSuggestion.mock.calls[0] ?? [];
    if (sent === undefined) {
      throw new Error('o pedido não saiu');
    }
    await first.fake.requestSuggestion({ ...sent, idempotencyKey: 'outra' });
    send(first, [[step('n9', 'human-task', 'De outra pessoa'), '']], 's-2');
    first.fake.finish('s-1', { status: 'expired' });

    await reload(first);

    expect(proposal()).toBeNull();
  });

  it('não volta o pedido vencido', async () => {
    const first = await interrupted();
    first.view.unmount();
    const before = await reload(first);
    const seenBefore = proposal();
    before.view.unmount();
    first.fake.finish('s-1', { status: 'expired' });

    await reload(first);

    expect(seenBefore).not.toBeNull();
    expect(proposal()).toBeNull();
  });
});
