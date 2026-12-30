import { apiResponse, clientAnswering } from './api-test-kit';
import { createMigrationApi } from './migration-api';
import { migrationBlockText } from './migration-block-texts';
import {
  readMigrationAnalysis,
  readMigrationBatch,
} from './migration-contract';

const PLAN_BODY = {
  id: 'plan-1',
  processId: 'proc-1',
  fromVersion: 1,
  toVersion: 2,
  nodeMap: { 'a-1': 'a-1' },
  revision: 4,
};

const BATCH_BODY = {
  id: 'batch-1',
  planId: 'plan-1',
  cancelled: false,
  items: [{ runId: 'run-1', status: 'FAILED', reason: 'step_unknown' }],
  report: { done: 0, failed: 1, cancelled: 0, pending: 0, inProgress: 0 },
};

describe('createMigrationApi', () => {
  it('cria o plano no workspace com o processo e as versões informadas', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: PLAN_BODY }),
    );

    const result = await createMigrationApi(client).createPlan({
      workspaceId: 'w-1',
      processId: 'proc-1',
      fromVersion: 1,
      toVersion: 2,
      idempotencyKey: 'intent-plan',
    });

    expect(result.ok).toBe(true);
    expect(lastSent()).toMatchObject({
      url: '/panel-api/v1/workspaces/w-1/migration-plans',
      method: 'POST',
      headers: { 'idempotency-key': 'intent-plan' },
      body: { processId: 'proc-1', fromVersion: 1, toVersion: 2 },
    });
  });

  it('lê a revisão do plano pelo corpo, para usar no If-Match da gravação', async () => {
    const { client } = clientAnswering(() => apiResponse({ body: PLAN_BODY }));

    const result = await createMigrationApi(client).viewPlan({
      workspaceId: 'w-1',
      planId: 'plan-1',
    });

    expect(result).toMatchObject({ ok: true, value: { revision: 4 } });
  });

  it('grava o mapa com If-Match na revisão lida e trata 412 como conflito', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({
        status: 412,
        body: { type: 'plan_stale', title: 'Plano alterado' },
      }),
    );

    const result = await createMigrationApi(client).replaceNodeMap({
      workspaceId: 'w-1',
      planId: 'plan-1',
      nodeMap: { 'a-1': 'b-9' },
      revision: 4,
      idempotencyKey: 'intent-map',
    });

    expect(lastSent()).toMatchObject({
      method: 'PATCH',
      headers: { 'idempotency-key': 'intent-map', 'if-match': '"4"' },
      body: { nodeMap: { 'a-1': 'b-9' } },
    });
    expect(result).toMatchObject({
      ok: false,
      error: { kind: 'conflict', status: 412 },
    });
  });

  it('pede a análise com a chave de intenção no cabeçalho de idempotência', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({
        body: { id: 'an-1', planId: 'plan-1', status: 'RUNNING', entries: [] },
      }),
    );

    await createMigrationApi(client).requestAnalysis({
      workspaceId: 'w-1',
      planId: 'plan-1',
      idempotencyKey: 'intent-1',
    });

    expect(lastSent()).toMatchObject({
      url: '/panel-api/v1/workspaces/w-1/migration-plans/plan-1/analyses',
      method: 'POST',
      headers: { 'idempotency-key': 'intent-1' },
    });
  });

  it('inicia o lote com a análise, as execuções e a chave de intenção', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: BATCH_BODY }),
    );

    await createMigrationApi(client).startBatch({
      workspaceId: 'w-1',
      planId: 'plan-1',
      analysisId: 'an-1',
      runIds: ['run-1'],
      idempotencyKey: 'intent-2',
    });

    expect(lastSent()).toMatchObject({
      url: '/panel-api/v1/workspaces/w-1/migration-plans/plan-1/batches',
      method: 'POST',
      headers: { 'idempotency-key': 'intent-2' },
      body: { analysisId: 'an-1', runIds: ['run-1'] },
    });
  });

  it('cancela os itens que não começaram pelo endereço de cancelamento do lote', async () => {
    const { client, lastSent } = clientAnswering(() =>
      apiResponse({ body: { ...BATCH_BODY, cancelled: true } }),
    );

    const result = await createMigrationApi(client).cancelBatch({
      workspaceId: 'w-1',
      batchId: 'batch-1',
      idempotencyKey: 'intent-cancel',
    });

    expect(lastSent()).toMatchObject({
      url: '/panel-api/v1/workspaces/w-1/migration-batches/batch-1/cancellations',
      method: 'POST',
      headers: { 'idempotency-key': 'intent-cancel' },
    });
    expect(result).toMatchObject({ ok: true, value: { cancelled: true } });
  });

  it('devolve falha de leitura quando o corpo do plano sai do contrato', async () => {
    const { client } = clientAnswering(() =>
      apiResponse({ body: { id: 'plan-1' } }),
    );

    const result = await createMigrationApi(client).viewPlan({
      workspaceId: 'w-1',
      planId: 'plan-1',
    });

    expect(result).toMatchObject({ ok: false, error: { kind: 'unexpected' } });
  });
});

