import { render, screen } from '@testing-library/react';
import { ReactFlowProvider } from '@xyflow/react';

import { CanvasActionsProvider } from '../canvas-actions';
import { IssuesProvider } from '../issues-context';
import type { ExceptionLink } from '../model/exceptions';
import { mockReactFlow } from '../react-flow-test-setup';
import { EventNode } from './event-node';
import { ExceptionLinksProvider } from './exception-links-context';
import { nodeTypes } from './node-types';
import { symbolClasses } from './symbol-test-kit';

mockReactFlow();

type EventNodeProps = Parameters<typeof EventNode>[0];

interface RenderEventParams {
  readonly type: string;
  readonly data: EventNodeProps['data'];
  /** Ligação da exceção com a etapa dona; sem ela, a exceção está solta. */
  readonly link?: ExceptionLink;
  /** O lado da atividade em que o evento de borda está. */
  readonly side?: string;
}

function renderEvent({ type, data, link, side }: RenderEventParams) {
  const props = {
    id: 'event',
    type,
    data,
    sourcePosition: side,
  } as unknown as EventNodeProps;
  const links = new Map<string, ExceptionLink>();
  if (link) {
    links.set('event', link);
  }
  return render(
    <ReactFlowProvider>
      <CanvasActionsProvider
        value={{
          openSubprocess: vi.fn(),
          requestInsertOnEdge: vi.fn(),
          explainConnection: () => null,
        }}
      >
        <IssuesProvider value={new Map()}>
          <ExceptionLinksProvider value={links}>
            <EventNode {...props} />
          </ExceptionLinksProvider>
        </IssuesProvider>
      </CanvasActionsProvider>
    </ReactFlowProvider>,
  );
}

describe('EventNode da borda', () => {
  it('mostra o nome e o gatilho ao lado do círculo', () => {
    renderEvent({
      type: 'exception',
      data: {
        label: 'Sem resposta',
        eventDefinitions: [{ id: 'd', type: 'timer', timeDuration: 'P3D' }],
      },
      link: { ownerId: 'approve', ownerName: 'Aprovar a compra', slot: 0 },
    });

    expect(screen.getByText('Sem resposta')).toBeTruthy();
    expect(screen.getByText('Tempo: após 3 dias')).toBeTruthy();
  });

  it('diz a etapa dona na dica do círculo', () => {
    renderEvent({
      type: 'exception',
      data: { label: 'Sem resposta' },
      link: { ownerId: 'approve', ownerName: 'Aprovar a compra', slot: 0 },
    });

    expect(
      screen.getByTitle('Sem resposta, preso a Aprovar a compra'),
    ).toBeTruthy();
  });

  it.each([
    [undefined, 'bottom'],
    ['top', 'top'],
    ['right', 'right'],
    ['left', 'left'],
  ])('sai para fora da atividade no lado %s', (side, expected) => {
    const { container } = renderEvent({
      type: 'exception',
      data: { label: 'Falha' },
      side,
    });

    expect(
      container.querySelector('.react-flow__handle.source')?.classList,
    ).toContain(`react-flow__handle-${expected}`);
    expect(
      container.querySelector(`.process-exception--${expected}`),
    ).toBeTruthy();
  });

  it('desce o rótulo conforme o lugar da exceção na fila da etapa', () => {
    renderEvent({
      type: 'exception',
      data: { label: 'Falha' },
      link: { ownerId: 'approve', ownerName: 'Aprovar a compra', slot: 2 },
    });

    const caption = screen.getByText('Falha').parentElement;

    expect(caption?.style.getPropertyValue('--exception-slot')).toBe('2');
  });

  it('mostra a exceção solta só com o nome dela na dica e o rótulo na primeira posição', () => {
    renderEvent({ type: 'exception', data: { label: 'Solta' } });

    const circle = screen.getByTitle('Solta');
    const caption = screen.getByText('Solta').parentElement;

    expect(circle).toBeTruthy();
    expect(caption?.style.getPropertyValue('--exception-slot')).toBe('0');
    expect(screen.getByText('Erro técnico')).toBeTruthy();
  });
});

