import { CButton, CFormSelect } from '@coreui/react';
import { useId } from 'react';

import type { FlowEndMember } from '../model/collaboration';
import {
  END_TEXTS,
  type EndChoices,
  endChoices,
  type MessageFlowSides,
  type RefusedElement,
} from '../model/message-flow-rules';
import type { ElementsReading } from './use-flow-elements';

const NO_CHOICES: EndChoices = { accepted: [], refused: [] };

/** O valor do seletor quando o fluxo para na borda do participante. */
const BORDER = '';

interface RefusedListProps {
  readonly member: FlowEndMember;
  readonly refused: readonly RefusedElement[];
}

/** Por que os outros blocos do processo não aparecem entre os elementos da ponta. */
function RefusedList({ member, refused }: Readonly<RefusedListProps>) {
  if (refused.length === 0) {
    return null;
  }
  const blocks =
    refused.length === 1
      ? '1 bloco não pode'
      : `${refused.length} blocos não podem`;
  return (
    <details className="small mb-2">
      <summary>{`${blocks} ser ${END_TEXTS[member]}`}</summary>
      <ul className="mb-0">
        {refused.map((element) => (
          <li key={element.ref}>{`${element.name}: ${element.reason}.`}</li>
        ))}
      </ul>
    </details>
  );
}

interface ElementsNoteProps {
  readonly reading: ElementsReading;
}

/** Por que a ponta não oferece elementos: o participante sem processo, a leitura em curso ou a falha dela. */
function ElementsNote({ reading }: Readonly<ElementsNoteProps>) {
  if (reading.kind === 'none') {
    return (
      <p className="form-text mt-0 mb-2">
        Este participante não tem processo: o fluxo para na borda dele.
      </p>
    );
  }
  if (reading.kind === 'loading') {
    return (
      <output className="d-block form-text mt-0 mb-2">
        Lendo os elementos do processo…
      </output>
    );
  }
  if (reading.kind === 'failed') {
    return (
      <div role="alert" className="small text-danger mb-2">
        {`Não foi possível ler os elementos do processo. ${reading.message} `}
        <CButton
          color="link"
          size="sm"
          className="p-0 align-baseline"
          onClick={reading.retry}
        >
          Tentar de novo
        </CButton>
      </div>
    );
  }
  return null;
}

interface StrayElementParams {
  readonly elementRef: string;
  readonly reading: ElementsReading;
  readonly choices: EndChoices;
}

/** O texto do elemento gravado que a lista não oferece: ainda não lido, do lado errado ou que não existe. */
function strayElementText({
  elementRef,
  reading,
  choices,
}: StrayElementParams): string {
  if (reading.kind === 'loading' || reading.kind === 'failed') {
    return 'Elemento escolhido';
  }
  const refused = choices.refused.find(({ ref }) => ref === elementRef);
  return refused === undefined
    ? 'Elemento que não existe'
    : `${refused.name}, que não vale aqui`;
}

export interface FlowElementSelectProps {
  readonly member: FlowEndMember;
  readonly reading: ElementsReading;
  readonly sides: MessageFlowSides;
  /** O endereço do elemento da ponta; ausente na borda do participante. */
  readonly elementRef: string | undefined;
  readonly invalid: boolean;
  readonly readOnly: boolean;
  readonly onChange: (elementRef: string | undefined) => void;
}

/** Onde o fluxo toca o participante: a borda ou um elemento do processo dele que esse lado do fluxo aceita. */
export function FlowElementSelect({
  member,
  reading,
  sides,
  elementRef = BORDER,
  invalid,
  readOnly,
  onChange,
}: Readonly<FlowElementSelectProps>) {
  const id = useId();
  const choices =
    reading.kind === 'ready'
      ? endChoices({ elements: reading.elements, sides, member })
      : NO_CHOICES;
  const offered = new Set([BORDER, ...choices.accepted.map(({ ref }) => ref)]);
  return (
    <>
      <CFormSelect
        id={id}
        label="Elemento"
        size="sm"
        className="mb-2"
        disabled={readOnly}
        invalid={invalid}
        aria-invalid={invalid || undefined}
        value={elementRef}
        onChange={(event) => onChange(event.target.value || undefined)}
      >
        <option value={BORDER}>Na borda do participante</option>
        {choices.accepted.map((element) => (
          <option key={element.ref} value={element.ref}>
            {element.name}
          </option>
        ))}
        {offered.has(elementRef) ? null : (
          <option value={elementRef}>
            {strayElementText({ elementRef, reading, choices })}
          </option>
        )}
      </CFormSelect>
      <ElementsNote reading={reading} />
      <RefusedList member={member} refused={choices.refused} />
    </>
  );
}
