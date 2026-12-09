import { CButton, CFormSelect } from '@coreui/react';
import { useId, useState } from 'react';

import { usePlanOfDocument } from '@/shared/process/plan-of-document-context';
import {
  type ProcessCatalogAccess,
  useProcessCatalog,
} from '@/shared/process/use-process-catalog';
import { readVersionPlan } from '@/shared/process/version-plan';

import type {
  BoardCardType,
  BoardLane,
  BoardStartBinding,
} from '../model/board';
import { DEFAULT_CARD_TYPE_NAME } from '../model/card-types';
import { DEFAULT_TYPE_KEY } from '../model/search';
import { bindingTrigger, nextBindingId } from '../model/start-bindings';
import { useStartableProcesses } from '../use-startable-processes';

/** Valor de "qualquer tipo" no seletor; o tipo padrão usa a chave vazia. */
const ANY_TYPE = '*';

interface BindingContext {
  /** Colunas que podem iniciar processo: todas, menos a de conclusão. */
  readonly lanes: readonly BoardLane[];
  readonly cardTypes: readonly BoardCardType[];
  readonly bindings: readonly BoardStartBinding[];
}

export interface NewBindingFormProps extends BindingContext {
  readonly onAdd: (binding: BoardStartBinding) => void;
  readonly onCancel: () => void;
}

interface NewBindingFieldsProps extends NewBindingFormProps {
  readonly processes: ProcessCatalogAccess['processes'];
  readonly source: NonNullable<ProcessCatalogAccess['source']>;
}

interface NothingToStartProps {
  readonly noLanes: boolean;
}

function NothingToStart({ noLanes }: Readonly<NothingToStartProps>) {
  return (
    <p className="small mb-0">
      {noLanes
        ? 'O quadro não tem coluna que possa iniciar processo.'
        : 'Nenhum processo publicado. Publique um processo no editor para usá-lo aqui.'}
    </p>
  );
}

/** Os campos do início automático novo; a lista de processos oferece cada um na última versão ativa. */
function NewBindingFields({
  lanes,
  cardTypes,
  bindings,
  processes: catalogProcesses,
  source,
  onAdd,
  onCancel,
}: Readonly<NewBindingFieldsProps>) {
  const id = useId();
  const startable = useStartableProcesses({
    processes: catalogProcesses,
    source,
  });
  const planOf = usePlanOfDocument();
  const [typeValue, setTypeValue] = useState(ANY_TYPE);
  const [laneId, setLaneId] = useState(lanes[0]?.id ?? '');
  const [processId, setProcessId] = useState('');
  const [error, setError] = useState('');
  const { reading } = startable;

  if (reading.kind === 'loading') {
    return (
      <output className="d-block small text-body-secondary">
        Carregando os processos…
      </output>
    );
  }
  if (reading.kind === 'failed') {
    return (
      <div role="alert" className="small">
        <p className="mb-1">
          Não foi possível ler as versões dos processos. {reading.message}
        </p>
        <CButton
          type="button"
          color="primary"
          variant="outline"
          size="sm"
          onClick={startable.retry}
        >
          Tentar de novo
        </CButton>
      </div>
    );
  }
  const { processes } = reading;
  const process =
    processes.find((item) => item.definitionId === processId) ??
    processes.at(0);
  if (process === undefined || lanes.length === 0) {
    return <NothingToStart noLanes={lanes.length === 0} />;
  }

  async function add() {
    if (process === undefined) {
      return;
    }
    const typeKey = typeValue === ANY_TYPE ? undefined : typeValue;
    const candidate = { laneId, typeKey };
    const taken = bindings.some(
      (binding) => bindingTrigger(binding) === bindingTrigger(candidate),
    );
    if (taken) {
      setError('Já existe um início automático para esse tipo nessa coluna.');
      return;
    }
    const planReading = await readVersionPlan({
      ...source,
      processId: process.definitionId,
      version: process.version,
      planOf,
    });
    if (planReading.kind === 'failed') {
      setError(planReading.message);
      return;
    }
    onAdd({
      id: nextBindingId(bindings),
      ...candidate,
      process: { ...process, plan: planReading.plan },
    });
  }

  return (
    <div className="d-grid gap-2 border rounded p-2">
      <CFormSelect
        id={`${id}-type`}
        size="sm"
        label="Tipo de card"
        value={typeValue}
        onChange={(event) => {
          setTypeValue(event.target.value);
          setError('');
        }}
      >
        <option value={ANY_TYPE}>Qualquer tipo</option>
        <option value={DEFAULT_TYPE_KEY}>{DEFAULT_CARD_TYPE_NAME}</option>
        {cardTypes.map((type) => (
          <option key={type.id} value={type.id}>
            {type.name}
          </option>
        ))}
      </CFormSelect>
      <CFormSelect
        id={`${id}-lane`}
        size="sm"
        label="Coluna de entrada"
        value={laneId}
        invalid={error !== ''}
        feedbackInvalid={error}
        onChange={(event) => {
          setLaneId(event.target.value);
          setError('');
        }}
      >
        {lanes.map((lane) => (
          <option key={lane.id} value={lane.id}>
            {lane.title}
          </option>
        ))}
      </CFormSelect>
      <CFormSelect
        id={`${id}-process`}
        size="sm"
        label="Processo a iniciar"
        value={process.definitionId}
        text="Vale a última versão ativa de agora; ela fica guardada no quadro."
        onChange={(event) => setProcessId(event.target.value)}
      >
        {processes.map((item) => (
          <option key={item.definitionId} value={item.definitionId}>
            {`${item.name} (versão ${item.version})`}
          </option>
        ))}
      </CFormSelect>
      <div className="d-flex gap-2">
        <CButton
          type="button"
          color="primary"
          size="sm"
          onClick={() => void add()}
        >
          Adicionar
        </CButton>
        <CButton
          type="button"
          color="secondary"
          variant="outline"
          size="sm"
          onClick={onCancel}
        >
          Cancelar
        </CButton>
      </div>
    </div>
  );
}

/** Escolha do tipo, da coluna e do processo de um início automático novo; lê o catálogo de processos ao abrir. */
export function NewBindingForm(props: Readonly<NewBindingFormProps>) {
  const catalog = useProcessCatalog();

  if (!catalog.loaded && catalog.loadFailure) {
    return (
      <div role="alert" className="small">
        <p className="mb-1">
          Não foi possível carregar os processos. {catalog.loadFailure.message}
        </p>
        <CButton
          type="button"
          color="primary"
          variant="outline"
          size="sm"
          disabled={catalog.loading}
          onClick={() => void catalog.reload()}
        >
          Tentar de novo
        </CButton>
      </div>
    );
  }
  if (!catalog.loaded) {
    return (
      <output className="d-block small text-body-secondary">
        Carregando os processos…
      </output>
    );
  }
  if (catalog.source === null) {
    return <NothingToStart noLanes={props.lanes.length === 0} />;
  }
  return (
    <NewBindingFields
      {...props}
      processes={catalog.processes}
      source={catalog.source}
    />
  );
}
