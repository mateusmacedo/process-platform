import { CButton, CFormTextarea } from '@coreui/react';
import { useId, useLayoutEffect } from 'react';

import type { DraftState } from '../use-draft';
import type { ProcessEditorState } from '../use-process-editor';
import type { CanvasPreview } from './canvas-preview';
import type { DescriptionSession } from './description-session';
import { FailureNotice, ObsoleteNotice, StalledNotice } from './flow-notices';
import { ProposalPanel } from './proposal-panel';
import { failureTextOf } from './suggestion-state';
import {
  type DescriptionFlow,
  useDescriptionFlow,
} from './use-description-flow';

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

function FlowBody({ flow }: Readonly<FlowProps>) {
  const { phase } = flow.suggestion;
  if (flow.obsolete) {
    return <ObsoleteNotice onAsk={flow.start} />;
  }
  const retryable = phase === 'failed' || phase === 'expired';
  return (
    <>
      {flow.suggestion.stalled ? (
        <StalledNotice onRetry={() => void flow.suggestion.retry()} />
      ) : (
        <FailureNotice message={failureTextOf(flow.suggestion)} />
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
