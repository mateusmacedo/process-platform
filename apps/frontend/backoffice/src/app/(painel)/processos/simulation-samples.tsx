import { CButton, CFormInput, CFormSelect } from '@coreui/react';
import { type SubmitEvent, useId, useState } from 'react';
import { useOptionalSession } from '@/core/session/session-context';
import { sessionAllows } from '@/core/session/session-permissions';
import type { SimulationIssue } from '@/shared/api/process-simulation-contract';
import type { SampleContent } from '@/shared/api/sample-set-contract';
import type { ProcessDocument } from './model/document';
import { answersWithoutField } from './model/sample-answers';
import {
  type SampleSetService,
  type SampleSets,
  useSampleSets,
} from './use-sample-sets';
import type { SimulationState } from './use-simulation';

const NAME_MAX_LENGTH = 80;

const FICTIONAL_DATA_NOTICE =
  'Use dados fictícios. Quem edita o processo vê estes valores, e o conjunto some em 90 dias sem alteração.';

export interface SimulationSamplesProps {
  readonly service: SampleSetService;
  readonly document: ProcessDocument;
  readonly simulation: SimulationState;
}

/** Os conjuntos de exemplo, só para quem edita o processo; sem a permissão, nada é pedido ao serviço. */
export function SimulationSamples(props: Readonly<SimulationSamplesProps>) {
  const session = useOptionalSession();
  if (!sessionAllows({ session, permission: 'processes:update' })) {
    return null;
  }
  return <SamplesBlock {...props} />;
}

interface LoadedSample {
  readonly content: SampleContent;
  readonly round: number;
}

/** O conjunto carregado, esquecido quando a simulação recomeça, e a carga dele. */
function useLoadedSample(sets: SampleSets, simulation: SimulationState) {
  const [loaded, setLoaded] = useState<LoadedSample | null>(null);

  async function load() {
    const content = await sets.load();
    if (content === null) {
      return;
    }
    setLoaded({ content, round: simulation.round });
    const { start, input, answers } = content;
    simulation.replay({ start, input, answers });
  }

  const current =
    loaded !== null && loaded.round === simulation.round
      ? loaded.content
      : null;
  return { content: current, load };
}

function SamplesBlock({
  service,
  document,
  simulation,
}: Readonly<SimulationSamplesProps>) {
  const sets = useSampleSets(service);
  const { content: loaded, load } = useLoadedSample(sets, simulation);
  const { listing } = sets;

  if (listing.kind === 'loading') {
    return (
      <output className="d-block small text-body-secondary">
        Carregando os conjuntos de exemplo…
      </output>
    );
  }
  if (listing.kind === 'failed') {
    return (
      <div role="alert" className="alert alert-danger small py-2 mb-0">
        <p className="mb-2">{listing.message}</p>
        <CButton color="primary" size="sm" type="button" onClick={sets.reload}>
          Tentar de novo
        </CButton>
      </div>
    );
  }

  return (
    <section className="border rounded p-2" aria-label="Conjuntos de exemplo">
      <SamplePicker sets={sets} onLoad={() => void load()} />
      {listing.items.length === 0 ? (
        <p className="small text-body-secondary mb-2">
          Nenhum conjunto guardado
        </p>
      ) : null}
      {loaded === null ? null : (
        <LoadedNotes
          document={document}
          content={loaded}
          issues={simulation.result?.issues ?? []}
        />
      )}
      {simulation.choosing || simulation.result === null ? null : (
        <SampleWriter sets={sets} content={simulation.content} />
      )}
      {sets.problem === null ? null : (
        <p role="alert" className="small text-danger mb-1">
          {sets.problem}
        </p>
      )}
      <output className="d-block small text-success">{sets.notice}</output>
    </section>
  );
}

interface SamplePickerProps {
  readonly sets: SampleSets;
  readonly onLoad: () => void;
}

