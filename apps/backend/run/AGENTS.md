# run: instruções para agentes

Serviço de execuções de processo: início, estado, intervenções e migração, pela porta `ExecutionEngine`, e o worker do interpretador do grafo, em Java com Quarkus. São dois projetos do Nx: `run` (esta pasta, a aplicação Quarkus) e `run-core` (`core/`, o núcleo em Java puro). Este arquivo vale para os dois. O que o serviço possui e o que fica com os outros está no [ADR 0030](../../../docs/adr/0030-fronteira-dos-servicos-de-quadros-e-processos.md); as convenções comuns de serviço, no [`AGENTS.md`](../AGENTS.md) de `apps/backend` e na rule `services-java`; rotas, estrutura e comandos, no [`README.md`](./README.md).

## O que é só deste serviço

- **Traces no Temporal** ([ADR 0056](../../../docs/adr/0056-traces-no-temporal.md)): no `run-worker`, só o consumo de uma mensagem começa um trace; o workflow não abre span e nada novo nele pode abrir um, para o replay não repetir nem quebrar; o span do Temporal não leva id, atributo nem mensagem de erro. Interceptor novo passa pelo `WorkflowTracingReplayTest`.
- O que valer para todo serviço Java vai para a rule `services-java`.
