import { EVENT_DECLARATIONS } from '../model/declarations-test-kit';
import { block } from '../model/test-graph';
import { nodeDetail } from './node-details';

afterEach(() => {
  vi.restoreAllMocks();
});

describe('nodeDetail', () => {
  it('mostra o campo principal de cada tipo', () => {
    expect(
      nodeDetail({
        type: 'human-task',
        data: { label: 'A', role: 'Jurídico' },
      }),
    ).toBe('Papel: Jurídico');
    expect(
      nodeDetail({
        type: 'approval',
        data: { label: 'A', role: 'Diretoria' },
      }),
    ).toBe('Aprovador: Diretoria');
    expect(
      nodeDetail({
        type: 'script-task',
        data: {
          label: 'A',
          description: 'Soma os itens',
          fields: [
            { id: 'f-1', label: 'Total', type: 'number', required: false },
            { id: 'f-2', label: '', type: 'text', required: false },
          ],
        },
      }),
    ).toBe('Calcula: Total, Campo 2');
    expect(
      nodeDetail({
        type: 'script-task',
        data: { label: 'A', description: 'Soma os itens' },
      }),
    ).toBe('Soma os itens');
    expect(
      nodeDetail({
        type: 'wait-event',
        data: { label: 'A', deadline: { amount: 48, unit: 'hours' } },
      }),
    ).toBe('Prazo: 48 horas');
    expect(
      nodeDetail({
        type: 'timer',
        data: { label: 'A', timerMode: 'until', until: '2026-12-01T09:00' },
      }),
    ).toBe('Até 01/12/2026 às 09:00');
    expect(
      nodeDetail({ type: 'end', data: { label: 'Fim', outcome: 'rejected' } }),
    ).toBe('Recusado');
    expect(
      nodeDetail({ type: 'task', data: { label: 'A', description: 'Texto' } }),
    ).toBe('Texto');
  });

  it('mostra a data do temporizador no fuso do navegador, mesmo gravada com outro deslocamento', () => {
    vi.spyOn(Date.prototype, 'getTimezoneOffset').mockReturnValue(180);

    expect(
      nodeDetail({
        type: 'timer',
        data: {
          label: 'A',
          timerMode: 'until',
          until: '2026-12-01T12:00+00:00',
        },
      }),
    ).toBe('Até 01/12/2026 às 09:00');
  });

  it('fica vazio quando o campo não foi preenchido', () => {
    expect(nodeDetail({ type: 'automated-task', data: { label: 'A' } })).toBe(
      '',
    );
    expect(nodeDetail({ type: 'timer', data: { label: 'A' } })).toBe('');
    expect(nodeDetail({ type: 'approval', data: { label: 'A' } })).toBe('');
  });
});

describe('nodeDetail: mensagem', () => {
  const data = { label: 'Pedido', messageRef: 'm-pedido' };
  const declarations = EVENT_DECLARATIONS;

  it.each([
    ['send-message', 'Envia: pedido.recebido'],
    ['receive-task', 'Espera: pedido.recebido'],
  ])('diz a mensagem da tarefa %s', (type, text) => {
    expect(nodeDetail({ type, data, declarations })).toBe(text);
  });

  it('não inventa o nome sem as definições do processo nem sem a escolha', () => {
    expect(nodeDetail({ type: 'receive-task', data })).toBe('');
    expect(
      nodeDetail({ type: 'send-message', data: { label: 'A' }, declarations }),
    ).toBe('');
  });
});

describe('nodeDetail: escalação e sinal', () => {
  const eventDefinitions = [{ id: 'd', type: 'signal' as const }];

  it('resume o que o bloco lança e o que a espera recebe', () => {
    const thrown = block({
      id: 't',
      type: 'throw-event',
      data: { label: 'Avisar', eventDefinitions },
    });
    const waiting = block({
      id: 'w',
      type: 'wait-event',
      data: { label: 'Esperar', eventDefinitions },
    });

    expect(nodeDetail(thrown)).toContain('qualquer sinal');
    expect(nodeDetail(waiting)).toContain('Recebe: ');
  });
});
