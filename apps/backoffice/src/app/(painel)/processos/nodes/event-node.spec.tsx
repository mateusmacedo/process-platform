import { render, screen } from '@testing-library/react';
import { ReactFlowProvider } from '@xyflow/react';

import { CanvasActionsProvider } from '../canvas-actions';
import { IssuesProvider } from '../issues-context';
import type { ExceptionLink } from '../model/exceptions';
import { mockReactFlow } from '../react-flow-test-setup';
import { EventNode } from './event-node';
import { ExceptionLinksProvider } from './exception-links-context';

mockReactFlow();

type EventNodeProps = Parameters<typeof EventNode>[0];

interface RenderEventParams {
  readonly type: string;
  readonly data: EventNodeProps['data'];
  /** Ligação da exceção com a etapa dona; sem ela, a exceção está solta. */
  readonly link?: ExceptionLink;
}

function renderEvent({ type, data, link }: RenderEventParams) {
  const props = { id: 'event', type, data } as unknown as EventNodeProps;
  const links = new Map<string, ExceptionLink>();
  if (link) {
    links.set('event', link);
  }
  render(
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

describe('EventNode da exceção', () => {
  it('mostra o nome e o gatilho ao lado do círculo', () => {
    renderEvent({
      type: 'exception',
      data: {
        label: 'Sem resposta',
        exceptionTrigger: 'timeout',
        timeout: { amount: 3, unit: 'days' },
      },
      link: { ownerId: 'approve', ownerName: 'Aprovar a compra', slot: 0 },
    });

    expect(screen.getByText('Sem resposta')).toBeTruthy();
    expect(screen.getByText('Tempo esgotado, após 3 dias')).toBeTruthy();
  });

  it('diz a etapa dona na dica do círculo', () => {
    renderEvent({
      type: 'exception',
      data: { label: 'Sem resposta' },
      link: { ownerId: 'approve', ownerName: 'Aprovar a compra', slot: 0 },
    });

    expect(
      screen.getByTitle('Sem resposta, presa a Aprovar a compra'),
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
