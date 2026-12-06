import { act, fireEvent, screen, within } from '@testing-library/react';

import { step } from '@/shared/process/engine-test-kit';
import { planAround, reviewFields } from '@/shared/process/engine-test-plans';

import type { BoardCard } from './model/board';
import {
  boardProcess,
  delegatedPair,
  processBoard,
} from './model/process-test-data';
import {
  activeStep,
  activeStepNames,
  freezeClock,
  openProcessOf,
  releaseClock,
  settled,
} from './process-test-kit';
import {
  announcement,
  detailsPanel,
  openCard,
  renderStoredBoard,
} from './stored-board-test-kit';

const RESOLVED_IN_CHILD =
  'A etapa é resolvida no card filho: os campos e os botões dela estão lá.';
const CHILD_ALREADY_DONE =
  'O card filho está concluído, mas a etapa ainda pede dados: resolva-a no card filho.';

const review = step({
  id: 'Revisar',
  to: 'done',
  data: { fields: reviewFields },
});
const plan = planAround(review);

interface ChildPlace {
  readonly doing?: (child: BoardCard) => readonly BoardCard[];
  readonly done?: (child: BoardCard) => readonly BoardCard[];
}

/** Monta o quadro com o card dono da etapa "Revisar", entregue a um card filho que está na coluna escolhida. */
async function renderWithChild(place: ChildPlace): Promise<void> {
  const pair = delegatedPair({
    ownerId: 'c1',
    childId: 'c2',
    stepRef: 'Revisar',
    plan,
  });
  await renderStoredBoard(
    processBoard({
      todo: [pair.owner],
      doing: place.doing?.(pair.child),
      done: place.done?.(pair.child),
      processes: [boardProcess(plan)],
    }),
  );
}

/** Abre o card dono e devolve a etapa "Revisar" na seção "Processo" dele. */
async function openOwnerStep(place: ChildPlace): Promise<HTMLElement> {
  await renderWithChild(place);
  await openProcessOf('Card c1');
  return activeStep('Revisar');
}

/** Abre o card filho e devolve a seção "Etapa do processo" dele. */
async function openChildStep(place: ChildPlace): Promise<HTMLElement> {
  await renderWithChild(place);
  openCard('Card c2');
  await settled();
  return within(detailsPanel()).getByRole('region', {
    name: 'Etapa do processo',
  });
}

function lane(name: string): HTMLElement {
  return screen.getByRole('region', { name });
}

describe('KanbanBoard: etapa entregue a um card filho, no card dono', () => {
  beforeEach(freezeClock);
  afterEach(releaseClock);

  it('mostra a etapa só para leitura e aponta o card filho, que é onde ela se resolve', async () => {
    const item = await openOwnerStep({ doing: (child) => [child] });

    expect(within(item).getByText('(Em andamento)')).toBeTruthy();
    expect(within(item).getByText(RESOLVED_IN_CHILD)).toBeTruthy();
    expect(
      within(item).queryByRole('button', { name: 'Concluir etapa' }),
    ).toBeNull();
    expect(within(item).queryByLabelText('Parecer')).toBeNull();
  });

  it('avisa quando o card filho já está concluído e a etapa ainda pede dados', async () => {
    const item = await openOwnerStep({ done: (child) => [child] });

    expect(within(item).getByText('(Concluído)')).toBeTruthy();
    expect(within(item).getByText(CHILD_ALREADY_DONE)).toBeTruthy();
    expect(
      within(item).queryByRole('button', { name: 'Concluir etapa' }),
    ).toBeNull();
  });
});

describe('KanbanBoard: etapa entregue a um card filho, no card filho', () => {
  beforeEach(freezeClock);
  afterEach(releaseClock);

  it('traz os campos da etapa e diz de qual card e processo ela é', async () => {
    const section = await openChildStep({ doing: (child) => [child] });

    expect(
      within(section).getByRole('heading', { name: 'Revisar' }),
    ).toBeTruthy();
    expect(
      within(section).getByRole('button', { name: 'Card c1' }),
    ).toBeTruthy();
    expect(within(section).getByLabelText(/Parecer/)).toBeTruthy();
    expect(
      within(section).getByRole('checkbox', { name: /De acordo/ }),
    ).toBeTruthy();
  });

  it('recusa concluir sem os campos obrigatórios, e o card filho fica onde está', async () => {
    const section = await openChildStep({ doing: (child) => [child] });

    fireEvent.click(
      within(section).getByRole('button', { name: 'Concluir etapa' }),
    );
    await act(() => Promise.resolve());

    expect(within(section).getByRole('alert').textContent).toBe(
      'Preencha os campos obrigatórios: Parecer, De acordo.',
    );
    expect(within(lane('Em andamento')).getByText('Card c2')).toBeTruthy();
  });

  it('resolver a etapa segue o processo do card dono e leva o card filho para a conclusão', async () => {
    const section = await openChildStep({ doing: (child) => [child] });

    fireEvent.change(within(section).getByLabelText(/Parecer/), {
      target: { value: 'Favorável' },
    });
    await act(() => Promise.resolve());
    fireEvent.click(
      within(section).getByRole('checkbox', { name: /De acordo/ }),
    );
    await act(() => Promise.resolve());
    fireEvent.click(
      within(section).getByRole('button', { name: 'Concluir etapa' }),
    );
    await act(() => Promise.resolve());

    expect(within(lane('Concluído')).getByText('Card c2')).toBeTruthy();
    expect(
      within(detailsPanel()).getByText(
        'Etapa Revisar resolvida. O processo do card dono seguiu.',
      ),
    ).toBeTruthy();
    expect(announcement()).toContain('Revisar');

    fireEvent.click(
      within(detailsPanel()).getByRole('button', {
        name: 'Fechar os detalhes',
      }),
    );
    await act(() => Promise.resolve());
    await openProcessOf('Card c1');
    expect(activeStepNames()).toEqual(['done']);
  });
});
