# Pedido: corrigir os achados da revisão da base da IA

Leia antes: `regras-comuns.md`, o retorno `../retornos/revisor-276.md` inteiro e a entrada 104 do relatório, que já escolheu o caminho dos cinco achados com mais de uma saída.

Corrija **todos**: G1, G2, M1 a M6 e B1 a B11. Além deles:

1. **Suspeitas**: confira cada uma no código. A que for defeito, corrija; a que não for, diga por quê, com a linha. O prazo por volta (45 s) passa a ser exigido na montagem do consumidor, com teste, para a #277 não poder ligar um adaptador sem ele. A falha passageira na consulta do pedido de parar não derruba a tentativa: fica no log, e a consulta seguinte decide.
2. **Token** (critério 9): teste que procura o token na tabela, na fila e no log, com um valor reconhecível.
3. **Recusa na medida** (critério 1): teste de que a chave desligada conta em `RequestRefusals`, ou o README deixa de dizer isso.
4. **Contrato**: o OpenAPI descreve as partes por tipo, a proposta conferida, os avisos e a diferença, e é regravado pelo build (diga o comando). O `updating` da #278 depende dele.
5. **Documentos**: o ADR 0065 (texto que fica, `editing` que entra na #278, limites por sugestão), o `desenho-base-api.md` e o README do serviço dizem o que o código faz.

Fluxo vermelho, verde, refatoração. Cada `@Test` afirma no próprio corpo. Para as sabotagens 1 a 4 e 28 da revisão, escreva o teste que cai. Migração não é problema: a tabela ainda não existe em ambiente nenhum.

Você edita `apps/backend/assistance`, `packages/assistance-persistence`, `packages/inference`, `packages/contracts` se o contrato pedir, `infra/terraform` no que M4 e B5 pedem e `docs`. O painel (`apps/frontend`) é de outra pessoa: mudança de contrato que o afete vai no retorno, com o tipo exato.

Retorno: `../retornos/backend-276-revisao.md`, com uma tabela achado por achado (o que mudou, arquivo e linha, teste que prova, sabotagem de uma linha pronta para eu rodar), as decisões, os comandos do Gradle e o que não foi testado.
