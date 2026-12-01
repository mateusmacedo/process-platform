import { cilTrash } from '@coreui/icons';
import CIcon from '@coreui/icons-react';
import { CButton, CFormSelect } from '@coreui/react';
import { useId, useState } from 'react';

import type { CatalogStore } from '@/shared/process/catalog-store';
import { useProcessCatalog } from '@/shared/process/use-process-catalog';

import type {
  BoardCardType,
  BoardLane,
  BoardStartBinding,
} from '../model/board';
import { DEFAULT_CARD_TYPE_NAME } from '../model/card-types';
import { startableProcesses } from '../model/process-versions';
import { DEFAULT_TYPE_KEY } from '../model/search';
import {
  bindingText,
  bindingTrigger,
  nextBindingId,
} from '../model/start-bindings';
import { BindingGuards } from './binding-guards';
import { BindingMilestones } from './binding-milestones';

/** Valor de "qualquer tipo" no seletor; o tipo padrão usa a chave vazia. */
const ANY_TYPE = '*';

interface BindingContext {
  /** Colunas que podem iniciar processo: todas, menos a de conclusão. */
  readonly lanes: readonly BoardLane[];
  readonly cardTypes: readonly BoardCardType[];
  readonly bindings: readonly BoardStartBinding[];
}

interface NewBindingFormProps extends BindingContext {
  readonly onAdd: (binding: BoardStartBinding) => void;
  readonly onCancel: () => void;
  readonly catalogStore?: CatalogStore;
}

/** Escolha do tipo, da coluna e do processo de um início automático novo; lê o catálogo de processos ao abrir. */
function NewBindingForm({
  lanes,
  cardTypes,
  bindings,
  onAdd,
  onCancel,
  catalogStore,
}: Readonly<NewBindingFormProps>) {
  const id = useId();
  const catalog = useProcessCatalog(catalogStore);
  const [typeValue, setTypeValue] = useState(ANY_TYPE);
  const [laneId, setLaneId] = useState(lanes[0]?.id ?? '');
  const [processId, setProcessId] = useState('');
  const [error, setError] = useState('');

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
  const processes = startableProcesses(catalog.catalog);
  const process =
    processes.find((item) => item.definitionId === processId) ??
    processes.at(0);
  if (process === undefined || lanes.length === 0) {
    return (
      <p className="small mb-0">
        {lanes.length === 0
          ? 'O quadro não tem coluna que possa iniciar processo.'
          : 'Nenhum processo publicado. Publique um processo no editor para usá-lo aqui.'}
      </p>
    );
  }

  function add() {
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
    onAdd({ id: nextBindingId(bindings), ...candidate, process });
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
        text="Vale a última versão publicada de agora; ela fica guardada no quadro."
        onChange={(event) => setProcessId(event.target.value)}
      >
        {processes.map((item) => (
          <option key={item.definitionId} value={item.definitionId}>
            {`${item.name} (versão ${item.version})`}
          </option>
        ))}
      </CFormSelect>
      <div className="d-flex gap-2">
        <CButton type="button" color="primary" size="sm" onClick={add}>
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

export interface StartBindingsFieldProps {
  /** Todas as colunas do quadro. */
  readonly lanes: readonly BoardLane[];
  readonly doneLaneId: string;
  readonly cardTypes: readonly BoardCardType[];
  readonly bindings: readonly BoardStartBinding[];
  readonly onChange: (bindings: readonly BoardStartBinding[]) => void;
  /** Catálogo de processos; por padrão, o do painel. */
  readonly catalogStore?: CatalogStore;
}

/**
 * Inícios automáticos de processo do quadro: o card do tipo escolhido que uma pessoa põe na coluna, e que não tem
 * processo em andamento, começa o processo. A coluna de conclusão não entra.
 */
export function StartBindingsField({
  lanes,
  doneLaneId,
  cardTypes,
  bindings,
  onChange,
  catalogStore,
}: Readonly<StartBindingsFieldProps>) {
  const [adding, setAdding] = useState(false);
  const startLanes = lanes.filter((lane) => lane.id !== doneLaneId);
  const board = { lanes, config: { keyPrefix: '', cardTypes } };
  // NOTE: o vínculo da coluna que acabou de virar a de conclusão sai da lista; ao salvar, ele sai do quadro.
  const shown = bindings.filter((binding) => binding.laneId !== doneLaneId);

  function replace(changed: BoardStartBinding) {
    onChange(bindings.map((item) => (item.id === changed.id ? changed : item)));
  }

  return (
    <fieldset>
      <legend className="fs-6 fw-semibold">
        Início automático de processo
      </legend>
      <p className="small text-body-secondary mb-2">
        O card que uma pessoa põe na coluna, e que não tem processo em
        andamento, começa o processo escolhido. Movimento feito por regra do
        quadro não inicia, e a coluna de conclusão não entra. Abaixo de cada
        início ficam a coluna para onde cada marco do processo leva o card e as
        colunas protegidas.
      </p>
      {shown.length === 0 ? (
        <p className="small mb-2">Nenhum início automático.</p>
      ) : (
        <ul className="list-unstyled d-grid gap-1 small mb-2">
          {shown.map((binding) => {
            const text = bindingText({ board, binding });
            return (
              <li key={binding.id}>
                <div className="d-flex align-items-center gap-2">
                  <span className="me-auto">{text}</span>
                  <CButton
                    type="button"
                    color="danger"
                    variant="ghost"
                    size="sm"
                    aria-label={`Tirar o início automático: ${text}`}
                    onClick={() =>
                      onChange(
                        bindings.filter((item) => item.id !== binding.id),
                      )
                    }
                  >
                    <CIcon icon={cilTrash} aria-hidden="true" />
                  </CButton>
                </div>
                <BindingMilestones
                  binding={binding}
                  lanes={lanes}
                  onChange={replace}
                />
                <BindingGuards
                  binding={binding}
                  lanes={lanes}
                  onChange={replace}
                />
              </li>
            );
          })}
        </ul>
      )}
      {adding ? (
        <NewBindingForm
          lanes={startLanes}
          cardTypes={cardTypes}
          bindings={shown}
          catalogStore={catalogStore}
          onAdd={(binding) => {
            onChange([...shown, binding]);
            setAdding(false);
          }}
          onCancel={() => setAdding(false)}
        />
      ) : (
        <CButton
          type="button"
          color="secondary"
          variant="outline"
          size="sm"
          onClick={() => setAdding(true)}
        >
          Adicionar início automático
        </CButton>
      )}
    </fieldset>
  );
}
