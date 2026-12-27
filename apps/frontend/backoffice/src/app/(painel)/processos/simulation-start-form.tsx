import { CButton, CFormSelect } from '@coreui/react';
import { type SubmitEvent, useId, useState } from 'react';

import type { SimulationStart } from '@/shared/api/process-simulation-start-contract';
import type { StartEvent } from '@/shared/process/process-starts';
import { payloadFields } from './event-payload';
import type { Declarations } from './model/declarations';
import type { SimulationChoice } from './model/simulation-choices';
import type { StructureField } from './model/structure-fields';
import { payloadValues, type TypedPayload } from './model/typed-payload';
import { PayloadInputs } from './payload-inputs';

const PLAIN_HELP = 'Começa como quando uma pessoa ou a coluna inicia.';
const TIMER_HELP =
  'A simulação não espera: ela começa como se o horário já tivesse chegado.';
const EVENT_HELP = 'A simulação começa como se o evento tivesse chegado.';

function helpOf(event: StartEvent | undefined): string {
  if (event === undefined) {
    return PLAIN_HELP;
  }
  return event.kind === 'timer' ? TIMER_HELP : EVENT_HELP;
}

interface EventFieldsParams {
  readonly event: StartEvent | undefined;
  readonly declarations: Declarations;
}

/** Os dados que o evento leva para a execução; o tempo não leva nenhum. */
function eventFields({
  event,
  declarations,
}: EventFieldsParams): readonly StructureField[] {
  if (event?.eventName === undefined || event.kind === 'timer') {
    return [];
  }
  return payloadFields({
    declarations,
    type: event.kind,
    key: event.eventName,
  });
}

export interface SimulationStartFormProps {
  /** Ao menos uma. */
  readonly choices: readonly SimulationChoice[];
  readonly declarations: Declarations;
  readonly onStart: (start: SimulationStart) => void;
}

/** Por qual Início a simulação começa e, quando um evento o dispara, os dados que chegam com ele. */
export function SimulationStartForm({
  choices,
  declarations,
  onStart,
}: Readonly<SimulationStartFormProps>) {
  const id = useId();
  const [chosenKey, setChosenKey] = useState(choices[0]?.key);
  const [typed, setTyped] = useState<TypedPayload>({});
  const chosen = choices.find(({ key }) => key === chosenKey);
  const fields = eventFields({ event: chosen?.event, declarations });

  function choose(key: string) {
    setChosenKey(key);
    setTyped({});
  }

  function submit(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    if (chosen === undefined) {
      return;
    }
    const values = payloadValues({ fields, typed });
    onStart({ ...chosen.start, ...(fields.length > 0 && { values }) });
  }

  return (
    <form className="d-grid gap-3" onSubmit={submit}>
      <CFormSelect
        id={id}
        label="Por onde começar"
        text={helpOf(chosen?.event)}
        value={chosenKey}
        onChange={(event) => choose(event.target.value)}
      >
        {choices.map(({ key, label }) => (
          <option key={key} value={key}>
            {label}
          </option>
        ))}
      </CFormSelect>
      <PayloadInputs fields={fields} typed={typed} onType={setTyped} />
      <div>
        <CButton color="primary" type="submit">
          Começar a simulação
        </CButton>
      </div>
    </form>
  );
}
