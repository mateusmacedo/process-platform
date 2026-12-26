import { CFormInput } from '@coreui/react';
import { useId, useState } from 'react';

import type { AnchoredEnd } from '../model/anchored-edges';
import {
  type AnchorSide,
  type EdgeAnchor,
  type EdgeAnchors,
  type EdgeEnd,
  SIDE_MIDDLE,
} from '../model/edge-anchors';
import { Choice, type ChoiceOption } from './field-controls';

interface EndText {
  readonly side: string;
  readonly position: string;
}

const END_TEXT: Readonly<Record<EdgeEnd, EndText>> = {
  source: { side: 'Lado da saída', position: 'Posição da saída (%)' },
  target: { side: 'Lado da chegada', position: 'Posição da chegada (%)' },
};

/** O lado escolhido, ou `handle` para a ponta ficar no ponto de ligação do bloco. */
type SideChoice = AnchorSide | 'handle';

const SIDES: readonly ChoiceOption<SideChoice>[] = [
  { value: 'top', label: 'Em cima' },
  { value: 'right', label: 'À direita' },
  { value: 'bottom', label: 'Embaixo' },
  { value: 'left', label: 'À esquerda' },
];

const ACROSS_HELP = '0 é a ponta esquerda do lado, e 100, a direita.';
const DOWN_HELP = '0 é o alto do lado, e 100, a base.';

const POSITION_HELP: Readonly<Record<AnchorSide, string>> = {
  top: ACROSS_HELP,
  right: DOWN_HELP,
  bottom: ACROSS_HELP,
  left: DOWN_HELP,
};

const FULL_SIDE = 100;
const POSITION_PROBLEM = `Use um número inteiro de 0 a ${FULL_SIDE}.`;

/** A posição de 0 a 1 que a porcentagem digitada quer dizer; `null` quando ela não é um inteiro de 0 a 100. */
function parsePosition(text: string): number | null {
  if (!/^\d+$/.test(text)) {
    return null;
  }
  const percent = Number(text);
  return percent <= FULL_SIDE ? percent / FULL_SIDE : null;
}

interface PositionFieldProps {
  readonly label: string;
  readonly anchor: EdgeAnchor;
  readonly onChange: (at: number) => void;
}

/** A posição ao longo do lado. O que a pessoa digita fica no campo até virar uma posição válida; só então vale. */
function PositionField({
  label,
  anchor,
  onChange,
}: Readonly<PositionFieldProps>) {
  const id = useId();
  const [draft, setDraft] = useState<string | null>(null);
  const invalid = draft !== null;
  return (
    <CFormInput
      id={id}
      type="number"
      inputMode="numeric"
      label={label}
      className="mb-3"
      min={0}
      max={FULL_SIDE}
      step={1}
      text={POSITION_HELP[anchor.side]}
      invalid={invalid}
      feedbackInvalid={invalid ? POSITION_PROBLEM : undefined}
      value={draft ?? String(Math.round(anchor.at * FULL_SIDE))}
      onChange={(event) => {
        const at = parsePosition(event.target.value);
        if (at === null) {
          setDraft(event.target.value);
          return;
        }
        setDraft(null);
        onChange(at);
      }}
      onBlur={() => setDraft(null)}
    />
  );
}

interface ChosenAnchorParams {
  readonly side: SideChoice;
  readonly anchor: EdgeAnchor | undefined;
}

/** A âncora do lado escolhido, na posição que a ponta já tinha ou no meio dele. */
function chosenAnchor({
  side,
  anchor,
}: ChosenAnchorParams): EdgeAnchor | undefined {
  if (side === 'handle') {
    return undefined;
  }
  return { side, at: anchor?.at ?? SIDE_MIDDLE };
}

export interface EdgeAnchorChange extends AnchoredEnd {
  /** Escolha feita num menu: um passo do desfazer só dela, sem se juntar à anterior. */
  readonly discrete?: boolean;
}

export interface UpdateEdgeAnchorChange extends EdgeAnchorChange {
  readonly edgeId: string;
}

/** O que os campos pedem ao editor: prender uma ponta ou devolvê-la ao ponto de ligação. */
export interface AnchorCommands {
  readonly updateEdgeAnchor: (change: UpdateEdgeAnchorChange) => void;
}

interface EdgeEndFieldsProps {
  readonly unanchored: string;
  readonly end: EdgeEnd;
  readonly anchor: EdgeAnchor | undefined;
  readonly onChange: (change: EdgeAnchorChange) => void;
}

function EdgeEndFields({
  unanchored,
  end,
  anchor,
  onChange,
}: Readonly<EdgeEndFieldsProps>) {
  const text = END_TEXT[end];
  return (
    <>
      <Choice
        label={text.side}
        value={anchor?.side ?? 'handle'}
        options={[{ value: 'handle', label: unanchored }, ...SIDES]}
        onChange={(side) =>
          onChange({
            end,
            anchor: chosenAnchor({ side, anchor }),
            discrete: true,
          })
        }
      />
      {anchor ? (
        <PositionField
          label={text.position}
          anchor={anchor}
          onChange={(at) => onChange({ end, anchor: { ...anchor, at } })}
        />
      ) : null}
    </>
  );
}

export interface EdgeAnchorFieldsProps {
  /** Onde a ponta fica enquanto ninguém escolhe um lado. */
  readonly unanchored: string;
  readonly anchors: EdgeAnchors | undefined;
  readonly onChange: (change: EdgeAnchorChange) => void;
}

/**
 * Onde cada ponta da conexão toca o bloco: o lado e a posição nele. É o caminho de quem não arrasta a ponta pelo canvas.
 */
export function EdgeAnchorFields({
  unanchored,
  anchors,
  onChange,
}: Readonly<EdgeAnchorFieldsProps>) {
  return (
    <fieldset className="mb-3">
      <legend className="fs-6 fw-semibold">Lugar nas bordas</legend>
      <EdgeEndFields
        unanchored={unanchored}
        end="source"
        anchor={anchors?.source}
        onChange={onChange}
      />
      <EdgeEndFields
        unanchored={unanchored}
        end="target"
        anchor={anchors?.target}
        onChange={onChange}
      />
    </fieldset>
  );
}
