import {
  act,
  fireEvent,
  screen,
  waitFor,
  within,
} from '@testing-library/react';

import { failed } from '@/shared/api/api-result';
import { refusal } from '@/shared/api/process-api-fake';

import { mockReactFlow } from './react-flow-test-setup';
import {
  button,
  canvas,
  draftStatus,
  findCanvasText,
  PUBLISHED_NAME,
  processSelect,
  renderWorkspace,
  settleValidation,
} from './workspace-test-kit';

mockReactFlow();

afterEach(() => {
  window.history.replaceState(null, '', '/');
});

function openMenu(processName: string) {
  fireEvent.click(button(`Ações do processo ${processName}`));
}

async function dialog(name: string) {
  return screen.findByRole('dialog', { name });
}

function optionNames() {
  return [...processSelect().options].map((item) => item.text);
}

async function insertTimerAndSave() {
  fireEvent.click(button('Inserir Temporizador'));
  await act(async () => {
    fireEvent.click(button('Salvar rascunho'));
  });
}

describe('ProcessWorkspace: publicação', () => {
  it('salva o rascunho no serviço e marca a versão com alterações', async () => {
    const { api } = await renderWorkspace({ lastActive: 'p-2' });
    expect(screen.getByText('Publicada v1')).toBeTruthy();

    await insertTimerAndSave();

    expect(JSON.stringify(api.draftOf('p-2'))).toContain('timer');
    expect(
      await screen.findByText('Publicada v1, com alterações não publicadas'),
    ).toBeTruthy();
    expect(draftStatus()).toBe('Rascunho salvo no servidor.');
  });

  it('publica a versão do processo e conta o rascunho como salvo', async () => {
    const { api } = await renderWorkspace();

    await act(async () => {
      fireEvent.click(button('Publicar versão'));
    });

    expect(await screen.findByText('Versão 1 publicada.')).toBeTruthy();
    expect(await screen.findByText('Publicada v1')).toBeTruthy();
    expect(draftStatus()).toBe('Rascunho salvo no servidor.');
    expect(api.versionsOf('p-1')).toHaveLength(1);
    expect(button('Versões (1)').disabled).toBe(false);
  });

  it('grava o rascunho alterado e publica a revisão que gravou', async () => {
    const { api } = await renderWorkspace();
    fireEvent.click(button('Inserir Anotação'));
    await settleValidation();

    await act(async () => {
      fireEvent.click(button('Publicar versão'));
    });

    expect(await screen.findByText('Versão 1 publicada.')).toBeTruthy();
    expect(api.versionsOf('p-1')[0]?.sourceRevision).toBe(
      api.draftOf('p-1')?.revision.id,
    );
    expect(api.draftOf('p-1')?.revision.number).toBe(2);
    expect(JSON.stringify(api.draftOf('p-1'))).toContain('annotation');
  });

  it('não deixa publicar com erro que o serviço aponta e explica o motivo', async () => {
    const { api } = await renderWorkspace();
    api.respondValidation((document) => ({
      issues: JSON.stringify(document).includes('"type":"decision"')
        ? [1, 2, 3].map((number) => ({
            key: `no-connection:${number}`,
            code: 'no-connection',
            severity: 'error' as const,
            message: `Problema ${number}.`,
          }))
        : [],
      levels: [],
    }));

    fireEvent.click(button('Inserir Decisão exclusiva'));

    const reason = await screen.findByText(
      'Corrija os 3 erros do processo para publicar.',
      {},
      { timeout: 3000 },
    );
    const publish = button('Publicar versão');
    expect(publish.disabled).toBe(true);
    expect(publish.getAttribute('aria-describedby')).toBe(reason.id);
  });

  it('espera a validação do desenho editado antes de liberar a publicação', async () => {
    await renderWorkspace();

    fireEvent.click(button('Inserir Anotação'));

    expect(screen.getByText('Validando o processo…')).toBeTruthy();
    expect(button('Publicar versão').disabled).toBe(true);
    await settleValidation();
    expect(button('Publicar versão').disabled).toBe(false);
  });

  it('explica que nada mudou desde a última versão', async () => {
    await renderWorkspace({ lastActive: 'p-2' });

    expect(button('Publicar versão').disabled).toBe(true);
    expect(
      screen.getByText('Não há alterações desde a versão 1.'),
    ).toBeTruthy();
  });

  it('avisa quando o serviço não responde ao pedido da versão', async () => {
    const { api } = await renderWorkspace();
    api.failNext('publishVersion', failed({ kind: 'network' }));

    await act(async () => {
      fireEvent.click(button('Publicar versão'));
    });

    expect((await screen.findByRole('alert')).textContent).toBe(
      'A versão não pôde ser gravada no servidor. A edição continua aqui.',
    );
    expect(screen.getByText('Rascunho')).toBeTruthy();
  });

  it('mostra a mensagem do serviço quando ele recusa a publicação', async () => {
    const { api } = await renderWorkspace();
    api.failNext('publishVersion', refusal(409, 'revision_already_published'));

    await act(async () => {
      fireEvent.click(button('Publicar versão'));
    });

    expect((await screen.findByRole('alert')).textContent).toBe(
      'Esta revisão do rascunho já foi publicada como uma versão.',
    );
  });

  it('põe no desenho os problemas que o serviço devolve ao recusar o grafo e bloqueia nova publicação', async () => {
    const { api } = await renderWorkspace();
    api.rejectNextPublication([
      {
        key: 'no-exit:task-1',
        code: 'no-exit',
        severity: 'error',
        nodeId: 'task-1',
        message: 'O bloco não tem saída.',
      },
    ]);

    await act(async () => {
      fireEvent.click(button('Publicar versão'));
    });

    expect((await screen.findByRole('alert')).textContent).toBe(
      'O desenho tem erros. Corrija-os para publicar.',
    );
    expect(
      within(
        screen.getByRole('toolbar', { name: 'Ações do editor' }),
      ).getByRole('status').textContent,
    ).toContain('1 problema');
    expect(
      screen.getByText('Corrija o erro do processo para publicar.'),
    ).toBeTruthy();
    expect(button('Publicar versão').disabled).toBe(true);
    expect(api.versionsOf('p-1')).toEqual([]);
  });

  it('abre uma versão como rascunho, depois de confirmar', async () => {
    const { api } = await renderWorkspace({ lastActive: 'p-2' });
    fireEvent.click(button('Inserir Temporizador'));

    fireEvent.click(button('Versões (1)'));
    const versions = await dialog(`Versões de ${PUBLISHED_NAME}`);
    expect(await within(versions).findByText('Versão 1')).toBeTruthy();
    fireEvent.click(
      within(versions).getByRole('button', {
        name: 'Abrir a versão 1 como rascunho',
      }),
    );
    const confirm = await dialog('Abrir a versão 1 como rascunho');
    await act(async () => {
      fireEvent.click(
        within(confirm).getByRole('button', { name: 'Substituir o rascunho' }),
      );
    });

    await findCanvasText('Primeira etapa');
    await waitFor(() =>
      expect(within(canvas()).queryByText('Temporizador')).toBeNull(),
    );
    expect(draftStatus()).toBe('Rascunho salvo no servidor.');
    expect(JSON.stringify(api.draftOf('p-2'))).not.toContain('timer');
    expect(api.draftOf('p-2')?.revision.number).toBe(2);
  });

  it('volta à lista de versões quando a substituição é cancelada', async () => {
    await renderWorkspace({ lastActive: 'p-2' });

    fireEvent.click(button('Versões (1)'));
    const versions = await dialog(`Versões de ${PUBLISHED_NAME}`);
    fireEvent.click(
      await within(versions).findByRole('button', {
        name: 'Abrir a versão 1 como rascunho',
      }),
    );
    const confirm = await dialog('Abrir a versão 1 como rascunho');
    fireEvent.click(within(confirm).getByRole('button', { name: 'Cancelar' }));

    expect(await dialog(`Versões de ${PUBLISHED_NAME}`)).toBeTruthy();
  });
});

