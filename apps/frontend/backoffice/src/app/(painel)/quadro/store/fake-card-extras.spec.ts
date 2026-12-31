import { ATTACHMENT_MAX_BYTES } from '@/shared/api/card-extras-api';
import { CURRENT_PERSON_ID } from './board-service-test-kit';
import { boardWithTodo } from './command-store-test-kit';
import { failureOf, setupFake } from './fake-service-test-kit';

describe('comentários, anexos e histórico do serviço simulado', () => {
  const SEED = boardWithTodo([
    {
      id: 'k-a',
      title: 'Papel',
      comments: [
        { id: 'm-1', authorId: CURRENT_PERSON_ID, text: 'Meu' },
        { id: 'm-2', authorId: 'p-2', text: 'Dela' },
      ],
      attachments: [
        { id: 'a-1', name: 'plano.txt' },
        { id: 'a-2', name: 'Site', url: 'https://exemplo.com' },
      ],
    },
  ]);

  it('só o autor remove o comentário; os outros recebem 403', async () => {
    const { service, key, onCard } = setupFake(SEED);

    const others = await service.cards.removeComment({
      ...onCard('k-a'),
      ...key(),
      commentId: 'm-2',
      revision: 1,
    });
    const own = await service.cards.removeComment({
      ...onCard('k-a'),
      ...key(),
      commentId: 'm-1',
      revision: 1,
    });
    const comments = await service.cards.listComments(onCard('k-a'));

    expect(failureOf(others)).toMatchObject({
      status: 403,
      problem: { type: 'forbidden' },
    });
    expect(own.ok).toBe(true);
    expect(comments.ok && comments.value.items.map((item) => item.id)).toEqual([
      'm-2',
    ]);
  });

  it('recusa o 413 do arquivo acima de 512.000 bytes e aceita o que cabe', async () => {
    const { service, key, onCard } = setupFake(SEED);
    const tooBig = 'A'.repeat(((ATTACHMENT_MAX_BYTES + 1) / 3) * 4);

    const refused = await service.cards.attachFile({
      ...onCard('k-a'),
      ...key(),
      name: 'grande.bin',
      content: tooBig,
    });
    const accepted = await service.cards.attachFile({
      ...onCard('k-a'),
      ...key(),
      name: 'pequeno.bin',
      content: 'YWJj',
    });

    expect(failureOf(refused)).toMatchObject({
      status: 413,
      problem: { type: 'attachment_too_large' },
    });
    expect(accepted).toMatchObject({
      ok: true,
      value: {
        kind: 'file',
        size: 3,
        mediaType: 'application/octet-stream',
        addedBy: CURRENT_PERSON_ID,
      },
    });
  });

  it('baixa só o arquivo, com o nome e o tipo, e recusa o link e o anexo que não existe', async () => {
    const { service, onCard } = setupFake(SEED);

    const file = await service.cards.downloadAttachment({
      ...onCard('k-a'),
      attachmentId: 'a-1',
    });
    const link = await service.cards.downloadAttachment({
      ...onCard('k-a'),
      attachmentId: 'a-2',
    });

    expect(file.ok && file.value.fileName).toBe('plano.txt');
    expect(file.ok && file.value.blob.type).toBe('text/plain');
    expect(failureOf(link)).toMatchObject({ status: 404 });
  });

  it('remove o anexo e recusa o que não existe', async () => {
    const { service, key, onCard } = setupFake(SEED);

    const removed = await service.cards.removeAttachment({
      ...onCard('k-a'),
      ...key(),
      attachmentId: 'a-2',
    });
    const unknown = await service.cards.removeAttachment({
      ...onCard('k-a'),
      ...key(),
      attachmentId: 'a-9',
    });
    const attachments = await service.cards.listAttachments(onCard('k-a'));

    expect(removed.ok).toBe(true);
    expect(failureOf(unknown)).toMatchObject({ status: 404 });
    expect(attachments.ok && attachments.value.map((item) => item.id)).toEqual([
      'a-1',
    ]);
  });

  it('lê o histórico semeado, do mais recente ao mais antigo, em páginas', async () => {
    const { service, onCard } = setupFake(SEED);
    service.seedActivity({
      cardId: 'k-a',
      entries: [
        { type: 'card.created.v1' },
        { type: 'card.retitled.v1', actor: 'p-2', body: { title: 'X' } },
      ],
    });
    service.setPageSize(1);

    const first = await service.cards.listActivity(onCard('k-a'));
    const second = await service.cards.listActivity({
      ...onCard('k-a'),
      cursor: '1',
    });

    expect(first.ok && first.value.items[0]).toMatchObject({
      type: 'card.created.v1',
      actor: CURRENT_PERSON_ID,
      causationId: null,
    });
    expect(first.ok && first.value.nextCursor).toBe('1');
    expect(second.ok && second.value.items[0]).toMatchObject({
      type: 'card.retitled.v1',
      actor: 'p-2',
      body: { title: 'X' },
    });
  });

  it('lê como vazio o histórico que ninguém semeou e recusa o card que não existe', async () => {
    const { service, onCard } = setupFake(SEED);

    const empty = await service.cards.listActivity(onCard('k-a'));
    const unknown = await service.cards.listActivity(onCard('k-9'));

    expect(empty).toEqual({ ok: true, value: { items: [], nextCursor: null } });
    expect(failureOf(unknown)).toMatchObject({ status: 404 });
  });

  it('reserva a execução do início à mão e recusa o segundo início', async () => {
    const { service, key, onCard } = setupFake(SEED);

    const started = await service.cards.startCardRun({
      ...onCard('k-a'),
      ...key(),
      bindingKey: 'compras',
    });
    const again = await service.cards.startCardRun({
      ...onCard('k-a'),
      ...key(),
      bindingKey: 'compras',
    });

    expect(started).toMatchObject({
      ok: true,
      value: { runId: 'run-k-a', startPending: true },
    });
    expect(failureOf(again)).toMatchObject({ status: 409 });
  });

  it('cria o card filho da etapa delegada na coluna do dono', async () => {
    const { service, key, onCard } = setupFake(SEED);

    const child = await service.cards.delegateTask({
      ...onCard('k-a'),
      ...key(),
      taskId: 'run-1.a-1',
    });

    expect(child).toMatchObject({
      ok: true,
      value: { parentId: 'k-a', delegatedTaskId: 'run-1.a-1' },
    });
  });

  it('põe de volta na fila só a espera por vaga vencida, com prazo novo', async () => {
    const expiredWait = {
      columnId: 'todo',
      milestone: 'Em análise',
      runId: 'run-k-w',
      since: '2026-11-30T12:00:00.000Z',
      deadline: '2026-12-01T12:00:00.000Z',
      state: 'expired' as const,
    };
    const { service, key, onCard } = setupFake(
      boardWithTodo([
        { id: 'k-w', title: 'Esperando', capacityWait: expiredWait },
        { id: 'k-n', title: 'Sem espera' },
      ]),
    );

    const retried = await service.cards.retryCapacityWait({
      ...onCard('k-w'),
      ...key(),
    });
    const again = await service.cards.retryCapacityWait({
      ...onCard('k-w'),
      ...key(),
    });
    const withoutWait = await service.cards.retryCapacityWait({
      ...onCard('k-n'),
      ...key(),
    });

    const wait = retried.ok ? retried.value.capacityWait : null;
    expect(wait).toMatchObject({ milestone: 'Em análise', state: 'waiting' });
    expect(Date.parse(wait?.deadline ?? '')).toBeGreaterThan(
      Date.parse(wait?.since ?? ''),
    );
    expect(failureOf(again)).toMatchObject({
      status: 409,
      problem: { type: 'capacity_wait_not_expired' },
    });
    expect(failureOf(withoutWait)).toMatchObject({ status: 409 });
  });
});
