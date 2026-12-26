import { CFormSelect } from '@coreui/react';
import { useId } from 'react';

import {
  BINDING_TRIGGER_KINDS,
  type BindingTriggerKind,
} from '@/shared/api/binding-trigger-contract';
import {
  eventStarts,
  type ProcessStart,
} from '@/shared/process/process-starts';
import { knownOption } from '@/shared/process/stored-values';

import type { BindingDraft } from './binding-draft';
import { startsText } from './binding-text';
import {
  chosenStart,
  startChoices,
  triggerOf,
  triggerProblem,
} from './binding-trigger-choice';

const TRIGGER_TEXT: Readonly<Record<BindingTriggerKind, string>> = {
  column: 'O cartão que uma pessoa põe na coluna',
  event: 'Um evento: tempo, sinal ou mensagem',
};

const NO_START = '';

function triggerKindOf(value: string): BindingTriggerKind {
  return knownOption({ value, options: BINDING_TRIGGER_KINDS }) ?? 'column';
}

function eventsText(starts: readonly ProcessStart[]): string {
  const facts = eventStarts(starts).flatMap(({ name, events }) =>
    events.map((event) => ({ ...event, name })),
  );
  return startsText(facts);
}

export interface BindingStartFieldsProps {
  readonly draft: BindingDraft;
  /** Os Inícios da versão escolhida. */
  readonly starts: readonly ProcessStart[];
  /** Por que o serviço recusou o Início escolhido. */
  readonly refusal?: string;
  readonly onChange: (draft: BindingDraft) => void;
}

/** O que começa o processo, o cartão na coluna ou um evento, e por qual Início quando a versão tem mais de um. */
export function BindingStartFields({
  draft,
  starts,
  refusal,
  onChange,
}: Readonly<BindingStartFieldsProps>) {
  const id = useId();
  const choice = { draft, starts };
  const trigger = triggerOf(choice);
  const problem = triggerProblem(choice);
  const choices = startChoices(choice);
  return (
    <>
      <CFormSelect
        id={`${id}-kind`}
        size="sm"
        label="O que começa o processo"
        value={trigger}
        invalid={problem !== undefined}
        feedbackInvalid={problem}
        onChange={(event) =>
          onChange({ ...draft, trigger: triggerKindOf(event.target.value) })
        }
      >
        {BINDING_TRIGGER_KINDS.map((kind) => (
          <option key={kind} value={kind}>
            {TRIGGER_TEXT[kind]}
          </option>
        ))}
      </CFormSelect>
      {trigger === 'event' && problem === undefined ? (
        <p className="small text-body-secondary mb-0">
          Começa sozinho por: {eventsText(starts)}. Cada vez cria um cartão do
          tipo padrão. Só a versão escolhida recebe os eventos: depois de
          publicar outra, altere o vínculo.
        </p>
      ) : null}
      {choices.length > 0 ? (
        <CFormSelect
          id={`${id}-start`}
          size="sm"
          label="Por qual Início começa"
          value={chosenStart(choice)?.nodeId ?? NO_START}
          onChange={(event) =>
            onChange({ ...draft, startNodeId: event.target.value })
          }
        >
          <option value={NO_START}>Escolha o Início</option>
          {choices.map(({ nodeId, name }) => (
            <option key={nodeId} value={nodeId}>
              {name}
            </option>
          ))}
        </CFormSelect>
      ) : null}
      {refusal === undefined ? null : (
        <p role="alert" className="small text-danger mb-0">
          {refusal}
        </p>
      )}
    </>
  );
}
