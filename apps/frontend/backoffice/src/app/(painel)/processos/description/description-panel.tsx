import { CAlert, CButton, CFormTextarea } from '@coreui/react';
import { useId, useLayoutEffect } from 'react';

import type { DraftState } from '../use-draft';
import type { ProcessEditorState } from '../use-process-editor';
import type { CanvasPreview } from './canvas-preview';
import type { DescriptionSession } from './description-session';
import { ProposalPanel } from './proposal-panel';
import {
  type DescriptionFlow,
  useDescriptionFlow,
} from './use-description-flow';

const OBSOLETE = 'O rascunho mudou. A proposta foi descartada.';

interface FlowProps {
  readonly flow: DescriptionFlow;
}

function RequestForm({ flow }: Readonly<FlowProps>) {
  const id = useId();
  return (
    <form
      onSubmit={(event) => {
        event.preventDefault();
        flow.start();
      }}
    >
      <CFormTextarea
        id={id}
        rows={5}
        label="Descrição do processo"
        value={flow.text}
        onChange={(event) => flow.setText(event.target.value)}
      />
      <CButton
        type="submit"
        size="sm"
        color="primary"
        className="mt-2"
        disabled={flow.text.trim() === ''}
      >
        Gerar proposta
      </CButton>
    </form>
  );
}

const STALLED =
  'A resposta está demorando e o acompanhamento parou. O que já chegou continua aqui.';

function Stalled({ flow }: Readonly<FlowProps>) {
  return (
    <CAlert color="warning" className="py-2 small">
      <p className="mb-2">{STALLED}</p>
      <CButton
        type="button"
        size="sm"
        color="primary"
        onClick={() => void flow.suggestion.retry()}
      >
        Tentar de novo
      </CButton>
    </CAlert>
  );
}

function Failure({ flow }: Readonly<FlowProps>) {
  const { phase, errorMessage, failureMessage, phaseLabel } = flow.suggestion;
  const ended = phase === 'failed' || phase === 'expired';
  const message = failureMessage ?? errorMessage ?? (ended ? phaseLabel : '');
  if (message === '') {
    return null;
  }
  return (
    <CAlert color="danger" className="py-2 small">
      {message}
    </CAlert>
  );
}

function Obsolete({ flow }: Readonly<FlowProps>) {
  return (
    <CAlert color="warning" className="py-2 small">
      <p className="mb-2">{OBSOLETE}</p>
      <CButton type="button" size="sm" color="primary" onClick={flow.start}>
        Pedir de novo
      </CButton>
    </CAlert>
  );
}

function FlowBody({ flow }: Readonly<FlowProps>) {
  const { phase } = flow.suggestion;
  if (flow.obsolete) {
    return <Obsolete flow={flow} />;
  }
  const retryable = phase === 'failed' || phase === 'expired';
  return (
    <>
      {flow.suggestion.stalled ? (
        <Stalled flow={flow} />
      ) : (
        <Failure flow={flow} />
      )}
      {phase === 'idle' ? <RequestForm flow={flow} /> : null}
      {retryable ? (
        <CButton type="button" size="sm" color="primary" onClick={flow.ask}>
          Tentar de novo
        </CButton>
      ) : null}
      {phase === 'idle' || retryable ? null : <ProposalPanel flow={flow} />}
    </>
  );
}

export interface DescriptionPanelProps {
  readonly session: DescriptionSession;
  readonly editor: ProcessEditorState;
  readonly draft: DraftState;
  readonly onPreview: (preview: CanvasPreview | null) => void;
}

/** "Descrever processo" ao lado do canvas: o pedido, a proposta que chega aos poucos e o que fazer com ela. */
export function DescriptionPanel({
  session,
  editor,
  draft,
  onPreview,
}: Readonly<DescriptionPanelProps>) {
  const flow = useDescriptionFlow({ session, editor, draft });
  const { canvas } = flow;

  useLayoutEffect(() => {
    onPreview(canvas);
    return () => onPreview(null);
  }, [canvas, onPreview]);

  return (
    <section aria-label="Descrever processo">
      <h2 className="h6">Descrever processo</h2>
      <FlowBody flow={flow} />
      <CButton
        type="button"
        size="sm"
        color="link"
        className="px-0 d-block"
        onClick={flow.discard}
      >
        Continuar à mão
      </CButton>
    </section>
  );
}
