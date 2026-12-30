import {
  act,
  fireEvent,
  screen,
  waitFor,
  within,
} from '@testing-library/react';

import { failed } from '@/shared/api/api-result';
import { fakeProcessApi } from '@/shared/api/process-api-fake';
import { sampleProcess } from './model/sample-process';
import { mockReactFlow } from './react-flow-test-setup';
import {
  button,
  canvas,
  documentOf,
  draftStatus,
  findCanvasText,
  processSelect,
  renderWorkspace,
  twoProcesses,
} from './workspace-test-kit';

mockReactFlow();

afterEach(() => {
  window.history.replaceState(null, '', '/');
});

const ELSEWHERE = documentOf(sampleProcess);

async function leaveAndComeBack() {
  await act(async () => {
    fireEvent.blur(window);
    fireEvent.focus(window);
  });
}

function conflictNotice() {
  return screen.queryByText(/mudou em outro lugar/);
}

async function clickAndSettle(name: string) {
  await act(async () => {
    fireEvent.click(button(name));
  });
}

/** O editor com uma alteração por salvar sobre um rascunho que outra pessoa já regravou. */
async function editedOverStale() {
  const context = await renderWorkspace();
  context.api.writeElsewhere('p-1', ELSEWHERE);
  fireEvent.click(button('Inserir Temporizador'));
  return context;
}

describe('ProcessWorkspace: conflito de gravação', () => {
  it('mantém a edição na tela e oferece recarregar ou manter', async () => {
    await editedOverStale();

    await clickAndSettle('Salvar rascunho');

    expect(await screen.findByText(/mudou em outro lugar/)).toBeTruthy();
    expect(button('Recarregar do servidor')).toBeTruthy();
    expect(button('Manter a minha versão')).toBeTruthy();
    expect(within(canvas()).getByText('Temporizador')).toBeTruthy();
    expect(draftStatus()).toBe('Salvando…');
  });

  it('manter grava a versão da tela por cima e conclui o salvamento', async () => {
    const { api } = await editedOverStale();
    await clickAndSettle('Salvar rascunho');
    await screen.findByText(/mudou em outro lugar/);

    await clickAndSettle('Manter a minha versão');

    await waitFor(() => expect(conflictNotice()).toBeNull());
    expect(draftStatus()).toBe('Rascunho salvo no servidor.');
    expect(JSON.stringify(api.draftOf('p-1'))).toContain('timer');
  });

  it('recarregar reabre o editor com o que está no servidor e descarta a edição', async () => {
    const { api } = await editedOverStale();
    await clickAndSettle('Salvar rascunho');
    await screen.findByText(/mudou em outro lugar/);

    await clickAndSettle('Recarregar do servidor');

    await findCanvasText('Primeira etapa');
    await waitFor(() => expect(conflictNotice()).toBeNull());
    expect(within(canvas()).queryByText('Temporizador')).toBeNull();
    expect(JSON.stringify(api.draftOf('p-1'))).not.toContain('timer');
  });

  it('continua oferecendo a escolha quando o manter não chega ao servidor', async () => {
    const { api } = await editedOverStale();
    await clickAndSettle('Salvar rascunho');
    await screen.findByText(/mudou em outro lugar/);
    api.failNext('saveDraft', failed({ kind: 'network' }));

    await clickAndSettle('Manter a minha versão');

    expect(
      await screen.findByText(
        'A sua versão não pôde ser gravada. Tente de novo.',
      ),
    ).toBeTruthy();
    expect(conflictNotice()).toBeTruthy();
    await clickAndSettle('Manter a minha versão');
    await waitFor(() => expect(conflictNotice()).toBeNull());
  });

  it('a nova tentativa do manter leva a mesma chave', async () => {
    const { api } = await editedOverStale();
    await clickAndSettle('Salvar rascunho');
    await screen.findByText(/mudou em outro lugar/);
    const save = vi.spyOn(api, 'saveDraft');
    api.failNext('saveDraft', failed({ kind: 'network' }));

    await clickAndSettle('Manter a minha versão');
    await clickAndSettle('Manter a minha versão');
    await waitFor(() => expect(conflictNotice()).toBeNull());

    const [first, retry] = save.mock.calls.map(
      ([writing]) => writing.idempotencyKey,
    );
    expect(save).toHaveBeenCalledTimes(2);
    expect(retry).toBe(first);
  });

  it('salvar de novo depois da falha de rede leva a mesma chave', async () => {
    const { api } = await renderWorkspace();
    fireEvent.click(button('Inserir Temporizador'));
    const save = vi.spyOn(api, 'saveDraft');
    api.failNext('saveDraft', failed({ kind: 'network' }));

    await clickAndSettle('Salvar rascunho');
    await clickAndSettle('Tentar novamente');

    const [first, retry] = save.mock.calls.map(
      ([writing]) => writing.idempotencyKey,
    );
    expect(save).toHaveBeenCalledTimes(2);
    expect(retry).toBe(first);
  });

  it('tira a confirmação de troca da frente e troca depois de manter a versão', async () => {
    const { api } = await editedOverStale();

    fireEvent.change(processSelect(), { target: { value: 'p-2' } });
    const confirm = await screen.findByRole('dialog', {
      name: 'Alterações não salvas',
    });
    await act(async () => {
      fireEvent.click(
        within(confirm).getByRole('button', { name: 'Salvar e trocar' }),
      );
    });

    expect(await screen.findByText(/mudou em outro lugar/)).toBeTruthy();
    expect(
      screen.queryByRole('dialog', { name: 'Alterações não salvas' }),
    ).toBeNull();
    await clickAndSettle('Manter a minha versão');

    await waitFor(() => expect(processSelect().value).toBe('p-2'));
    expect(JSON.stringify(api.draftOf('p-1'))).toContain('timer');
  });
});