describe('ProcessWorkspace: ações do catálogo', () => {
  it('cria um processo com nome único, abre o exemplo nele e mostra a recusa do nome repetido', async () => {
    const { api } = await renderWorkspace();

    fireEvent.click(button('Novo processo'));
    const form = await dialog('Novo processo');
    const name = within(form).getByLabelText('Nome do processo');
    fireEvent.change(name, { target: { value: 'meu PROCESSO' } });
    await act(async () => {
      fireEvent.click(
        within(form).getByRole('button', { name: 'Criar processo' }),
      );
    });
    expect(
      await within(form).findByText(
        'Já existe um processo com esse nome neste espaço.',
      ),
    ).toBeTruthy();
    fireEvent.change(name, { target: { value: ' Entregas ' } });
    await act(async () => {
      fireEvent.click(
        within(form).getByRole('button', { name: 'Criar processo' }),
      );
    });

    await waitFor(() =>
      expect(processSelect().selectedOptions[0].textContent).toBe('Entregas'),
    );
    await findCanvasText('Primeira etapa');
    expect(draftStatus()).toBe('Rascunho salvo no servidor.');
    expect(api.summaries().at(-1)?.name).toBe('Entregas');
    expect(screen.queryByRole('dialog', { name: 'Novo processo' })).toBeNull();
  });

  it('renomeia e descreve o processo aberto', async () => {
    await renderWorkspace();

    openMenu('Meu processo');
    fireEvent.click(button('Renomear processo'));
    const rename = await dialog('Renomear processo');
    fireEvent.change(within(rename).getByLabelText('Nome do processo'), {
      target: { value: 'Compras' },
    });
    await act(async () => {
      fireEvent.click(within(rename).getByRole('button', { name: 'Renomear' }));
    });
    await waitFor(() => expect(optionNames()[0]).toBe('Compras'));
    openMenu('Compras');
    fireEvent.click(button('Editar descrição'));
    const describe = await dialog('Editar descrição');
    fireEvent.change(within(describe).getByLabelText('Descrição do processo'), {
      target: { value: 'Pedidos de material.' },
    });
    await act(async () => {
      fireEvent.click(
        within(describe).getByRole('button', { name: 'Salvar descrição' }),
      );
    });

    expect(await screen.findByText('Pedidos de material.')).toBeTruthy();
  });

  it('duplica o processo aberto e abre a cópia', async () => {
    await renderWorkspace();

    openMenu('Meu processo');
    fireEvent.click(button('Duplicar processo'));

    await waitFor(() =>
      expect(processSelect().selectedOptions[0].textContent).toBe(
        'Meu processo (cópia 1)',
      ),
    );
    await findCanvasText('Etapa de compras');
  });

  it('arquiva o processo aberto, abre o vizinho e restaura pelos arquivados', async () => {
    await renderWorkspace();

    openMenu('Meu processo');
    fireEvent.click(button('Arquivar processo'));
    await act(async () => {
      fireEvent.click(
        within(await dialog('Arquivar processo')).getByRole('button', {
          name: 'Arquivar',
        }),
      );
    });
    await waitFor(() => expect(optionNames()).toEqual([PUBLISHED_NAME]));
    expect(processSelect().value).toBe('p-2');

    openMenu(PUBLISHED_NAME);
    expect(button('Arquivar processo').disabled).toBe(true);
    fireEvent.click(button('Arquivados (1)'));
    const archived = await dialog('Processos arquivados');
    await act(async () => {
      fireEvent.click(
        within(archived).getByRole('button', {
          name: 'Restaurar Meu processo',
        }),
      );
    });

    await waitFor(() =>
      expect(optionNames()).toEqual(['Meu processo', PUBLISHED_NAME]),
    );
    expect(
      await within(archived).findByText('Nenhum processo arquivado.'),
    ).toBeTruthy();
    fireEvent.click(within(archived).getByRole('button', { name: 'Fechar' }));
  });

  it('avisa a recusa do serviço a uma ação que não tem diálogo', async () => {
    const { api } = await renderWorkspace();
    api.failNext('archiveProcess', failed({ kind: 'timeout' }));

    openMenu('Meu processo');
    fireEvent.click(button('Arquivar processo'));
    await act(async () => {
      fireEvent.click(
        within(await dialog('Arquivar processo')).getByRole('button', {
          name: 'Arquivar',
        }),
      );
    });

    expect(
      await screen.findByText(
        'O servidor demorou demais para responder. Tente de novo.',
      ),
    ).toBeTruthy();
    expect(processSelect().value).toBe('p-1');
  });
});
