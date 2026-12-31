import { CAlert, CButton } from '@coreui/react';
import { useEffect, useRef, useState } from 'react';

import { HAND_WRITTEN_RULE_MESSAGE } from '@/shared/api/assistance-errors';
import { useExpectationsScope } from '../expectations/expectations-context';

import {
  type AssistedRuleScope,
  useAssistedRuleScope,
} from './assisted-rule-scope';
import { currentRule } from './model/current-rule';
import type { RuleTarget } from './model/rule-target';
import { RulePanel } from './rule-panel';

const COMMANDS = {
  branch: { command: 'Descrever a regra', label: 'Descreva a regra' },
  field: { command: 'Descrever a regra', label: 'Descreva a regra' },
  deadline: { command: 'Descrever o prazo', label: 'Descreva o prazo' },
} as const;

const DECIDE_ALONE =
  'A condição só vale quando a decisão é tomada sozinha, e esta é de uma pessoa.';

interface LimitationProps {
  readonly text: string;
}

function Limitation({ text }: Readonly<LimitationProps>) {
  return (
    <div className="small text-body-secondary mt-1">
      <code className="d-block text-break">{text}</code>
      {HAND_WRITTEN_RULE_MESSAGE}
    </div>
  );
}

interface DisclosureProps {
  readonly scope: AssistedRuleScope;
  readonly target: RuleTarget;
  /** Só numa decisão tomada por uma pessoa. */
  readonly onDecideAlone?: () => void;
}

/** O botão que abre o pedido e, depois de fechado, o recebe de volta com o foco. */
function RuleDisclosure({
  scope,
  target,
  onDecideAlone,
}: Readonly<DisclosureProps>) {
  const [open, setOpen] = useState(false);
  const [applied, setApplied] = useState(false);
  const expectations = useExpectationsScope();
  const button = useRef<HTMLButtonElement>(null);
  const opened = useRef(false);
  const { command, label } = COMMANDS[target.kind];

  useEffect(() => {
    if (!open && opened.current) {
      button.current?.focus();
    }
    opened.current = open;
  }, [open]);

  if (open) {
    return (
      <RulePanel
        scope={scope}
        target={target}
        label={label}
        onClose={() => setOpen(false)}
        onApplied={() => {
          if (target.kind === 'branch') {
            expectations?.memory.begin('assisted', true);
          }
          setApplied(true);
          setOpen(false);
        }}
      />
    );
  }
  return (
    <div className="mt-1">
      <output className="visually-hidden">
        {applied ? 'Proposta aplicada ao rascunho.' : ''}
      </output>
      {applied && onDecideAlone ? (
        <CAlert color="warning" className="py-2 small">
          <p className="mb-2">{DECIDE_ALONE}</p>
          <CButton
            type="button"
            size="sm"
            color="primary"
            onClick={onDecideAlone}
          >
            Marcar "Decidir sozinho"
          </CButton>
        </CAlert>
      ) : null}
      <CButton
        ref={button}
        type="button"
        size="sm"
        color="link"
        className="px-0"
        onClick={() => {
          setApplied(false);
          setOpen(true);
        }}
      >
        {command}
      </CButton>
    </div>
  );
}

export interface AssistedRuleProps {
  readonly target: RuleTarget;
  readonly onDecideAlone?: () => void;
}

/** Descrever em linguagem comum a regra de um ramo, de um campo ou o prazo de um bloco. */
export function AssistedRule({
  target,
  onDecideAlone,
}: Readonly<AssistedRuleProps>) {
  const scope = useAssistedRuleScope();
  if (scope === null) {
    return null;
  }
  const rule = currentRule({
    document: scope.editor.document,
    levelPath: scope.editor.path,
    target,
  });
  if (rule === undefined || rule.kind === 'default-branch') {
    return null;
  }
  if (rule.kind === 'advanced') {
    return <Limitation text={rule.text} />;
  }
  return (
    <RuleDisclosure
      scope={scope}
      target={target}
      onDecideAlone={onDecideAlone}
    />
  );
}