describe('leitura da análise', () => {
  it('aceita o veredito de cada execução com os motivos', () => {
    const analysis = readMigrationAnalysis({
      id: 'an-1',
      planId: 'plan-1',
      status: 'DONE',
      entries: [
        { runId: 'run-1', verdict: 'migratable', reasons: [] },
        {
          runId: 'run-2',
          verdict: 'not_migratable',
          reasons: ['incident_open'],
        },
      ],
    });

    expect(analysis?.entries.map((entry) => entry.verdict)).toEqual([
      'migratable',
      'not_migratable',
    ]);
  });

  it('lê o cartão e a etapa de cada execução, e a nota da análise', () => {
    const analysis = readMigrationAnalysis({
      id: 'an-1',
      planId: 'plan-1',
      status: 'DONE',
      note: 'Lote cortado em 500 execuções.',
      entries: [
        {
          runId: 'run-2',
          verdict: 'not_migratable',
          reasons: ['incident_open'],
          cardId: 'card-9',
          stepRef: 'approve',
        },
      ],
    });

    expect(analysis).toMatchObject({
      note: 'Lote cortado em 500 execuções.',
      entries: [{ cardId: 'card-9', stepRef: 'approve' }],
    });
  });

  it('lê o cartão, a etapa e a nota como nulos quando o corpo não os traz', () => {
    const analysis = readMigrationAnalysis({
      id: 'an-1',
      planId: 'plan-1',
      status: 'DONE',
      entries: [{ runId: 'run-1', verdict: 'migratable' }],
    });

    expect(analysis).toMatchObject({
      note: null,
      entries: [{ cardId: null, stepRef: null, reasons: [] }],
    });
  });

  it('aceita a análise que falhou, com o motivo', () => {
    expect(
      readMigrationAnalysis({
        id: 'an-1',
        planId: 'plan-1',
        status: 'FAILED',
        note: 'O run não conseguiu ler as execuções.',
        entries: [],
      }),
    ).toMatchObject({
      status: 'FAILED',
      note: 'O run não conseguiu ler as execuções.',
    });
  });

  it('recusa um estado de análise fora da lista', () => {
    expect(
      readMigrationAnalysis({
        id: 'a',
        planId: 'p',
        status: 'PAUSED',
        entries: [],
      }),
    ).toBeNull();
  });
});

describe('leitura do lote', () => {
  it('aceita o estado de cada item e o relatório', () => {
    expect(readMigrationBatch(BATCH_BODY)).toMatchObject({
      items: [{ runId: 'run-1', status: 'FAILED', reason: 'step_unknown' }],
      report: { failed: 1 },
    });
  });

  it('lê a execução nova de um item migrado e o id da análise do lote', () => {
    expect(
      readMigrationBatch({
        ...BATCH_BODY,
        analysisId: 'an-1',
        items: [
          {
            runId: 'run-1',
            status: 'DONE',
            reason: null,
            newRunId: 'run-1-v2',
          },
        ],
      }),
    ).toMatchObject({
      analysisId: 'an-1',
      items: [{ newRunId: 'run-1-v2' }],
    });
  });

  it('lê a execução nova e o id da análise como nulos quando ausentes', () => {
    expect(readMigrationBatch(BATCH_BODY)).toMatchObject({
      analysisId: null,
      items: [{ newRunId: null }],
    });
  });

  it('recusa um item com estado desconhecido', () => {
    expect(
      readMigrationBatch({
        ...BATCH_BODY,
        items: [{ runId: 'run-1', status: 'QUEUED', reason: null }],
      }),
    ).toBeNull();
  });
});

describe('migrationBlockText', () => {
  it('traduz um motivo conhecido para o texto de tela', () => {
    expect(migrationBlockText('incident_open')).toBe(
      'Há um incidente aberto na execução.',
    );
  });

  it('diz o que fazer com a etapa que se repete em curso', () => {
    expect(migrationBlockText('repetition_in_progress')).toBe(
      'Uma etapa que se repete está em curso. Conclua as instâncias dela antes de migrar.',
    );
  });

  it('devolve o código cru de um motivo que o painel não conhece', () => {
    expect(migrationBlockText('something_new')).toBe('something_new');
  });
});
