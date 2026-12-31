import { unknownProperties } from './unknown-properties';

interface Block {
  readonly type: string;
  readonly data: object;
}

function draft({ type, data }: Block): string {
  return JSON.stringify({
    version: 1,
    lanes: [],
    graph: {
      nodes: [{ id: 'a', type, position: { x: 0, y: 0 }, data }],
      edges: [],
    },
  });
}

const DURATION = { amount: 2, unit: 'days' };
const UNTIL = '2027-01-10T09:00';

describe('unknownProperties: rascunho antigo com tempo', () => {
  it.each<[string, Block]>([
    [
      'o bloco Esperar por duração',
      {
        type: 'timer',
        data: { label: 'Esperar', timerMode: 'duration', duration: DURATION },
      },
    ],
    [
      'o bloco Esperar até uma data',
      {
        type: 'timer',
        data: { label: 'Esperar', timerMode: 'until', until: UNTIL },
      },
    ],
    [
      'o evento de borda por prazo',
      {
        type: 'exception',
        data: {
          label: 'Prazo',
          exceptionTrigger: 'timeout',
          timeout: DURATION,
        },
      },
    ],
  ])('não acusa %s, que o leitor converte', (_title, block) => {
    expect(unknownProperties(draft(block))).toEqual([]);
  });

  // WHY: valor que o leitor aceita é regravado em qualquer bloco; só o que ele descarta mostra a perda.
  it.each([
    ['timerMode', 'quando der'],
    ['duration', 'logo'],
    ['until', 'amanhã'],
    ['exceptionTrigger', 'outro'],
    ['timeout', 'logo'],
  ])('continua acusando %s perdido num bloco de outro tipo', (key, value) => {
    const data = { label: 'Tarefa', [key]: value };

    const lost = unknownProperties(draft({ type: 'human-task', data }));

    expect(lost).toEqual([`$.graph.nodes[0].data.${key}`]);
  });

  it.each<[string, string, Block]>([
    [
      'a duração do Esperar',
      'duration',
      {
        type: 'timer',
        data: { label: 'Esperar', timerMode: 'duration', duration: 'logo' },
      },
    ],
    [
      'o modo do Esperar',
      'timerMode',
      {
        type: 'timer',
        data: { label: 'Esperar', timerMode: 'quando der', duration: DURATION },
      },
    ],
    [
      'o prazo da borda',
      'timeout',
      {
        type: 'exception',
        data: { label: 'Prazo', exceptionTrigger: 'timeout', timeout: 'logo' },
      },
    ],
    [
      'o gatilho da borda',
      'exceptionTrigger',
      { type: 'exception', data: { label: 'Erro', exceptionTrigger: 'outro' } },
    ],
  ])('acusa %s com valor que o leitor descarta', (_title, key, block) => {
    expect(unknownProperties(draft(block))).toEqual([
      `$.graph.nodes[0].data.${key}`,
    ]);
  });
});
