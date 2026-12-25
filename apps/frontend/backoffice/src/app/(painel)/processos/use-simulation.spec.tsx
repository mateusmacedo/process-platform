import { act, renderHook, waitFor } from '@testing-library/react';
import { failed, succeeded } from '@/shared/api/api-result';
import type {
  SimulationAnswer,
  SimulationBody,
  SimulationResult,
} from '@/shared/api/process-simulation-contract';
import { resultOf } from './simulation-test-kit';
import { type ProcessSimulator, useSimulation } from './use-simulation';

const DOCUMENT = { version: 2 };
const INPUT = { Pedido: { valor: '10' } };
const COMPLETE: SimulationAnswer = { type: 'complete', step: 'a' };
const MESSAGE: SimulationAnswer = { type: 'message', step: 'b' };

interface Deferred {
  readonly body: SimulationBody;
  readonly resolve: (result: SimulationResult) => void;
}

/** Um simulador que só responde quando o teste manda, para conferir o que fica na tela enquanto o pedido corre. */
function heldSimulator() {
  const asked: Deferred[] = [];
  const simulator: ProcessSimulator = (body) =>
    new Promise((resolve) => {
      asked.push({
        body,
        resolve: (result) => resolve(succeeded(result)),
      });
    });
  return { asked, simulator };
}

function renderSimulation(simulator: ProcessSimulator) {
  return renderHook(() =>
    useSimulation({ simulator, document: DOCUMENT, input: INPUT }),
  );
}

describe('useSimulation', () => {
  it('pede a simulação do Início, com o desenho e os dados de exemplo, e espera a resposta', async () => {
    const { asked, simulator } = heldSimulator();
    const { result } = renderSimulation(simulator);

    expect(result.current.busy).toBe(true);
    expect(result.current.result).toBeNull();
    await waitFor(() => expect(asked).toHaveLength(1));
    expect(asked[0].body).toEqual({
      document: DOCUMENT,
      input: INPUT,
      answers: [],
    });

    act(() => asked[0].resolve(resultOf()));

    await waitFor(() => expect(result.current.busy).toBe(false));
    expect(result.current.result).toEqual(resultOf());
    expect(result.current.refusal).toBeNull();
    expect(result.current.failure).toBeNull();
  });

  it('manda cada ação com as respostas aceitas até ali', async () => {
    const simulator = vi.fn<ProcessSimulator>((body) =>
      Promise.resolve(succeeded(resultOf({ applied: body.answers.length }))),
    );
    const { result } = renderSimulation(simulator);
    await waitFor(() => expect(result.current.busy).toBe(false));

    act(() => result.current.act(COMPLETE));
    await waitFor(() => expect(simulator).toHaveBeenCalledTimes(2));
    await waitFor(() => expect(result.current.busy).toBe(false));
    act(() => result.current.act(MESSAGE));
    await waitFor(() => expect(simulator).toHaveBeenCalledTimes(3));

    expect(simulator.mock.calls.map(([body]) => body.answers)).toEqual([
      [],
      [COMPLETE],
      [COMPLETE, MESSAGE],
    ]);
  });

  it('manda num pedido só as respostas da mensagem que chega a várias etapas', async () => {
    const simulator = vi.fn<ProcessSimulator>((body) =>
      Promise.resolve(succeeded(resultOf({ applied: body.answers.length }))),
    );
    const { result } = renderSimulation(simulator);
    await waitFor(() => expect(result.current.busy).toBe(false));

    act(() => result.current.deliver([MESSAGE, { ...MESSAGE, step: 'c' }]));
    await waitFor(() => expect(result.current.busy).toBe(false));

    expect(simulator.mock.calls.map(([body]) => body.answers)).toEqual([
      [],
      [MESSAGE, { ...MESSAGE, step: 'c' }],
    ]);
  });

  it('ignora a ação enquanto um pedido corre', async () => {
    const { asked, simulator } = heldSimulator();
    const { result } = renderSimulation(simulator);
    await waitFor(() => expect(asked).toHaveLength(1));

    act(() => result.current.act(COMPLETE));

    expect(asked).toHaveLength(1);
  });

  it('tira a ação recusada da lista e mostra o motivo, com o estado de antes dela', async () => {
    const asked: SimulationBody[] = [];
    const simulator: ProcessSimulator = (body) => {
      asked.push(body);
      const refused = body.answers.length > 0;
      return Promise.resolve(
        succeeded(
          resultOf({
            applied: 0,
            issues: refused
              ? [
                  {
                    code: 'required-field',
                    step: 'a',
                    nodeId: 'a',
                    answer: 0,
                    message: 'Preencha o campo Parecer.',
                  },
                ]
              : [],
          }),
        ),
      );
    };
    const { result } = renderSimulation(simulator);
    await waitFor(() => expect(result.current.busy).toBe(false));

    act(() => result.current.act(COMPLETE));
    await waitFor(() =>
      expect(result.current.refusal).toBe('Preencha o campo Parecer.'),
    );
    act(() => result.current.act(MESSAGE));
    await waitFor(() => expect(asked).toHaveLength(3));

    expect(asked[2].answers).toEqual([MESSAGE]);
  });

  it('usa um texto padrão quando a recusa não traz o motivo e o limpa na ação seguinte aceita', async () => {
    let refuse = true;
    const simulator: ProcessSimulator = (body) => {
      const refused = refuse && body.answers.length > 0;
      return Promise.resolve(
        succeeded(resultOf({ applied: refused ? 0 : body.answers.length })),
      );
    };
    const { result } = renderSimulation(simulator);
    await waitFor(() => expect(result.current.busy).toBe(false));

    act(() => result.current.act(COMPLETE));
    await waitFor(() =>
      expect(result.current.refusal).toBe('A simulação não aceitou essa ação.'),
    );
    refuse = false;
    act(() => result.current.act(COMPLETE));
    await waitFor(() => expect(result.current.refusal).toBeNull());
  });

  it('mostra a falha do pedido, deixa o resultado anterior e repete o mesmo pedido', async () => {
    const answers: (readonly SimulationAnswer[])[] = [];
    let broken = false;
    const simulator: ProcessSimulator = (body) => {
      answers.push(body.answers);
      return Promise.resolve(
        broken
          ? failed({ kind: 'network' })
          : succeeded(resultOf({ applied: body.answers.length })),
      );
    };
    const { result } = renderSimulation(simulator);
    await waitFor(() => expect(result.current.busy).toBe(false));
    broken = true;

    act(() => result.current.act(COMPLETE));
    await waitFor(() => expect(result.current.failure).toContain('servidor'));
    expect(result.current.result).toEqual(resultOf());
    broken = false;
    act(() => result.current.retry());

    await waitFor(() => expect(result.current.failure).toBeNull());
    expect(answers).toEqual([[], [COMPLETE], [COMPLETE]]);
  });

  it('recomeça do Início sem o resultado antigo e descarta a resposta que chega depois', async () => {
    const { asked, simulator } = heldSimulator();
    const { result } = renderSimulation(simulator);
    await waitFor(() => expect(asked).toHaveLength(1));

    act(() => result.current.restart());
    await waitFor(() => expect(asked).toHaveLength(2));
    act(() =>
      asked[0].resolve(resultOf({ trail: [{ type: 'process-started' }] })),
    );
    expect(result.current.result).toBeNull();
    act(() => asked[1].resolve(resultOf({ applied: 7 })));

    await waitFor(() => expect(result.current.result?.applied).toBe(7));
    expect(asked[1].body.answers).toEqual([]);
  });
});
