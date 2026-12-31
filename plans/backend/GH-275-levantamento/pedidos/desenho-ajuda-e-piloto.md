# Pedido D6: desenho das partes 6 e 7 (#281 e #282, arquiteto)

Leia inteiros: `regras-comuns.md`; `../../GH-275-partes/06-ajuda-no-cartao-e-na-tarefa.md` e `07-piloto-e-reversao.md`; o ADR 0065; `../desenho-descrever-processo.md` (modelo de formato e recurso existente); as entradas 25, 99, 101, 104 a 106 e 109 a 122 de `../../GH-275-relatorio-de-decisoes.md`; e os `AGENTS.md` de `apps/backend/run`, `task`, `board`, `assistance` e do painel. Confira tudo no código desta worktree, com arquivo e linha.

## Entregar

`../desenho-ajuda-e-piloto.md`, com:

1. O que já existe e se reaproveita: linha do tempo do `run`, versão e definição executada, dados de cada etapa, leitura da tarefa, formulário da tarefa, porta de inferência, permissões e o desligamento por espaço.
2. "Explicar caminho": montado só com registros, **sem modelo** (decisão do mantenedor, 29/12/2026). Quem monta (serviço, e qual) e por quê; o formato da resposta com as referências, as limitações e o que a pessoa não pode ler; etapa repetida, subprocesso, decisão com erro e candidato.
3. "Ajudar a preencher": intenção nova, contexto refeito no servidor com o que a pessoa pode ler, trechos usados, "Inserir no formulário" com confirmação, releitura de permissão e estado antes do envio, injeção de instrução no texto do cartão.
4. "Propor ajuste no processo": como abre o rascunho com a sugestão localizada (usa a parte 4, que outro arquiteto desenha em `../desenho-regras-e-teste.md`; combine só pela interface).
5. Parte 7: o que é código (desligar no servidor e no painel, invalidar as pendentes, `agent_operators` ausente igual a desligada, e2e das duas situações, medidas) e o que só pessoas fazem (roteiro, com o que preencher). Separe com clareza.
6. Resposta por partes, permissão por rota, o que vai e o que não vai ao modelo, observabilidade por camada, convivência e como voltar atrás.
7. Passos de construção em TDD, cada um com lista exclusiva de arquivos, papel, pronto quando, e o que pode andar em paralelo.
8. Decisões, cada uma com opções, o que ganha e perde, a escolhida (a de maior maturidade) e a fonte. O que só o mantenedor define vai separado, com a recomendada adotada.

Retorno: o próprio desenho; na mensagem, até 40 linhas com o caminho, as decisões em uma linha cada e o que não foi conferido.
