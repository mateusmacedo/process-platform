import { CAlert, CButton } from '@coreui/react';

import type { ProposedRule, RequiredChange } from './model/proposed-rule';
import type { RuleTarget } from './model/rule-target';

const NO_UNDERSTANDING = 'A assistência propôs uma mudança nesta regra.';

const MANUAL_DECISION =
  'Esta decisão é tomada por uma pessoa; a condição só vale com "Decidir sozinho".';

const LOST =
  'O rascunho tem propriedades que o editor perderia ao gravar, por isso não dá para aplicar.';

function requiredText({ before, after }: RequiredChange): string {
  if (before === after) {
    return '';
  }
  return after ? 'Passa a ser obrigatório.' : 'Deixa de ser obrigatório.';
}

interface ComparisonProps {
  readonly rule: ProposedRule;
  readonly kind: RuleTarget['kind'];
}

/** Antes e depois; a expressão fica recolhida, e o prazo, que já é texto comum, à vista. */
function Comparison({ rule, kind }: Readonly<ComparisonProps>) {
  const empty = kind === 'deadline' ? 'sem prazo' : 'sem regra';
  const lines = (
    <dl className="small mb-1">
      <dt>Antes</dt>
      <dd className="mb-1">
        <code>{rule.before || empty}</code>
      </dd>
      <dt>Depois</dt>
      <dd className="mb-0">
        <code>{rule.after || empty}</code>
      </dd>
    </dl>
  );
  if (kind === 'deadline') {
    return lines;
  }
  return (
    <details className="mb-1">
      <summary className="small">Ver expressão</summary>
      {lines}
    </details>
  );
}

interface DetailsProps {
  readonly rule: ProposedRule;
}

function Details({ rule }: Readonly<DetailsProps>) {
  const required =
    rule.required === undefined ? '' : requiredText(rule.required);
  return (
    <>
      {required === '' ? null : <p className="small mb-1">{required}</p>}
      {rule.interpreted === undefined ? null : (
        <p className="small mb-1">
          {`Valor interpretado: ${rule.interpreted.value}`}
          {rule.interpreted.sourceExcerpt ? (
            <span className="text-body-secondary">
              {` (de "${rule.interpreted.sourceExcerpt}")`}
            </span>
          ) : null}
        </p>
      )}
      {rule.warnings.map((warning) => (
        <CAlert key={warning} color="warning" className="py-2 small">
          {warning}
        </CAlert>
      ))}
      {rule.needsAutomaticDecision ? (
        <CAlert color="warning" className="py-2 small">
          {MANUAL_DECISION}
        </CAlert>
      ) : null}
    </>
  );
}

export interface RuleProposalProps {
  readonly rule: ProposedRule;
  readonly kind: RuleTarget['kind'];
  readonly canApply: boolean;
  readonly lost: boolean;
  readonly onApply: () => void;
  readonly onDiscard: () => void;
  /** Só onde a proposta pode ser simulada antes de aplicar. */
  readonly onTest?: () => void;
}

export function RuleProposal({
  rule,
  kind,
  canApply,
  lost,
  onApply,
  onDiscard,
  onTest,
}: Readonly<RuleProposalProps>) {
  return (
    <section aria-label="Proposta">
      <p className="small mb-1">{rule.understanding || NO_UNDERSTANDING}</p>
      <Comparison rule={rule} kind={kind} />
      <Details rule={rule} />
      {lost ? (
        <CAlert color="warning" className="py-2 small">
          {LOST}
        </CAlert>
      ) : null}
      <div className="d-flex flex-wrap gap-2 mt-2">
        <CButton
          type="button"
          size="sm"
          color="primary"
          disabled={!canApply}
          onClick={onApply}
        >
          Aplicar
        </CButton>
        {onTest ? (
          <CButton
            type="button"
            size="sm"
            color="primary"
            variant="outline"
            onClick={onTest}
          >
            Testar antes de aplicar
          </CButton>
        ) : null}
        <CButton
          type="button"
          size="sm"
          color="secondary"
          variant="outline"
          onClick={onDiscard}
        >
          Descartar
        </CButton>
      </div>
    </section>
  );
}
