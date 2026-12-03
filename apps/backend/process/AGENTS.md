# process: instruções para agentes

Serviço de definições de processo: rascunho com revisão, catálogo de nós, validação do grafo, simulação e versões publicadas, o grafo imutável que o motor lê, em Java com Quarkus. São dois projetos do Nx: `process` (esta pasta, a aplicação Quarkus) e `process-core` (`core/`, o núcleo em Java puro). Este arquivo vale para os dois. O que o serviço possui e o que fica com os outros está no [ADR 0030](../../../docs/adr/0030-fronteira-dos-servicos-de-quadros-e-processos.md); as convenções comuns de serviço, no [`AGENTS.md`](../AGENTS.md) de `apps/backend` e na rule `services-java`; rotas, estrutura e comandos, no [`README.md`](./README.md).

## O que é só deste serviço

- Nenhuma regra própria ainda. A que valer só para o `process` entra aqui; a que valer para todo serviço Java vai para a rule `services-java`.
