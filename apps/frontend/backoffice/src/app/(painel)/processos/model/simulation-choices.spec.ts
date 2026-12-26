import type { ProcessStart } from '@/shared/process/process-starts';
import { simulationChoices } from './simulation-choices';

const PLAIN: ProcessStart = { nodeId: 's-1', name: 'Loja', events: [] };

describe('escolha do Início da simulação', () => {
  it('não pergunta sem Início nem com um só Início sem gatilho', () => {
    expect(simulationChoices([])).toEqual([]);
    expect(simulationChoices([PLAIN])).toEqual([]);
  });

  it('pergunta com um só Início por evento, que precisa dos dados dele', () => {
    const start: ProcessStart = {
      nodeId: 's-2',
      name: 'Pedido chegou',
      events: [{ definitionId: 'd', kind: 'message', eventName: 'pedido' }],
    };

    expect(simulationChoices([start])).toEqual([
      {
        key: 's-2:d',
        label: 'Pedido chegou: Mensagem pedido',
        event: start.events[0],
        start: { nodeId: 's-2', definitionId: 'd' },
      },
    ]);
  });

  it('oferece cada Início sem gatilho e cada evento, na ordem do desenho', () => {
    const labels = simulationChoices([
      PLAIN,
      { nodeId: 's-2', name: 'Site', events: [] },
      {
        nodeId: 's-3',
        name: 'Rotina',
        events: [
          { definitionId: 'd-1', kind: 'timer' },
          { definitionId: 'd-2', kind: 'signal', eventName: 'fechou' },
        ],
      },
    ]).map(({ label }) => label);

    expect(labels).toEqual([
      'Loja: sem gatilho',
      'Site: sem gatilho',
      'Rotina: Tempo',
      'Rotina: Sinal fechou',
    ]);
  });
});
