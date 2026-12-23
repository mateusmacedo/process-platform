import { fireEvent, screen, within } from '@testing-library/react';
import { block } from '../model/test-graph';
import { renderBlock } from './block-properties-test-kit';

describe('BlockProperties: atividades', () => {
  it('converte a Etapa depois de mostrar que nada se perde', async () => {
    const commands = renderBlock({
      graph: { nodes: [block({ id: 'step', type: 'task' })], edges: [] },
      nodeId: 'step',
    });

    fireEvent.click(
      screen.getByRole('button', { name: 'Converter em Tarefa humana' }),
    );
    const dialog = await screen.findByRole('dialog');
    expect(within(dialog).getByText(/Sem incompatibilidades/)).toBeTruthy();
    fireEvent.click(within(dialog).getByRole('button', { name: 'Converter' }));

    expect(commands.convert).toHaveBeenCalledWith({
      nodeId: 'step',
      to: 'human-task',
    });
  });

  it('edita os campos da Tarefa humana, troca a raia e prende exceção', () => {
    const commands = renderBlock({
      graph: {
        nodes: [block({ id: 'person', type: 'human-task' })],
        edges: [],
      },
      nodeId: 'person',
    });

    fireEvent.change(screen.getByLabelText('Instruções'), {
      target: { value: 'Conferir o contrato' },
    });
    fireEvent.change(screen.getByLabelText('Raia'), {
      target: { value: 'legal' },
    });
    fireEvent.click(
      screen.getByRole('button', { name: 'Adicionar evento de exceção' }),
    );

    expect(commands.updateBlock).toHaveBeenCalledWith({
      nodeId: 'person',
      patch: { instructions: 'Conferir o contrato' },
    });
    expect(commands.moveToLane).toHaveBeenCalledWith({
      nodeId: 'person',
      laneId: 'legal',
    });
    expect(commands.addException).toHaveBeenCalledWith('person');
  });

  it('escolhe o canal numa lista fechada', () => {
    const commands = renderBlock({
      graph: { nodes: [block({ id: 'm', type: 'send-message' })], edges: [] },
      nodeId: 'm',
    });
    const channel = screen.getByLabelText('Canal') as HTMLSelectElement;

    expect([...channel.options].map((option) => option.text)).toEqual([
      'Escolha o canal',
      'E-mail',
      'SMS',
      'Aplicativo de mensagens',
      'Notificação no sistema',
    ]);
    fireEvent.change(channel, { target: { value: 'sms' } });
    expect(commands.updateBlock).toHaveBeenCalledWith({
      nodeId: 'm',
      patch: { channel: 'sms' },
    });
  });

  it.each([
    ['human-task', 'Papel responsável'],
    ['approval', 'Papel aprovador'],
  ])(
    'mostra o responsável logo depois do papel (%s), sem responsável por padrão',
    (type, roleLabel) => {
      renderBlock({
        graph: { nodes: [block({ id: 'b', type })], edges: [] },
        nodeId: 'b',
        lanes: [],
      });
      const labels = [...document.querySelectorAll('label')].map(
        (label) => label.textContent,
      );

      expect(labels[labels.indexOf(roleLabel) + 1]).toBe('Responsável');
      expect(
        (screen.getByLabelText('Responsável') as HTMLSelectElement).value,
      ).toBe('anyone');
    },
  );

  it('mostra o papel da raia sem campo de texto quando há raias', () => {
    renderBlock({
      graph: {
        nodes: [
          block({
            id: 'p',
            type: 'human-task',
            data: { role: 'Jurídico', laneId: 'legal' },
          }),
        ],
        edges: [],
      },
      nodeId: 'p',
    });

    expect(screen.queryByLabelText('Papel responsável')).toBeNull();
    expect(
      screen.getByText(/Papel responsável/).closest('p')?.textContent,
    ).toBe('Papel responsável: Jurídico');
  });

  it('edita papel aprovador, instruções e prazo da Aprovação e prende exceção', () => {
    const commands = renderBlock({
      graph: { nodes: [block({ id: 'ok', type: 'approval' })], edges: [] },
      nodeId: 'ok',
      lanes: [],
    });

    fireEvent.change(screen.getByLabelText('Papel aprovador'), {
      target: { value: 'Diretoria' },
    });
    fireEvent.change(screen.getByLabelText('Instruções'), {
      target: { value: 'Confira o orçamento.' },
    });
    fireEvent.click(
      screen.getByLabelText(
        'Tem prazo de atendimento (abre a saída Prazo expirado)',
      ),
    );
    fireEvent.click(
      screen.getByRole('button', { name: 'Adicionar evento de exceção' }),
    );

    expect(commands.updateBlock).toHaveBeenCalledWith({
      nodeId: 'ok',
      patch: { role: 'Diretoria' },
    });
    expect(commands.updateBlock).toHaveBeenCalledWith({
      nodeId: 'ok',
      patch: { instructions: 'Confira o orçamento.' },
    });
    expect(commands.updateBlock).toHaveBeenCalledWith({
      nodeId: 'ok',
      patch: { dueIn: { amount: 1, unit: 'hours' } },
    });
    expect(commands.addException).toHaveBeenCalledWith('ok');
    expect(screen.queryByLabelText('Resultado esperado')).toBeNull();
    expect(screen.queryByRole('button', { name: /Converter em/ })).toBeNull();
  });

  it('mostra o papel aprovador pela raia quando o processo tem raias', () => {
    renderBlock({
      graph: { nodes: [block({ id: 'ok', type: 'approval' })], edges: [] },
      nodeId: 'ok',
    });

    expect(screen.queryByLabelText('Papel aprovador')).toBeNull();
    expect(screen.getByText(/Papel aprovador/).closest('p')?.textContent).toBe(
      'Papel aprovador: escolha a raia da aprovação abaixo',
    );
  });

  it.each(['task', 'human-task', 'approval'])(
    'oferece os campos a preencher no bloco %s',
    (type) => {
      const commands = renderBlock({
        graph: { nodes: [block({ id: 'step', type })], edges: [] },
        nodeId: 'step',
      });

      fireEvent.click(
        screen.getByRole('button', { name: 'Abrir o construtor' }),
      );

      expect(
        screen.getByRole('group', { name: 'Campos a preencher' }),
      ).toBeTruthy();
      expect(commands.openFormBuilder).toHaveBeenCalledWith('step');
    },
  );

  it('não oferece campos a preencher no bloco de passagem', () => {
    renderBlock({
      graph: {
        nodes: [block({ id: 'wait', type: 'timer' })],
        edges: [],
      },
      nodeId: 'wait',
    });

    expect(
      screen.queryByRole('button', { name: 'Abrir o construtor' }),
    ).toBeNull();
  });

  it('pede a atividade na Tarefa automatizada, sem campos do resultado para declarar', () => {
    renderBlock({
      graph: {
        nodes: [block({ id: 'bot', type: 'automated-task' })],
        edges: [],
      },
      nodeId: 'bot',
    });

    expect(screen.getByLabelText('Atividade')).toBeTruthy();
    expect(
      screen.queryByRole('button', { name: 'Abrir o construtor' }),
    ).toBeNull();
  });
});
