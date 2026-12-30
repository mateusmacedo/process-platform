# task: instruções para agentes

Serviço de tarefas humanas: caixa de tarefas, assumir e decidir, em Java com Quarkus. São dois projetos do Nx: `task` (esta pasta, a aplicação Quarkus) e `task-core` (`core/`, o núcleo em Java puro). Este arquivo vale para os dois. O que o serviço possui e o que fica com os outros está no [ADR 0030](../../../docs/adr/0030-fronteira-dos-servicos-de-quadros-e-processos.md); as convenções comuns de serviço, no [`AGENTS.md`](../AGENTS.md) de `apps/backend` e na rule `services-java`; rotas, estrutura e comandos, no [`README.md`](./README.md).

## O que é só deste serviço

- A conferência de campo guarda o recibo com `ConcealedRequest`, e não com o resumo comum do pedido, porque o SHA-256 de um valor curto, como um CPF, sai por tentativa.
- A que valer só para o `task` entra aqui; a que valer para todo serviço Java vai para a rule `services-java`.