describe('EventNode do início e do fim', () => {
  it('mostra o tipo e o nome quando o evento tem nome próprio', () => {
    renderEvent({ type: 'start', data: { label: 'Pedido recebido' } });

    expect(screen.getByText('Início')).toBeTruthy();
    expect(screen.getByText('Pedido recebido')).toBeTruthy();
  });

  it('não repete o tipo quando o nome do evento é o próprio tipo', () => {
    renderEvent({ type: 'end', data: { label: 'Fim' } });

    expect(screen.getAllByText('Fim')).toHaveLength(1);
  });
});

describe('EventNode com o símbolo da notação', () => {
  it.each([
    ['manual', 'none'],
    ['message', 'message'],
    ['schedule', 'timer'],
  ] as const)(
    'desenha o Início de gatilho %s com o marcador %s',
    (trigger, marker) => {
      const { container } = renderEvent({
        type: 'start',
        data: { label: 'Início', trigger },
      });

      expect(symbolClasses(container)).toEqual([
        'process-symbol',
        'process-symbol--start-event',
        `process-symbol--marker-${marker}`,
      ]);
    },
  );

  it('desenha o Fim como evento de fim, sem marcador', () => {
    const { container } = renderEvent({ type: 'end', data: { label: 'Fim' } });

    expect(symbolClasses(container)).toEqual([
      'process-symbol',
      'process-symbol--end-event',
      'process-symbol--marker-none',
    ]);
  });

  it.each(['error', 'escalation', 'signal', 'message', 'timer'] as const)(
    'desenha o gatilho %s da borda com o marcador dele',
    (marker) => {
      const { container } = renderEvent({
        type: 'exception',
        data: {
          label: 'Falha',
          eventDefinitions: [{ id: 'd', type: marker }],
        },
      });

      expect(symbolClasses(container)).toEqual([
        'process-symbol',
        'process-symbol--boundary-event',
        `process-symbol--marker-${marker}`,
      ]);
      expect(
        container.querySelector('.process-exception--interrupting'),
      ).toBeTruthy();
    },
  );

  it('traceja o círculo e o símbolo da exceção que não interrompe', () => {
    const { container } = renderEvent({
      type: 'exception',
      data: { label: 'Lembrete', interrupting: false },
    });

    expect(symbolClasses(container)).toContain(
      'process-symbol--non-interrupting',
    );
    expect(
      container.querySelector('.process-exception--non-interrupting'),
    ).toBeTruthy();
  });
});

describe('EventNode dos eventos intermediários', () => {
  it.each(['wait-event', 'timer'] as const)(
    'é o nó usado no canvas para %s',
    (kind) => {
      expect(nodeTypes[kind]).toBe(EventNode);
    },
  );

  it('desenha o Aguardar evento com o prazo e as duas saídas com nome', () => {
    const { container } = renderEvent({
      type: 'wait-event',
      data: {
        label: 'Aguardar o pagamento',
        deadline: { amount: 48, unit: 'hours' },
      },
    });

    expect(symbolClasses(container)).toEqual([
      'process-symbol',
      'process-symbol--intermediate-event',
      'process-symbol--marker-message',
    ]);
    expect(screen.getByText('Aguardar evento')).toBeTruthy();
    expect(screen.getByText('Prazo: 48 horas')).toBeTruthy();
    expect(
      screen.getByLabelText('Saída Evento recebido de Aguardar o pagamento'),
    ).toBeTruthy();
    expect(
      screen.getByLabelText('Saída Prazo expirado de Aguardar o pagamento'),
    ).toBeTruthy();
  });

  it('desenha o Temporizador com a duração e a saída única', () => {
    const { container } = renderEvent({
      type: 'timer',
      data: {
        label: 'Esperar a compensação',
        eventDefinitions: [{ id: 'd', type: 'timer', timeDuration: 'P2D' }],
      },
    });

    expect(symbolClasses(container)).toEqual([
      'process-symbol',
      'process-symbol--intermediate-event',
      'process-symbol--marker-timer',
    ]);
    expect(screen.getByText('Espera 2 dias')).toBeTruthy();
    expect(
      screen.getByLabelText('Saída de Esperar a compensação'),
    ).toBeTruthy();
  });
});
