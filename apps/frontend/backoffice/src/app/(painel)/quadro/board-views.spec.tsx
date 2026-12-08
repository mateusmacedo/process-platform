import { fireEvent, render, screen, waitFor } from '@testing-library/react';

import type { Announce } from './board-notices';
import { BoardViews } from './board-views';
import { readingsDone } from './service-screen-test-kit';
import type {
  BoardSeed,
  FakeBoardService,
} from './store/board-service-test-kit';
import type { BoardCommandStore } from './store/board-store';
import { methods, setupStore } from './store/command-store-test-kit';
import type { SimulatedFailure } from './store/fake-board-world';
import { useBoard } from './use-board';
import { useBoardFeedback } from './use-board-feedback';
import { useBoardScreen } from './use-board-screen';

const BOARD: BoardSeed = {
  id: 'b-1',
  name: 'Vendas',
  columns: [
    { id: 'todo', name: 'A fazer', cards: [{ id: 'a', title: 'Card A' }] },
  ],
};

const FORBIDDEN: SimulatedFailure = {
  kind: 'server',
  status: 403,
  code: 'forbidden',
};

interface ServiceBoardViewsProps {
  readonly store: BoardCommandStore;
  readonly announce: Announce;
}

/** As visões sobre o quadro do serviço, com os anúncios ao leitor de tela entregues ao teste. */
function ServiceBoardViews({
  store,
  announce,
}: Readonly<ServiceBoardViewsProps>) {
  const feedback = useBoardFeedback();
  const state = useBoard({ store });
  const boardScreen = useBoardScreen({ state, feedback });
  return (
    <BoardViews
      screen={{
        ...boardScreen,
        feedback: { ...boardScreen.feedback, announce },
      }}
    />
  );
}

interface AddParams {
  /** Texto do botão que abre o campo. */
  readonly button: string;
  /** Nome acessível do campo. */
  readonly field: string;
  readonly text: string;
}

function add(params: AddParams) {
  fireEvent.click(screen.getByRole('button', { name: params.button }));
  const input = screen.getByRole('textbox', { name: params.field });
  fireEvent.change(input, { target: { value: params.text } });
  fireEvent.submit(input);
}

interface RefusingParams {
  /** O método do serviço que recusa a próxima chamada. */
  readonly method: string;
  readonly announce: Announce;
}

/** As visões sobre o quadro do serviço que recusa a próxima chamada do método, já com o quadro lido. */
async function renderRefusing(
  params: RefusingParams,
): Promise<FakeBoardService> {
  const { service, store } = setupStore(BOARD);
  service.failNext({ method: params.method, failure: FORBIDDEN });
  render(<ServiceBoardViews store={store} announce={params.announce} />);
  await screen.findByRole('heading', { name: 'Card A' });
  await readingsDone();
  return service;
}

describe('BoardViews', () => {
  it('não anuncia o card que o serviço recusou criar', async () => {
    const announce = vi.fn();
    const service = await renderRefusing({ method: 'createCard', announce });

    add({
      button: 'Adicionar card',
      field: 'Título do novo card em A fazer',
      text: 'Card novo',
    });

    await waitFor(() => expect(methods(service)).toContain('createCard'));
    expect(announce).not.toHaveBeenCalled();
  });

  it('não anuncia a coluna que o serviço recusou criar', async () => {
    const announce = vi.fn();
    const service = await renderRefusing({ method: 'addColumn', announce });

    add({
      button: 'Adicionar coluna',
      field: 'Nome da nova coluna',
      text: 'Coluna nova',
    });

    await waitFor(() => expect(methods(service)).toContain('addColumn'));
    expect(announce).not.toHaveBeenCalled();
  });
});
