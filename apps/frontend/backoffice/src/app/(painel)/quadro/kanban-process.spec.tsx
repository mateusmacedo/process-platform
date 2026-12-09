import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import type { FakeProcessSeed } from '@/shared/api/process-api-fake';
import { linearPlan } from '@/shared/process/engine-test-plans';

import {
  announcement,
  cardItem,
  renderBoard,
  showView,
} from './board-screen-test-kit';
import { processBoard } from './model/process-test-data';
import {
  activeStep,
  activeStepNames,
  freezeClock,
  openProcessOf,
  processSection,
  published,
  releaseClock,
  renderRunning,
} from './process-test-kit';
import { readingsDone } from './service-screen-test-kit';

function heading(): HTMLElement {
  return within(processSection()).getByRole('heading', { name: 'Processo' });
}

function button(name: string): HTMLElement {
  return within(processSection()).getByRole('button', { name });
}

/** Quadro com o card "Tarefa", sem processo, na coluna A fazer, e o catálogo de processos dado. */
async function renderPlainBoard(
  catalog: readonly FakeProcessSeed[] = [],
): Promise<void> {
  await renderBoard({
    board: processBoard({ todo: [{ id: 't1', title: 'Tarefa', number: 1 }] }),
    catalog,
  });
}

/** Abre a escolha do processo no card aberto e espera a leitura do catálogo. */
async function openPicker(label = 'Escolher processo'): Promise<void> {
  fireEvent.click(button(label));
  await readingsDone();
}

/** Inicia o processo escolhido e espera a seção ler o catálogo, que ela consulta atrás de versão mais nova. */
async function startChosen(): Promise<void> {
  fireEvent.click(button('Iniciar processo'));
  await waitFor(() => expect(announcement()).toMatch(/ iniciado no card /));
  await readingsDone();
}

/** Conclui a etapa ativa e espera ela sair das etapas em andamento. */
async function completeStep(name: string): Promise<void> {
  const step = activeStep(name);
  fireEvent.click(within(step).getByRole('button', { name: 'Concluir etapa' }));
  await waitFor(() => expect(activeStepNames()).not.toContain(name));
}

describe('ServiceKanbanBoard: iniciar o processo de um card', () => {
  beforeEach(freezeClock);
  afterEach(releaseClock);

  it('diz que o card não segue processo e só lê o catálogo quando a pessoa pede para escolher', async () => {
    await renderPlainBoard([published({ id: 'p1', name: 'Atendimento' })]);
    const section = await openProcessOf('Tarefa');

    expect(
      within(section).getByText('Este card não segue nenhum processo.'),
    ).toBeTruthy();
    const open = button('Escolher processo');
    expect(open.getAttribute('aria-expanded')).toBe('false');
    expect(within(section).queryByRole('combobox')).toBeNull();

    fireEvent.click(open);
    expect(within(section).getByRole('status').textContent).toBe(
      'Carregando os processos…',
    );

    const select = await within(section).findByRole('combobox', {
      name: 'Processo',
    });
    expect(open.getAttribute('aria-expanded')).toBe('true');
    expect(within(select).getByRole('option').textContent).toBe(
      'Atendimento (versão 1)',
    );
  });

  it('explica o catálogo sem processo publicado e aponta o editor de processos', async () => {
    await renderPlainBoard();
    const section = await openProcessOf('Tarefa');
    await openPicker();

    expect(
      within(section).getByText(/Nenhum processo publicado ainda\./),
    ).toBeTruthy();
    const link = within(section).getByRole('link', {
      name: 'Abrir o editor de processos',
    });
    expect(link.getAttribute('href')).toBe('/processos');
  });

  it('inicia o processo escolhido na última versão, anuncia e leva o foco ao título da seção', async () => {
    await renderPlainBoard([
      published({ id: 'p1', name: 'Atendimento' }),
      published({ id: 'p2', name: 'Compra', versions: 2 }),
    ]);
    const section = await openProcessOf('Tarefa');
    await openPicker();
    fireEvent.change(
      within(section).getByRole('combobox', { name: 'Processo' }),
      { target: { value: 'p2' } },
    );
    button('Iniciar processo').focus();

    await startChosen();

    expect(within(section).getByText('Compra')).toBeTruthy();
    expect(within(section).getByText('versão 2')).toBeTruthy();
    expect(within(section).getByText('Em andamento')).toBeTruthy();
    expect(activeStepNames()).toEqual(['a']);
    expect(announcement()).toBe('Processo Compra iniciado no card Tarefa.');
    expect(document.activeElement).toBe(heading());
  });

  it('mostra no card do quadro e na lista o selo do processo, com as etapas feitas do total', async () => {
    await renderPlainBoard([published({ id: 'p1', name: 'Atendimento' })]);
    await openProcessOf('Tarefa');
    await openPicker();
    await startChosen();

    expect(
      within(cardItem('Tarefa')).getByText(
        'Processo Atendimento: 0 de 2 etapas feitas',
      ),
    ).toBeTruthy();

    showView('Lista');
    const table = screen.getByRole('table');
    expect(
      within(table).getByRole('columnheader', { name: 'Processo' }),
    ).toBeTruthy();
    expect(
      within(table).getByText('Processo Atendimento: 0 de 2 etapas feitas'),
    ).toBeTruthy();
  });

  it('na lista, o card sem processo fica com um traço na coluna do processo', async () => {
    await renderPlainBoard();
    showView('Lista');

    const table = screen.getByRole('table');
    const headers = within(table)
      .getAllByRole('columnheader')
      .map((header) => header.textContent);
    const row = within(table).getAllByRole('row')[1];
    const cells = within(row).getAllByRole('cell');

    expect(cells[headers.indexOf('Processo')].textContent).toBe('—');
  });
});

