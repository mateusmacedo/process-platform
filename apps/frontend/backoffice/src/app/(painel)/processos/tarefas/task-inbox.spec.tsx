import { fireEvent, screen, waitFor, within } from '@testing-library/react';

import { fakeTask, fakeTaskApi } from '@/shared/api/task-api-fake';
import { taskRefusal } from '@/shared/api/task-api-fake-rules';

import {
  renderInbox,
  row,
  seededTasks,
  WORKSPACE_ID,
} from './task-inbox-test-kit';

async function openDecision(step: string): Promise<HTMLElement> {
  fireEvent.click(
    await screen.findByRole('button', { name: `Decidir: ${step}` }),
  );
  return screen.findByRole('dialog', { name: `Decidir: ${step}` });
}

describe('TaskInbox', () => {
  it('lista as tarefas abertas da pessoa com o processo, o cartão, o quadro, o responsável e o prazo', async () => {
    const { tasks } = renderInbox();

    expect(screen.getByText('Carregando as tarefas…')).toBeTruthy();
    expect(await screen.findByText('2 tarefas abertas')).toBeTruthy();
    expect(tasks.myListings[0]).toEqual({
      workspaceId: WORKSPACE_ID,
      state: 'open',
      cursor: undefined,
    });
    expect(tasks.listings).toEqual([]);
    const contract = row(/Revisar contrato/);
    expect(contract.textContent).toContain('Aprovação');
    expect(contract.textContent).toContain('Versão 2');
    expect(
      (
        await within(contract).findByRole('link', {
          name: 'VD-1 Contrato Alfa',
        })
      ).getAttribute('href'),
    ).toBe('/quadro?quadro=board-1&card=VD-1&espaco=w-1');
    await waitFor(() => expect(contract.textContent).toContain('Contratos'));
    expect(contract.textContent).toContain('Vendas');
    expect(
      await within(row(/Atender chamado/)).findByText('Cartão indisponível'),
    ).toBeTruthy();
    expect(contract.textContent).toContain('Qualquer membro');
    expect(contract.textContent).toContain('Ninguém');
    expect(contract.textContent).toContain('Sem prazo');
    expect(screen.queryByLabelText('Quadro')).toBeNull();
  });

  it('mostra o item do "para cada" sob o nome da etapa e na janela da decisão', async () => {
    renderInbox({
      tasks: fakeTaskApi([
        fakeTask({
          stepName: 'Conferir volume',
          nodeKind: 'for-each',
          item: { index: 1, value: 'Caixa B' },
        }),
      ]),
    });

    expect(await screen.findByText('1 tarefa aberta')).toBeTruthy();
    const item = row(/Conferir volume/);
    expect(within(item).getByText('Item 2: Caixa B')).toBeTruthy();
    expect(item.textContent).toContain('Para cada');
    const dialog = await openDecision('Conferir volume');
    expect(within(dialog).getByText('Item 2: Caixa B')).toBeTruthy();
  });

  it('diz de onde as tarefas vêm quando não há nenhuma para a pessoa', async () => {
    renderInbox({ tasks: fakeTaskApi() });

    expect(
      await screen.findByText('Nenhuma tarefa para você neste espaço.'),
    ).toBeTruthy();
    expect(screen.getByRole('link', { name: 'Ir para o quadro' })).toBeTruthy();
  });

  it('avisa a falha da leitura e lê de novo', async () => {
    const tasks = seededTasks();
    tasks.failNext(
      'listMyTasks',
      taskRefusal({ status: 500, code: 'internal' }),
    );
    renderInbox({ tasks });

    expect(
      await screen.findByText('Não foi possível carregar as suas tarefas.'),
    ).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));

    expect(await screen.findByText('2 tarefas abertas')).toBeTruthy();
  });

  it('lê a página seguinte quando a pessoa pede', async () => {
    const tasks = seededTasks();
    tasks.setPageSize(1);
    renderInbox({ tasks });

    expect(
      await screen.findByText('1 tarefa aberta lida até aqui'),
    ).toBeTruthy();
    fireEvent.click(
      screen.getByRole('button', { name: 'Carregar mais tarefas' }),
    );

    expect(await screen.findByText('2 tarefas abertas')).toBeTruthy();
    expect(tasks.myListings.at(-1)).toMatchObject({ cursor: '1' });
  });

  it('sem tasks:complete, mostra as tarefas sem a decisão', async () => {
    renderInbox({ permissions: ['tasks:read'] });

    await screen.findByText('2 tarefas abertas');
    expect(screen.queryByRole('columnheader', { name: 'Ações' })).toBeNull();
    expect(screen.queryByRole('button', { name: /^Decidir/ })).toBeNull();
  });

  it('pede o campo obrigatório antes de concluir e grava a decisão com o valor', async () => {
    const { tasks } = renderInbox();
    const dialog = await openDecision('Revisar contrato');

    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Concluir etapa' }),
    );
    expect((await within(dialog).findByRole('alert')).textContent).toBe(
      'Preencha: Parecer.',
    );
    expect(tasks.decisions).toEqual([]);

    fireEvent.change(within(dialog).getByLabelText(/Parecer/), {
      target: { value: 'De acordo' },
    });
    fireEvent.change(within(dialog).getByLabelText('Observação'), {
      target: { value: ' Sem ressalvas ' },
    });
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Concluir etapa' }),
    );

    expect(
      await screen.findByText(
        'Revisar contrato: Decisão gravada. O processo segue em instantes.',
      ),
    ).toBeTruthy();
    expect(tasks.decisions[0]).toMatchObject({
      workspaceId: WORKSPACE_ID,
      taskId: 'run-1.a-1',
      action: 'complete',
      values: { 'f-1': 'De acordo' },
      note: 'Sem ressalvas',
    });
    expect(await screen.findByText('1 tarefa aberta')).toBeTruthy();
  });

  it('aciona a exceção da etapa', async () => {
    const { tasks } = renderInbox();
    const dialog = await openDecision('Revisar contrato');

    fireEvent.change(within(dialog).getByLabelText('O que fazer'), {
      target: { value: 'raise' },
    });
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Acionar exceção' }),
    );
    expect((await within(dialog).findByRole('alert')).textContent).toBe(
      'Escolha a exceção a acionar.',
    );
    fireEvent.change(within(dialog).getByLabelText('Exceção'), {
      target: { value: 'e-1' },
    });
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Acionar exceção' }),
    );

    await screen.findByText(/Revisar contrato: Decisão gravada\./);
    expect(tasks.decisions[0]).toMatchObject({
      action: 'raise',
      exception: 'e-1',
    });
  });

  it('mostra a recusa anterior do processo e diz que a exceção que não interrompe deixa a etapa aberta', async () => {
    const tasks = fakeTaskApi([
      fakeTask({
        stepName: 'Conferir nota',
        rejection: 'O valor passa do limite da etapa.',
        exceptions: [{ id: 'e-2', name: 'Pedir revisão', interrupting: false }],
      }),
    ]);
    renderInbox({ tasks });
    const dialog = await openDecision('Conferir nota');

    expect(
      within(dialog).getByText(/O valor passa do limite da etapa\./),
    ).toBeTruthy();
    fireEvent.change(within(dialog).getByLabelText('O que fazer'), {
      target: { value: 'raise' },
    });
    const option = within(dialog).getByRole('option', {
      name: 'Pedir revisão (abre um caminho a mais, e a etapa continua)',
    });
    expect(option).toBeTruthy();
    fireEvent.change(within(dialog).getByLabelText('Exceção'), {
      target: { value: 'e-2' },
    });
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Acionar exceção' }),
    );

    expect(
      await screen.findByText(
        'Conferir nota: Exceção acionada. A etapa continua aberta, e um caminho a mais começou.',
      ),
    ).toBeTruthy();
  });

  it('mostra na janela a recusa do serviço, com a mesma chave na nova tentativa', async () => {
    const { tasks } = renderInbox();
    tasks.failNext(
      'decideTask',
      taskRefusal({ status: 409, code: 'run_paused' }),
    );
    const dialog = await openDecision('Revisar contrato');
    fireEvent.change(within(dialog).getByLabelText(/Parecer/), {
      target: { value: 'Ok' },
    });

    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Concluir etapa' }),
    );

    expect(
      await within(dialog).findByText(
        'A execução do processo está pausada: a tarefa só aceita decisão depois da retomada.',
      ),
    ).toBeTruthy();
    fireEvent.click(
      within(dialog).getByRole('button', { name: 'Concluir etapa' }),
    );
    await screen.findByText(/Revisar contrato: Decisão gravada\./);
    const [first, second] = tasks.decisions;
    expect(second?.idempotencyKey).toBe(first?.idempotencyKey);
  });

  it('rotula a tarefa de compensação como "Compensação"', async () => {
    renderInbox({
      tasks: fakeTaskApi([
        fakeTask({
          taskId: 'run-3.a-1',
          cardId: 'c-1',
          stepName: 'Desfazer: Revisar contrato',
          nodeKind: 'compensation',
        }),
      ]),
    });

    const compensation = await screen.findByRole('row', {
      name: /Desfazer: Revisar contrato/,
    });

    expect(compensation.textContent).toContain('Compensação');
  });
});