describe('ProcessWorkspace: volta para a aba', () => {
  it('relê o catálogo e reabre o editor quando o desenho mudou em outro lugar', async () => {
    const { api } = await renderWorkspace();
    await findCanvasText('Etapa de compras');
    api.writeElsewhere('p-1', ELSEWHERE);

    await leaveAndComeBack();

    await findCanvasText('Primeira etapa');
    expect(within(canvas()).queryByText('Etapa de compras')).toBeNull();
  });

  it('mantém o editor como está quando o desenho aberto não mudou', async () => {
    const { api } = await renderWorkspace();
    fireEvent.click(button('Inserir Temporizador'));
    await clickAndSettle('Salvar rascunho');
    await api.changeProcess({
      workspaceId: 'w-1',
      processId: 'p-2',
      name: 'Exemplo novo',
      revision: 1,
      idempotencyKey: 'k-1',
    });

    await leaveAndComeBack();

    await waitFor(() =>
      expect(processSelect().options[1].text).toBe('Exemplo novo'),
    );
    expect(draftStatus()).toBe('Rascunho salvo no servidor.');
    expect(within(canvas()).getByText('Temporizador')).toBeTruthy();
  });

  it('não reabre o editor com alteração não salva nele, e o que mudou fora aparece como conflito ao salvar', async () => {
    const { api } = await renderWorkspace();
    fireEvent.click(button('Inserir Temporizador'));
    api.writeElsewhere('p-1', ELSEWHERE);

    await leaveAndComeBack();

    expect(within(canvas()).getByText('Temporizador')).toBeTruthy();
    expect(conflictNotice()).toBeNull();
    await clickAndSettle('Salvar rascunho');
    expect(await screen.findByText(/mudou em outro lugar/)).toBeTruthy();
  });

  it('relê também quando não há processo aberto', async () => {
    const api = fakeProcessApi();
    await renderWorkspace({ api, withEditor: false });
    await api.createProcess({
      workspaceId: 'w-1',
      name: 'Meu processo',
      document: documentOf(sampleProcess),
      idempotencyKey: 'k-2',
    });
    expect(screen.getByText(/Nenhum processo neste espaço\./)).toBeTruthy();

    await leaveAndComeBack();

    await waitFor(() => expect(processSelect().value).toBe('p-1'));
    await findCanvasText('Primeira etapa');
  });

  it('abre outro processo quando o aberto saiu do serviço', async () => {
    const api = fakeProcessApi(twoProcesses());
    await renderWorkspace({ api });
    api.drop('p-1');

    await leaveAndComeBack();

    await waitFor(() => expect(processSelect().value).toBe('p-2'));
    await findCanvasText('Primeira etapa');
  });

  it('fica sem processo aberto quando o serviço não tem mais nenhum', async () => {
    const api = fakeProcessApi(twoProcesses());
    await renderWorkspace({ api });
    api.drop('p-1');
    api.drop('p-2');

    await leaveAndComeBack();

    expect(
      await screen.findByText(/Nenhum processo neste espaço\./),
    ).toBeTruthy();
  });
});
