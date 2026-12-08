import {
  act,
  fireEvent,
  screen,
  waitFor,
  within,
} from '@testing-library/react';

import { step } from '@/shared/process/engine-test-kit';
import {
  linearPlan,
  parallelPlan,
  planAround,
  reviewFields,
} from '@/shared/process/engine-test-plans';

import {
  announcement,
  detailsPanel,
  openCard,
  renderBoard,
} from './board-screen-test-kit';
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
  processSection,
  releaseClock,
  renderRunning,
} from './process-test-kit';
import { readingsDone } from './service-screen-test-kit';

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
  await renderBoard({
    board: processBoard({
      todo: [pair.owner],
      doing: place.doing?.(pair.child),
      done: place.done?.(pair.child),
      processes: [boardProcess(plan)],
    }),
  });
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
  await readingsDone();
  return within(detailsPanel()).findByRole('region', {
    name: 'Etapa do processo',
  });
}

function lane(name: string): HTMLElement {
  return screen.getByRole('region', { name });
}

interface ClickParams {
  readonly container: HTMLElement;
  readonly name: string;
}

function click({ container, name }: ClickParams): void {
  fireEvent.click(within(container).getByRole('button', { name }));
}

function trail(): HTMLElement {
  return within(processSection()).getByRole('group');
}

// NOTE: o painel recebe o foco no quadro seguinte ao de abrir; quem confere o foco espera por ele antes de agir.
async function panelFocused(): Promise<void> {
  await act(() => new Promise(requestAnimationFrame));
}

describe('ServiceKanbanBoard: criar o card filho da etapa', () => {
  beforeEach(freezeClock);
  afterEach(releaseClock);

  it('cria o card filho da etapa, anuncia e mostra o link para ele com a coluna', async () => {
    await renderRunning({ plan: linearPlan });

    click({
      container: activeStep('a'),
      name: 'Criar card filho para esta etapa',
    });

    await waitFor(() =>
      expect(announcement()).toBe('Card filho criado para a etapa a.'),
    );
    const item = activeStep('a');
    expect(within(item).getByText(/Card filho desta etapa:/)).toBeTruthy();
    expect(within(item).getByText('(A fazer)')).toBeTruthy();
    expect(
      within(item).queryByRole('button', {
        name: 'Criar card filho para esta etapa',
      }),
    ).toBeNull();
    expect(
      within(trail()).getByText('Etapa a entregue a um card filho.'),
    ).toBeTruthy();

    click({ container: item, name: 'a' });

    await waitFor(() => {
      const title = within(detailsPanel()).getByLabelText('Título');
      expect((title as HTMLInputElement).value).toBe('a');
    });
  });

  it('ao criar o card filho, leva o foco ao título da seção, porque o botão sai da tela', async () => {
    await renderRunning({ plan: linearPlan });
    await panelFocused();
    const create = within(activeStep('a')).getByRole('button', {
      name: 'Criar card filho para esta etapa',
    });
    create.focus();

    fireEvent.click(create);

    await waitFor(() =>
      expect(document.activeElement).toBe(
        within(processSection()).getByRole('heading', { name: 'Processo' }),
      ),
    );
  });

  it('não oferece card filho para a etapa que só espera os outros caminhos', async () => {
    await renderRunning({ plan: parallelPlan });

    click({ container: activeStep('a'), name: 'Concluir etapa' });

    await waitFor(() => expect(activeStepNames()).toContain('join'));
    expect(
      within(activeStep('join')).queryByRole('button', {
        name: 'Criar card filho para esta etapa',
      }),
    ).toBeNull();
    expect(
      within(activeStep('b')).getByRole('button', {
        name: 'Criar card filho para esta etapa',
      }),
    ).toBeTruthy();
  });
});

describe('ServiceKanbanBoard: etapa entregue a um card filho, no card dono', () => {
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

describe('ServiceKanbanBoard: etapa entregue a um card filho, no card filho', () => {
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

    await waitFor(() =>
      expect(within(section).getByRole('alert').textContent).toBe(
        'Preencha os campos obrigatórios: Parecer, De acordo.',
      ),
    );
    expect(within(lane('Em andamento')).getByText('Card c2')).toBeTruthy();
  });

  it('resolver a etapa segue o processo do card dono e leva o card filho para a conclusão', async () => {
    const section = await openChildStep({ doing: (child) => [child] });

    fireEvent.change(within(section).getByLabelText(/Parecer/), {
      target: { value: 'Favorável' },
    });
    fireEvent.click(
      within(section).getByRole('checkbox', { name: /De acordo/ }),
    );
    fireEvent.click(
      within(section).getByRole('button', { name: 'Concluir etapa' }),
    );

    expect(
      await within(detailsPanel()).findByText(
        'Etapa Revisar resolvida. O processo do card dono seguiu.',
      ),
    ).toBeTruthy();
    expect(within(lane('Concluído')).getByText('Card c2')).toBeTruthy();
    expect(announcement()).toContain('Revisar');

    fireEvent.click(
      within(detailsPanel()).getByRole('button', {
        name: 'Fechar os detalhes',
      }),
    );
    await openProcessOf('Card c1');
    expect(activeStepNames()).toEqual(['done']);
  });
});