describe('ServiceKanbanBoard: andar com o processo de um card', () => {
  beforeEach(freezeClock);
  afterEach(releaseClock);

  it('mostra o processo, a versão, o andamento em barra e em texto e a etapa ativa', async () => {
    const section = await renderRunning({ plan: linearPlan });

    expect(within(section).getByText('versão 1')).toBeTruthy();
    expect(within(section).getByText('Em andamento')).toBeTruthy();
    const bar = within(section).getByRole('progressbar', {
      name: 'Andamento do processo',
    });
    expect(bar.getAttribute('aria-valuetext')).toBe('0 de 2 etapas feitas');
    expect(within(section).getByText('0 de 2 etapas feitas')).toBeTruthy();
    expect(activeStepNames()).toEqual(['a']);
    expect(within(activeStep('a')).getByText('Etapa')).toBeTruthy();
  });

  it('conclui a etapa com observação: avança, anuncia, registra quem agiu e leva o foco ao título', async () => {
    const section = await renderRunning({ plan: linearPlan });
    const step = activeStep('a');
    fireEvent.change(within(step).getByLabelText('Observação'), {
      target: { value: 'Conferido com o cliente' },
    });
    const complete = within(step).getByRole('button', {
      name: 'Concluir etapa',
    });
    complete.focus();

    fireEvent.click(complete);

    await waitFor(() => expect(announcement()).toBe('Etapa a concluída.'));
    expect(activeStepNames()).toEqual(['b']);
    expect(document.activeElement).toBe(heading());
    expect(within(section).getByText('1 de 2 etapas feitas')).toBeTruthy();
    const trail = within(section).getByRole('group');
    expect(within(trail).getByText('Etapa a concluída.')).toBeTruthy();
    expect(within(trail).getByText(/por Ana/)).toBeTruthy();
    expect(
      within(trail).getByText('Observação: Conferido com o cliente'),
    ).toBeTruthy();
  });

  it('ao resolver a última etapa, mostra o desfecho e a trilha aberta e anuncia o fim do processo', async () => {
    const section = await renderRunning({ plan: linearPlan });
    await completeStep('a');
    await completeStep('b');

    await waitFor(() =>
      expect(announcement()).toBe('Processo Processo concluído: Concluído.'),
    );
    expect(within(section).getByText('Concluído')).toBeTruthy();
    expect(within(section).getByText('Desfecho: Concluído')).toBeTruthy();
    expect(within(section).getByText(/Encerrado em/)).toBeTruthy();
    expect(within(section).getByRole('group').hasAttribute('open')).toBe(true);
    expect(
      within(section).getByText(/Fim do processo: Concluído\./),
    ).toBeTruthy();
    expect(
      within(cardItem('Card c1')).getByText('Processo Processo: concluído'),
    ).toBeTruthy();
  });

  it('tira do card o processo encerrado e deixa escolher outro', async () => {
    const section = await renderRunning({ plan: linearPlan });
    await completeStep('a');
    await completeStep('b');
    const remove = button('Remover processo');
    remove.focus();

    fireEvent.click(remove);

    expect(
      await within(section).findByText('Este card não segue nenhum processo.'),
    ).toBeTruthy();
    expect(button('Escolher processo')).toBeTruthy();
    expect(announcement()).toBe('Processo Processo removido do card.');
    expect(document.activeElement).toBe(heading());
    expect(within(cardItem('Card c1')).queryByText(/^Processo /)).toBeNull();
  });

  it('com o processo encerrado, inicia outro no lugar dele', async () => {
    const section = await renderRunning({
      plan: linearPlan,
      catalog: [published({ id: 'p9', name: 'Revisão' })],
    });
    await completeStep('a');
    await completeStep('b');

    await openPicker('Iniciar outro processo');
    await startChosen();

    expect(within(section).getByText('Revisão')).toBeTruthy();
    expect(within(section).getByText('Em andamento')).toBeTruthy();
    expect(activeStepNames()).toEqual(['a']);
  });
});
