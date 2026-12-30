# Pedido ao qa: os cinco serviços dizem o que o acesso respondeu (passo 3)

Leia antes `acesso-regras.md`, `regras-comuns.md` e, no `desenho-acesso.md`, as seções 4.1, 4.2, 6 e 7 (passo 3).

## O problema

Os cinco `AccessGrants` (`board`, `integration`, `process`, `run`, `task`) trocam qualquer falha do `access` por `IllegalStateException`, e a pessoa vê `500` quando a sessão venceu, quando foi desativada ou quando o `access` está fora do ar.

## O que entregar

Testes que nascem vermelhos, na asserção, para a tabela da seção 4.1:

- em `packages/rest-errors`, a tradução de cada linha da tabela, inclusive corpo ilegível, conexão recusada e prazo estourado; o corpo da resposta no formato do contrato, com `requestId`;
- em cada um dos cinco serviços, ao menos uma recusa (`401`), uma pessoa inativa (`403` com o `code` do `access`) e uma indisponibilidade (`503 access_unavailable`), pela REST, com o `access` falso que o serviço já usa nos testes;
- a repetição da #332 não muda: a pergunta sem resposta é feita de novo antes do `503`, e a recusa não é repetida;
- a medida e o log da seção 6: uma linha por falha, sem token nem corpo do pedido.

O que a seção 4.2 diz dos consumidores de fila também entra, no que for do passo 3.

## Limites, e por quê

- Só testes: `packages/rest-errors/src/test`, `packages/outbox/src/test` e `src/test` dos cinco serviços. Um backend trabalha agora em `apps/backend/access/core/src/main` e `apps/backend/access/src/main`.
- Se o teste precisar de um tipo que ainda não existe, prove pelo que já existe (a resposta REST); se for impossível, diga no retorno qual assinatura propõe, sem criá-la.
- Gradle quem roda é quem orquestra.
- O desenho marca pontos como "não conferido" (como cada serviço registra o `CommonErrorMapper`; se o `/me` chega ao `404`): confira no código e diga o que achou, com arquivo e linha.

## Retorno

`../retornos/acesso-qa-3.md`: os testes, um por linha, com o que devem dar hoje (vermelho ou verde) e por quê; o comando Gradle para rodá-los; a troca de código que derruba cada proteção; as decisões com opções, escolhida e porquê.
