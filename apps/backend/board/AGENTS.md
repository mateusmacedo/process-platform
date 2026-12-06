# board: instruções para agentes

Serviço de quadros, colunas, cartões, tipos de cartão, movimentos com revisão, limites de WIP e os vínculos entre coluna e processo, em Java com Quarkus. São três projetos do Nx nesta pasta: `board` (a aplicação Quarkus da API), `board-core` (`core/`, o núcleo em Java puro) e `board-consumer` (`consumer/`, a aplicação Quarkus que consome o stream da tabela e aplica as políticas do quadro); os adaptadores da tabela, que as duas aplicações usam, ficam na lib `board-persistence` (`packages/board-persistence`). Este arquivo vale para os três. O que o serviço possui e o que fica com os outros está no [ADR 0030](../../../docs/adr/0030-fronteira-dos-servicos-de-quadros-e-processos.md); as convenções comuns de serviço, no [`AGENTS.md`](../AGENTS.md) de `apps/backend` e na rule `services-java`; rotas, estrutura e comandos, no [`README.md`](./README.md).

## O que é só deste serviço

- Nenhuma regra própria ainda. A que valer só para o `board` entra aqui; a que valer para todo serviço Java vai para a rule `services-java`.