function SamplePicker({ sets, onLoad }: Readonly<SamplePickerProps>) {
  const selectId = useId();
  const items = sets.listing.kind === 'ready' ? sets.listing.items : [];
  return (
    <div className="d-flex flex-wrap align-items-end gap-2 mb-2">
      <CFormSelect
        id={selectId}
        size="sm"
        label="Conjunto de exemplo"
        value={sets.selected?.sampleSetId ?? ''}
        onChange={(event) => sets.select(event.target.value)}
      >
        <option value="">Nenhum</option>
        {items.map((item) => (
          <option key={item.sampleSetId} value={item.sampleSetId}>
            {item.name}
          </option>
        ))}
      </CFormSelect>
      <CButton
        color="primary"
        variant="outline"
        size="sm"
        type="button"
        disabled={sets.selected === undefined || sets.busy}
        onClick={onLoad}
      >
        Carregar
      </CButton>
    </div>
  );
}

interface LoadedNotesProps {
  readonly document: ProcessDocument;
  readonly content: SampleContent;
  readonly issues: readonly SimulationIssue[];
}

/** O que no conjunto carregado já não bate com o desenho. */
function LoadedNotes({
  document,
  content,
  issues,
}: Readonly<LoadedNotesProps>) {
  const refused = issues.find(
    (issue) => issue.answer !== null && issue.answer < content.answers.length,
  );
  const node = document.graph.nodes.find((item) => item.id === refused?.nodeId);
  const missing = answersWithoutField(document, content.answers);
  return (
    <>
      {refused === undefined || refused.answer === null ? null : (
        <p role="alert" className="small text-danger mb-1">
          A resposta {refused.answer + 1} do conjunto não foi aceita
          {node ? ` na etapa "${node.data.label}"` : ''}: {refused.message}
        </p>
      )}
      {missing.length === 0 ? null : (
        <p className="small text-warning-emphasis mb-1">
          Respostas sem campo no desenho: {missing.join(', ')}.
        </p>
      )}
    </>
  );
}

interface SampleWriterProps {
  readonly sets: SampleSets;
  readonly content: SampleContent;
}

type WriterStep = 'idle' | 'naming' | 'removing';

/** Guardar, atualizar e excluir, depois de simular. */
function SampleWriter({ sets, content }: Readonly<SampleWriterProps>) {
  const nameId = useId();
  const [step, setStep] = useState<WriterStep>('idle');
  const [name, setName] = useState('');
  const chosen = sets.selected !== undefined;

  async function save(event: SubmitEvent<HTMLFormElement>) {
    event.preventDefault();
    if (name.trim() === '' || sets.busy) {
      return;
    }
    if (await sets.create(name.trim(), content)) {
      setStep('idle');
      setName('');
    }
  }

  return (
    <div className="d-grid gap-2 mb-1">
      <p className="small text-body-secondary mb-0">{FICTIONAL_DATA_NOTICE}</p>
      <div className="d-flex flex-wrap gap-2">
        <CButton
          color="secondary"
          variant="outline"
          size="sm"
          type="button"
          onClick={() => setStep('naming')}
        >
          Guardar como exemplo
        </CButton>
        <CButton
          color="secondary"
          variant="outline"
          size="sm"
          type="button"
          disabled={!chosen || sets.busy}
          onClick={() => void sets.update(content)}
        >
          Atualizar exemplo
        </CButton>
        <CButton
          color="danger"
          variant="outline"
          size="sm"
          type="button"
          disabled={!chosen || sets.busy}
          onClick={() => setStep('removing')}
        >
          Excluir
        </CButton>
      </div>
      {step === 'naming' ? (
        <form className="d-flex align-items-end gap-2" onSubmit={save}>
          <CFormInput
            id={nameId}
            size="sm"
            label="Nome do conjunto"
            maxLength={NAME_MAX_LENGTH}
            value={name}
            onChange={(event) => setName(event.target.value)}
          />
          <CButton color="primary" size="sm" type="submit" disabled={sets.busy}>
            Guardar
          </CButton>
        </form>
      ) : null}
      {step === 'removing' && chosen ? (
        <div className="d-flex align-items-center gap-2">
          <span className="small">
            Excluir o conjunto "{sets.selected?.name}"?
          </span>
          <CButton
            color="danger"
            size="sm"
            type="button"
            onClick={() => {
              setStep('idle');
              void sets.remove();
            }}
          >
            Excluir conjunto
          </CButton>
          <CButton
            color="secondary"
            size="sm"
            type="button"
            onClick={() => setStep('idle')}
          >
            Cancelar
          </CButton>
        </div>
      ) : null}
    </div>
  );
}
