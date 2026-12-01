import { cilArrowLeft, cilArrowRight, cilPlus } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton, CFormInput } from '@coreui/react';
import { useId, useState } from 'react';

import {
  type Lane,
  laneKey,
  MAX_LANE_WIDTH,
  MIN_LANE_WIDTH,
} from '../model/document';
import { GRID_STEP } from '../model/geometry';
import type { LaneCommands } from './panel-commands';

export interface LanesEditorProps {
  readonly lanes: readonly Lane[];
  readonly commands: LaneCommands;
}

interface LaneProblemParams {
  readonly lanes: readonly Lane[];
  readonly index: number;
}

/** Nome vazio ou já usado por uma raia anterior deixa o papel responsável ambíguo. */
function laneProblem({ lanes, index }: LaneProblemParams): string | null {
  const key = laneKey(lanes[index]?.name ?? '');
  if (key === '') {
    return 'Dê um nome à raia.';
  }
  const earlier = lanes
    .slice(0, index)
    .some((lane) => laneKey(lane.name) === key);
  return earlier ? 'Já existe uma raia com este nome.' : null;
}

function parseWidth(text: string): number | null {
  if (!/^\d+$/.test(text)) {
    return null;
  }
  const width = Number(text);
  return width >= MIN_LANE_WIDTH && width <= MAX_LANE_WIDTH ? width : null;
}

interface LaneWidthInputProps {
  readonly lane: Lane;
  readonly index: number;
  readonly onResize: LaneCommands['resizeLane'];
}

/**
 * Largura da raia em pixels do canvas. O que a pessoa digita fica no campo até ela sair dele; cada valor válido já
 * muda a raia, que o ajusta à grade e ao que ela contém.
 */
function LaneWidthInput({
  lane,
  index,
  onResize,
}: Readonly<LaneWidthInputProps>) {
  const [draft, setDraft] = useState<string | null>(null);
  const invalid = draft !== null && parseWidth(draft) === null;
  return (
    <CFormInput
      size="sm"
      type="number"
      inputMode="numeric"
      className="process-lane-width"
      aria-label={`Largura da raia ${index + 1}, em pixels`}
      min={MIN_LANE_WIDTH}
      max={MAX_LANE_WIDTH}
      step={GRID_STEP}
      value={draft ?? String(lane.width)}
      invalid={invalid}
      feedbackInvalid={
        invalid ? `De ${MIN_LANE_WIDTH} a ${MAX_LANE_WIDTH}.` : undefined
      }
      onChange={(event) => {
        setDraft(event.target.value);
        const width = parseWidth(event.target.value);
        if (width !== null) {
          onResize({ laneId: lane.id, width });
        }
      }}
      onBlur={() => setDraft(null)}
    />
  );
}

/**
 * Raias por papel responsável: criar, renomear, mudar a ordem e a largura; o canvas as mostra como colunas, nessa
 * ordem, e a borda de cada uma também se arrasta.
 */
export function LanesEditor({ lanes, commands }: Readonly<LanesEditorProps>) {
  const headingId = useId();
  return (
    <section aria-labelledby={headingId} className="mt-3">
      <h2 id={headingId} className="h6">
        Raias
      </h2>
      {lanes.length === 0 ? (
        <p className="small text-body-secondary">
          Sem raias. Crie uma por papel responsável.
        </p>
      ) : null}
      <ul className="list-unstyled d-grid gap-2 mb-2">
        {lanes.map((lane, index) => (
          <li key={lane.id} className="d-flex gap-1">
            <CFormInput
              size="sm"
              aria-label={`Nome da raia ${index + 1}`}
              invalid={laneProblem({ lanes, index }) !== null}
              feedbackInvalid={laneProblem({ lanes, index }) ?? undefined}
              value={lane.name}
              onChange={(event) =>
                commands.renameLane({
                  laneId: lane.id,
                  name: event.target.value,
                })
              }
            />
            <LaneWidthInput
              lane={lane}
              index={index}
              onResize={commands.resizeLane}
            />
            <CButton
              color="secondary"
              variant="ghost"
              size="sm"
              disabled={index === 0}
              aria-label={`Mover ${lane.name} para a esquerda`}
              onClick={() =>
                commands.moveLane({ laneId: lane.id, direction: 'before' })
              }
            >
              <CIcon icon={cilArrowLeft} aria-hidden="true" />
            </CButton>
            <CButton
              color="secondary"
              variant="ghost"
              size="sm"
              disabled={index === lanes.length - 1}
              aria-label={`Mover ${lane.name} para a direita`}
              onClick={() =>
                commands.moveLane({ laneId: lane.id, direction: 'after' })
              }
            >
              <CIcon icon={cilArrowRight} aria-hidden="true" />
            </CButton>
          </li>
        ))}
      </ul>
      <CButton
        color="secondary"
        variant="outline"
        size="sm"
        onClick={commands.addLane}
      >
        <CIcon icon={cilPlus} aria-hidden="true" className="me-1" />
        Adicionar raia
      </CButton>
    </section>
  );
}
