# run: instruções para agentes

Serviço de execuções de processo: início, estado, intervenções e migração, pela porta `ExecutionEngine`, e o worker do interpretador do grafo, em Java com Quarkus. São dois projetos do Nx: `run` (esta pasta, a aplicação Quarkus) e `run-core` (`core/`, o núcleo em Java puro). Este arquivo vale para os dois. O que o serviço possui e o que fica com os outros está no [ADR 0030](../../../docs/adr/0030-fronteira-dos-servicos-de-quadros-e-processos.md); as convenções comuns de serviço, no [`AGENTS.md`](../AGENTS.md) de `apps/backend` e na rule `services-java`; rotas, estrutura e comandos, no [`README.md`](./README.md).

## O que é só deste serviço

- Nenhuma regra própria ainda. A que valer só para o `run` entra aqui; a que valer para todo serviço Java vai para a rule `services-java`.
