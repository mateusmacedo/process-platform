import { CButton, CFormSelect } from '@coreui/react';
import Link from 'next/link';
import { useId, useRef, useState } from 'react';

import { usePlanOfDocument } from '@/shared/process/plan-of-document-context';
import {
  type ProcessCatalogAccess,
  useProcessCatalog,
} from '@/shared/process/use-process-catalog';
import { readVersionPlan } from '@/shared/process/version-plan';

import type { StartableProcess } from '../model/process-versions';
import type { CardProcessActions } from '../use-card-process';
import { useStartableProcesses } from '../use-startable-processes';

/** Endereço do editor de processos, onde os processos são desenhados e publicados. */
const PROCESS_EDITOR_HREF = '/processos';

interface ProcessPickerProps {
  readonly actions: Pick<CardProcessActions, 'start'>;
  /** Leva o foco ao botão que abriu a escolha. */
  readonly onFocusOpener: () => void;
}

interface StartFormProps {
  readonly actions: Pick<CardProcessActions, 'start'>;
  /** Os processos publicados, cada um na última versão; nunca vazio. */
  readonly processes: readonly StartableProcess[];
  /** De onde o roteiro da versão é lido quando o card começa. */
  readonly source: NonNullable<ReturnType<typeof useProcessCatalog>['source']>;
}

interface ChosenProcessParams {
  readonly processes: readonly StartableProcess[];
  readonly chosenId: string;
}

/** O processo escolhido; sem escolha feita, vale o primeiro da lista, que é o que o campo mostra. */
function chosenProcess({
  processes,
  chosenId,
}: ChosenProcessParams): StartableProcess | undefined {
  return (
    processes.find((process) => process.definitionId === chosenId) ??
    processes.at(0)
  );
}

/** O campo com os processos publicados e o botão de iniciar, com a recusa do serviço logo abaixo. */
function StartForm({ actions, processes, source }: Readonly<StartFormProps>) {
  const selectId = useId();
  const planOf = usePlanOfDocument();
  const [chosenId, setChosenId] = useState('');
  const [refusal, setRefusal] = useState<string>();
  const chosen = chosenProcess({ processes, chosenId });
  if (!chosen) {
    return null;
  }

  async function start(process: StartableProcess) {
    setRefusal(undefined);
    const reading = await readVersionPlan({
      ...source,
      processId: process.definitionId,
      version: process.version,
      planOf,
    });
    if (reading.kind === 'failed') {
      setRefusal(reading.message);
      return;
    }
    setRefusal(await actions.start({ ...process, plan: reading.plan }));
  }

  return (
    <div className="d-grid gap-2">
      <CFormSelect
        id={selectId}
        label="Processo"
        size="sm"
        value={chosen.definitionId}
        onChange={(event) => setChosenId(event.target.value)}
      >
        {processes.map((process) => (
          <option key={process.definitionId} value={process.definitionId}>
            {process.name} (versão {process.version})
          </option>
        ))}
      </CFormSelect>
      {refusal ? (
        <p role="alert" className="small text-danger mb-0">
          {refusal}
        </p>
      ) : null}
      <div>
        <CButton
          type="button"
          color="primary"
          size="sm"
          onClick={() => {
            void start(chosen);
          }}
        >
          Iniciar processo
        </CButton>
      </div>
    </div>
  );
}

/** O catálogo sem processo que um card possa seguir, com o caminho para o editor. */
function NoPublishedProcess() {
  return (
    <p className="small mb-0">
      Nenhum processo publicado ainda. Desenhe e publique um processo para os
      cards poderem segui-lo.{' '}
      <Link href={PROCESS_EDITOR_HREF}>Abrir o editor de processos</Link>
    </p>
  );
}

interface StartablePickerProps extends ProcessPickerProps {
  readonly processes: ProcessCatalogAccess['processes'];
  readonly source: StartFormProps['source'];
}

/** Lê as versões dos processos publicados e oferece cada um na última versão ativa; a desativada não inicia. */
function StartablePicker({
  actions,
  processes,
  source,
  onFocusOpener,
}: Readonly<StartablePickerProps>) {
  const { reading, retry } = useStartableProcesses({ processes, source });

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
          onClick={() => {
            onFocusOpener();
            retry();
          }}
        >
          Tentar de novo
        </CButton>
      </div>
    );
  }
  if (reading.processes.length === 0) {
    return <NoPublishedProcess />;
  }
  return (
    <StartForm
      actions={actions}
      processes={reading.processes}
      source={source}
    />
  );
}

/**
 * A escolha do processo a seguir, entre os publicados do catálogo, cada um na última versão ativa. Mostra a espera da
 * leitura, a falha dela com nova tentativa e o catálogo sem processo publicado, com o caminho para o editor.
 *
 * WHY: o botão da nova tentativa sai da tela enquanto a leitura corre; por isso `retry` devolve o foco antes
 * (`onFocusOpener`), ou ele se perderia.
 */
function ProcessPicker({
  actions,
  onFocusOpener,
}: Readonly<ProcessPickerProps>) {
  const catalog = useProcessCatalog();

  function retry() {
    onFocusOpener();
    void catalog.reload();
  }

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
          onClick={retry}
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
    return <NoPublishedProcess />;
  }
  return (
    <StartablePicker
      actions={actions}
      processes={catalog.processes}
      source={catalog.source}
      onFocusOpener={onFocusOpener}
    />
  );
}

export interface ProcessStartProps {
  readonly actions: Pick<CardProcessActions, 'start'>;
  /** O que o botão que abre a escolha diz. */
  readonly openLabel: string;
}

/**
 * Início de um processo no card. A lista de processos só é lida quando a pessoa pede para escolher: ler o catálogo
 * inteiro a cada card aberto pesaria no painel, e a maioria dos cards é aberta para outra coisa.
 */
export function ProcessStart({
  actions,
  openLabel,
}: Readonly<ProcessStartProps>) {
  const panelId = useId();
  const openerRef = useRef<HTMLButtonElement>(null);
  const [open, setOpen] = useState(false);

  return (
    <div className="d-grid gap-2">
      <div>
        <CButton
          ref={openerRef}
          type="button"
          color="secondary"
          variant="outline"
          size="sm"
          aria-expanded={open}
          aria-controls={panelId}
          onClick={() => setOpen(!open)}
        >
          {openLabel}
        </CButton>
      </div>
      <div id={panelId} hidden={!open}>
        {open ? (
          <ProcessPicker
            actions={actions}
            onFocusOpener={() => openerRef.current?.focus()}
          />
        ) : null}
      </div>
    </div>
  );
}
