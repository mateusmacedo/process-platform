import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';

import { failed } from '@/shared/api/api-result';
import {
  fakeAutomation,
  fakeAutomationApi,
} from '@/shared/api/automation-api-fake';

import { withEnabled } from './automations-content';
import { renderAutomations } from './automations-test-kit';

describe('AutomationsContent: estados', () => {
  it('mostra a carga enquanto o quadro e as automações chegam', () => {
    renderAutomations();

    expect(
      screen.getByText('Carregando as automações do quadro…'),
    ).toBeTruthy();
  });

  it('mostra a lista das automações do quadro com a situação de cada uma', async () => {
    renderAutomations({
      automations: fakeAutomationApi([
        fakeAutomation({ name: 'Mover ao concluir' }),
      ]),
    });

    expect(
      await screen.findByRole('cell', { name: 'Mover ao concluir' }),
    ).toBeTruthy();
    expect(screen.getByText('Ligada')).toBeTruthy();
  });

  it('mostra o estado vazio com os modelos para criar, quando pode editar', async () => {
    renderAutomations({ automations: fakeAutomationApi([]) });

    expect(
      await screen.findByText('Nenhuma automação neste quadro.'),
    ).toBeTruthy();
    expect(
      screen.getByRole('button', { name: 'Pai acompanha os filhos' }),
    ).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Criar do zero' })).toBeTruthy();
  });

  it('no estado vazio, quem só lê vê a mensagem sem os modelos', async () => {
    renderAutomations({ automations: fakeAutomationApi([]), canEdit: false });

    expect(
      await screen.findByText('Nenhuma automação neste quadro.'),
    ).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Criar do zero' })).toBeNull();
  });

  it('mostra o erro da leitura do quadro e tenta de novo', async () => {
    renderAutomations({ boardFails: true });

    expect(
      await screen.findByText(/O servidor encontrou um problema/),
    ).toBeTruthy();
    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));
    expect(
      await screen.findByText(/O servidor encontrou um problema/),
    ).toBeTruthy();
  });

  it('mostra o erro quando a lista de modelos falha', async () => {
    renderAutomations({
      automations: fakeAutomationApi([], {
        refuse: (operation) =>
          operation === 'listTemplates'
            ? { kind: 'server', status: 500 }
            : null,
      }),
    });

    expect(
      await screen.findByText(/O servidor encontrou um problema/),
    ).toBeTruthy();
  });
});

describe('AutomationsContent: permissão', () => {
  it('quem só lê vê a lista sem os botões de edição', async () => {
    renderAutomations({
      canEdit: false,
      automations: fakeAutomationApi([fakeAutomation()]),
    });

    expect(
      await screen.findByRole('cell', { name: 'Mover ao concluir' }),
    ).toBeTruthy();
    expect(screen.queryByRole('button', { name: 'Nova automação' })).toBeNull();
    expect(screen.queryByRole('button', { name: 'Editar' })).toBeNull();
    expect(screen.queryByRole('button', { name: 'Excluir' })).toBeNull();
  });

  it('quem pode editar vê o botão de nova automação e as ações da linha', async () => {
    renderAutomations({ automations: fakeAutomationApi([fakeAutomation()]) });

    expect(
      await screen.findByRole('button', { name: 'Nova automação' }),
    ).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Editar' })).toBeTruthy();
  });
});

describe('AutomationsContent: ações', () => {
  it('liga e desliga pela definição gravada, com a revisão lida antes', async () => {
    const automations = fakeAutomationApi([fakeAutomation()]);
    renderAutomations({ automations });

    fireEvent.click(await screen.findByRole('button', { name: 'Desligar' }));

    expect(await screen.findByRole('button', { name: 'Ligar' })).toBeTruthy();
    expect(automations.automations()[0]?.enabled).toBe(false);
  });

  it('mostra a falha de ligar sem trocar a situação da linha', async () => {
    const base = fakeAutomationApi([fakeAutomation()]);
    renderAutomations({
      automations: {
        ...base,
        changeAutomation: async () => failed({ kind: 'server', status: 500 }),
      },
    });

    fireEvent.click(await screen.findByRole('button', { name: 'Desligar' }));

    expect(await screen.findByRole('alert')).toBeTruthy();
    expect(screen.getByRole('button', { name: 'Desligar' })).toBeTruthy();
  });

  it('abre a criação pelo botão de nova automação', async () => {
    renderAutomations({ automations: fakeAutomationApi([fakeAutomation()]) });

    fireEvent.click(
      await screen.findByRole('button', { name: 'Nova automação' }),
    );

    expect(
      within(screen.getByRole('dialog')).getByText('Nova automação'),
    ).toBeTruthy();
  });

  it('abre a edição e o teste da linha escolhida', async () => {
    renderAutomations({ automations: fakeAutomationApi([fakeAutomation()]) });

    fireEvent.click(await screen.findByRole('button', { name: 'Editar' }));
    expect(
      within(screen.getByRole('dialog')).getByText('Editar automação'),
    ).toBeTruthy();
    fireEvent.click(
      within(screen.getByRole('dialog')).getByRole('button', {
        name: 'Cancelar',
      }),
    );
    await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());

    fireEvent.click(screen.getByRole('button', { name: 'Testar' }));
    expect(
      within(screen.getByRole('dialog')).getByText(
        'Testar "Mover ao concluir"',
      ),
    ).toBeTruthy();
  });

  it('exclui depois da confirmação e volta ao estado vazio', async () => {
    renderAutomations({ automations: fakeAutomationApi([fakeAutomation()]) });

    fireEvent.click(await screen.findByRole('button', { name: 'Excluir' }));
    fireEvent.click(
      within(screen.getByRole('dialog')).getByRole('button', {
        name: 'Excluir automação',
      }),
    );

    expect(
      await screen.findByText('Nenhuma automação neste quadro.'),
    ).toBeTruthy();
  });

  it('cria a partir de um modelo do estado vazio', async () => {
    const automations = fakeAutomationApi([]);
    renderAutomations({ automations });

    fireEvent.click(
      await screen.findByRole('button', { name: 'Pai acompanha os filhos' }),
    );

    expect(
      within(screen.getByRole('dialog')).getByText('Nova automação'),
    ).toBeTruthy();
  });
});

describe('withEnabled', () => {
  it('troca só o campo de ligada e mantém as ações como foram gravadas', () => {
    const automation = fakeAutomation({ condition: 'x > 1' });

    const definition = withEnabled(automation, false);

    expect(definition).toEqual({
      name: automation.name,
      enabled: false,
      trigger: automation.trigger,
      condition: 'x > 1',
      actions: automation.actions,
    });
  });
});
