import { act, fireEvent, render, screen } from '@testing-library/react';

import { mockReactFlow } from '../react-flow-test-setup';
import { workspaceSession } from '../service-test-kit';
import { NO_WORKSPACE_MESSAGE } from '../use-boards-reading';
import {
  alertText,
  backLink,
  boardWith,
  diagramRun,
  diagramServer,
  openAddress,
  Route,
  renderDiagram,
} from './run-diagram-test-kit';

mockReactFlow();

/** A pessoa sai da aba e volta para ela. */
async function leaveAndComeBack() {
  await act(async () => {
    fireEvent.blur(window);
    fireEvent.focus(window);
  });
}

describe('RunDiagram com a API do painel', () => {
  beforeEach(() => {
    openAddress('?ref=board-1:card-1');
  });

  afterEach(() => {
    openAddress('');
  });

  it('mostra o carregamento enquanto a API não responde', async () => {
    renderDiagram();

    expect(screen.getByText('Carregando a execução…')).toBeTruthy();
    await screen.findByRole('heading', { name: diagramRun.name });
  });

  it('mostra a situação lida do quadro sobre o desenho lido da definição', async () => {
    renderDiagram();

    expect(
      await screen.findByRole('heading', { name: diagramRun.name }),
    ).toBeTruthy();
    expect(screen.getByText('Versão 1')).toBeTruthy();
    expect(screen.getByText('Em andamento')).toBeTruthy();
    expect(screen.getByText('QD-1 Atender o pedido')).toBeTruthy();
    expect(backLink('Voltar ao card').getAttribute('href')).toBe(
      '/quadro?quadro=board-1&card=QD-1',
    );
    expect(
      await screen.findByRole('group', { name: 'Etapa: Separar, etapa atual' }),
    ).toBeTruthy();
  });

  it('sem a referência no endereço, explica e oferece a volta ao quadro', async () => {
    openAddress('');

    const { service } = renderDiagram();

    expect(await alertText()).toContain('Nenhuma execução foi indicada.');
    expect(backLink('Voltar ao quadro').getAttribute('href')).toBe('/quadro');
    expect(service.calls).toEqual([]);
  });

  it('sem espaço de trabalho ativo, pede para escolher um, sem ler o quadro', async () => {
    const { service, api } = diagramServer();
    render(<Route visible api={api} session={workspaceSession(null)} />);

    expect(await alertText()).toContain(NO_WORKSPACE_MESSAGE);
    expect(service.calls).toEqual([]);
  });

  it('com a referência incompleta, explica como a que falta', async () => {
    openAddress('?ref=board-1');

    renderDiagram();

    expect(await alertText()).toContain('Nenhuma execução foi indicada.');
  });

  it('quando a leitura falha, mostra o motivo e lê de novo ao tentar', async () => {
    const setup = diagramServer();
    setup.service.failNext({ operation: 'viewBoard', kind: 'network' });
    renderDiagram(setup);
    expect(await alertText()).toContain(
      'Não foi possível carregar a execução.',
    );
    expect(await alertText()).toContain(
      'Não foi possível falar com o servidor',
    );

    fireEvent.click(screen.getByRole('button', { name: 'Tentar de novo' }));

    expect(
      await screen.findByRole('heading', { name: diagramRun.name }),
    ).toBeTruthy();
  });

  it('explica quando o quadro não existe mais', async () => {
    openAddress('?ref=board-9:card-1');

    renderDiagram();

    expect(await alertText()).toContain(
      'O quadro desta execução não foi encontrado.',
    );
    expect(backLink('Voltar ao quadro').getAttribute('href')).toBe('/quadro');
  });

  it('explica quando o card não está mais no quadro e volta ao quadro dele', async () => {
    openAddress('?ref=board-1:card-9');

    renderDiagram();

    expect(await alertText()).toContain(
      'O card desta execução não está mais no quadro.',
    );
    expect(backLink('Voltar ao quadro').getAttribute('href')).toBe(
      '/quadro?quadro=board-1',
    );
  });

  it('explica quando o card não tem mais processo e volta ao card', async () => {
    const setup = diagramServer();
    setup.service.put(boardWith(undefined));

    renderDiagram(setup);

    expect(await alertText()).toContain(
      'O card QD-1 Atender o pedido não tem processo em execução.',
    );
    expect(backLink('Voltar ao card').getAttribute('href')).toBe(
      '/quadro?quadro=board-1&card=QD-1',
    );
  });

  it('explica quando o servidor não tem o desenho da versão', async () => {
    const setup = diagramServer();
    setup.processDefinitions.drop(diagramRun.definitionId);

    renderDiagram(setup);

    expect(await alertText()).toContain(
      `O desenho da versão 1 de ${diagramRun.name} não está no servidor.`,
    );
    expect(backLink('Voltar ao card')).toBeTruthy();
  });

  it('relê a situação quando a pessoa volta para a aba, sem trocar a tela pelo carregamento', async () => {
    const { service } = renderDiagram();
    await screen.findByText('Em andamento');
    service.put(boardWith({ ...diagramRun, status: 'cancelled', tokens: [] }));

    await leaveAndComeBack();

    expect(await screen.findByText('Cancelada')).toBeTruthy();
    expect(screen.queryByText('Carregando a execução…')).toBeNull();
  });

  it('mantém a situação na tela quando a releitura da volta falha', async () => {
    const { service } = renderDiagram();
    await screen.findByText('Em andamento');
    service.failNext({ operation: 'viewBoard', kind: 'network' });

    await leaveAndComeBack();

    expect(service.targetsOf('viewBoard')).toHaveLength(2);
    expect(screen.getByText('Em andamento')).toBeTruthy();
    expect(screen.queryByRole('alert')).toBeNull();
  });

  it('não pede outra leitura na volta enquanto a primeira não terminou', async () => {
    const { service } = renderDiagram();

    await leaveAndComeBack();
    await screen.findByText('Em andamento');

    expect(service.targetsOf('viewBoard')).toHaveLength(1);
  });

  it('lê o endereço novo quando a rota escondida reaparece, e descarta a resposta do pedido anterior', async () => {
    const { service, api } = diagramServer();
    const { rerender } = render(<Route visible api={api} />);
    openAddress('?ref=board-1:card-9');
    rerender(<Route visible={false} api={api} />);

    rerender(<Route visible api={api} />);

    expect(await alertText()).toContain(
      'O card desta execução não está mais no quadro.',
    );
    expect(service.targetsOf('viewBoard')).toHaveLength(2);
    expect(screen.queryByRole('heading', { name: diagramRun.name })).toBeNull();
  });
});
