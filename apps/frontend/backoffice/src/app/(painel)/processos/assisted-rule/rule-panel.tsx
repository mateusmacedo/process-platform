import { CButton, CFormTextarea } from '@coreui/react';
import { useEffect, useId } from 'react';

import {
  FailureNotice,
  ObsoleteNotice,
  StalledNotice,
} from '../description/flow-notices';
import { GenerationControls } from '../description/generation-controls';
import { QuestionCard } from '../description/question-card';
import { failureTextOf } from '../description/suggestion-state';
import type { AssistedRuleScope } from './assisted-rule-scope';
import type { RuleTarget } from './model/rule-target';
import { TestableProposal } from './testable-proposal';
import { UnknownDataNotice } from './unknown-data-notice';
import { type RuleFlow, useRuleFlow } from './use-rule-flow';

const NOTHING_CHANGES = 'A resposta não muda esta regra.';

interface FlowProps {
  readonly flow: RuleFlow;
}

interface RequestFormProps extends FlowProps {
  readonly label: string;
  readonly onClose: () => void;
}

function RequestForm({ flow, label, onClose }: Readonly<RequestFormProps>) {
  const id = useId();
  useEffect(() => {
    document.getElementById(id)?.focus();
  }, [id]);
  return (
    <form
      onSubmit={(event) => {
        event.preventDefault();
        flow.start();
      }}
    >
      <CFormTextarea
        id={id}
        rows={3}
        label={label}
        value={flow.text}
        onChange={(event) => flow.setText(event.target.value)}
      />
      <div className="d-flex flex-wrap gap-2 mt-2">
        <CButton
          type="submit"
          size="sm"
          color="primary"
          disabled={flow.text.trim() === ''}
        >
          Pedir
        </CButton>
        <CButton type="button" size="sm" color="link" onClick={onClose}>
          Fechar
        </CButton>
      </div>
    </form>
  );
}

interface TroubleProps extends FlowProps {
  readonly scope: AssistedRuleScope;
  readonly target: RuleTarget;
}

function Trouble({ flow, scope, target }: Readonly<TroubleProps>) {
  const { suggestion } = flow;
  if (suggestion.stalled) {
    return <StalledNotice onRetry={() => void suggestion.retry()} />;
  }
  if (flow.failure === 'unknown_data') {
    return (
      <UnknownDataNotice
        scope={scope}
        nodeId={target.nodeId}
        text={flow.text}
        unknownData={flow.unknownData}
      />
    );
  }
  return (
    <>
      <FailureNotice message={failureTextOf(flow.suggestion)} />
      {flow.problem ? <FailureNotice message={flow.problem} /> : null}
    </>
  );
}

function Progress({ flow }: Readonly<FlowProps>) {
  const { suggestion } = flow;
  const understanding = suggestion.parts.filter(
    (part) => part.kind === 'understanding',
  );
  return (
    <>
      {flow.working ? (
        <GenerationControls
          stage={suggestion.phaseLabel}
          paused={suggestion.paused}
          stopping={flow.stopping}
          heldCount={suggestion.heldCount}
          onPause={suggestion.pause}
          onResume={suggestion.unpause}
          onStop={flow.stop}
          onCancel={flow.cancel}
        />
      ) : null}
      {suggestion.testAnswer ? (
        <p className="small text-body-secondary mb-1">Resposta de teste</p>
      ) : null}
      {suggestion.partial ? (
        <p className="small mb-1">Parado: a proposta está incompleta.</p>
      ) : null}
      {flow.hasProposal
        ? null
        : understanding.map((part) => (
            <p key={part.seq} className="small mb-1">
              {part.understanding}
            </p>
          ))}
    </>
  );
}

interface AnswerProps extends FlowProps {
  readonly scope: AssistedRuleScope;
  readonly target: RuleTarget;
}

function Answer({ flow, scope, target }: Readonly<AnswerProps>) {
  const { rule, rounds } = flow;
  const { question } = rounds;
  if (question) {
    return (
      <QuestionCard
        key={`${rounds.number}:${question.question}`}
        question={question}
        number={rounds.number}
        total={rounds.count}
        onAnswer={rounds.answer}
      />
    );
  }
  if (flow.hasProposal && rule) {
    return (
      <TestableProposal
        rule={rule}
        target={target}
        document={scope.editor.document}
        examples={flow.examples}
        canApply={flow.canApply}
        lost={flow.lost}
        onApply={() => void flow.apply()}
        onDiscard={flow.discard}
      />
    );
  }
  if (flow.suggestion.phase !== 'ready') {
    return null;
  }
  return (
    <>
      <p className="small mb-1">{NOTHING_CHANGES}</p>
      <CButton type="button" size="sm" color="link" onClick={flow.discard}>
        Fechar
      </CButton>
    </>
  );
}

export interface RulePanelProps {
  readonly scope: AssistedRuleScope;
  readonly target: RuleTarget;
  /** O nome da caixa de texto. */
  readonly label: string;
  readonly onClose: () => void;
  readonly onApplied: () => void;
}

/** O pedido aberto sobre um elemento: a caixa, a geração, as perguntas e a proposta. */
export function RulePanel({
  scope,
  target,
  label,
  onClose,
  onApplied,
}: Readonly<RulePanelProps>) {
  const flow = useRuleFlow({ scope, target, onDiscard: onClose, onApplied });
  const { phase, announcement } = flow.suggestion;
  if (flow.obsolete) {
    return (
      <>
        <ObsoleteNotice onAsk={flow.start} />
        <CButton type="button" size="sm" color="link" onClick={onClose}>
          Fechar
        </CButton>
      </>
    );
  }
  const retryable = phase === 'failed' || phase === 'expired';
  return (
    <section aria-label={label} className="mb-2">
      <output className="visually-hidden" aria-live="polite">
        <span key={announcement.turn}>{announcement.text}</span>
      </output>
      <Trouble flow={flow} scope={scope} target={target} />
      {phase === 'idle' ? (
        <RequestForm flow={flow} label={label} onClose={onClose} />
      ) : null}
      {retryable ? (
        <div className="d-flex flex-wrap gap-2">
          <CButton
            type="button"
            size="sm"
            color="primary"
            onClick={flow.askAgain}
          >
            Tentar de novo
          </CButton>
          <CButton type="button" size="sm" color="link" onClick={flow.discard}>
            Fechar
          </CButton>
        </div>
      ) : null}
      {phase === 'idle' || retryable ? null : (
        <>
          <Progress flow={flow} />
          <Answer flow={flow} scope={scope} target={target} />
        </>
      )}
    </section>
  );
}
