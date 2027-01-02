import { CButton, CFormTextarea } from '@coreui/react';
import { useEffect, useId, useLayoutEffect, useRef } from 'react';

import type { DraftState } from '../use-draft';
import type { ProcessEditorState } from '../use-process-editor';
import type { CanvasPreview } from './canvas-preview';
import type { DescriptionSession } from './description-session';
import {
  AppliedNotice,
  FailureNotice,
  ObsoleteNotice,
  StalledNotice,
} from './flow-notices';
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
  const field = useRef<HTMLTextAreaElement>(null);
  const { instructing } = flow;

  useEffect(() => {
    if (instructing) {
      field.current?.focus();
    }
  }, [instructing]);

  return (
    <form
      onSubmit={(event) => {
        event.preventDefault();
        flow.start();
      }}
    >
      <CFormTextarea
        ref={field}
        id={id}
        rows={5}
        label={flow.words.field}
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
  const failed = phase === 'failed' || phase === 'expired';
  const writing = phase === 'idle' || (failed && flow.instructing);
  const retryable = failed && !flow.instructing;
  return (
    <>
      {flow.suggestion.stalled ? (
        <StalledNotice onRetry={() => void flow.suggestion.retry()} />
      ) : (
        <FailureNotice message={failureTextOf(flow.suggestion)} />
      )}
      {flow.applied ? <AppliedNotice /> : null}
      {writing ? <RequestForm flow={flow} /> : null}
      {retryable ? (
        <CButton type="button" size="sm" color="primary" onClick={flow.ask}>
          Tentar de novo
        </CButton>
      ) : null}
      {writing || retryable ? null : <ProposalPanel flow={flow} />}
    </>
  );
}

export interface DescriptionPanelProps {
  readonly session: DescriptionSession;
  readonly editor: ProcessEditorState;
  readonly draft: DraftState;
  readonly onPreview: (preview: CanvasPreview | null) => void;
}

/** A descrição ou a instrução ao lado do canvas: o pedido, a proposta que chega aos poucos e o que fazer com ela. */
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
    <section aria-label={flow.words.title}>
      <h2 className="h6">{flow.words.title}</h2>
      <FlowBody flow={flow} />
      <CButton
        type="button"
        size="sm"
        color="link"
        className="px-0 d-block"
        onClick={flow.leave}
      >
        {flow.words.leave}
      </CButton>
    </section>
  );
}
