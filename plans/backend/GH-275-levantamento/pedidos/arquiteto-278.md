# Pedido ao arquiteto: desenho de "Descrever processo" (parte 3, #278)

Valem as `regras-comuns.md` desta pasta. Worktree `GH-276`, que já junta a base da IA (#276) e a simulação (#353). Leia o plano `../../GH-275-partes/03-descrever-processo.md`, a issue #278 (`gh issue view 278`, só leitura), o ADR 0065, o `desenho-base-api.md`, o `desenho-adaptadores.md` (casos da avaliação) e as entradas 78, 99, 101 e 106 a 108 do `GH-275-relatorio-de-decisoes.md`.

## O que já foi decidido e não se reabre

- O desenho aparece aos poucos: a cada parte entregue entram o bloco, a ligação e o parâmetro dela, à vista da pessoa. Nunca o fluxo inteiro de uma vez.
- Pausar congela só a exibição; parar oferece "ficar com o que existe".
- Nada é gravado sem o comando da pessoa, e aplicar é um passo só do histórico.
- O núcleo usa o `process-graph`; a Convergência entra; a edição do bloco existente mostra antes e depois.
- Os testes usam o adaptador determinístico. Nenhum passo depende das chaves dos fornecedores.

## O que entregar

1. `../levantamento-editor.md` (passo 3.1): formato do documento, identificadores, portas, propriedade desconhecida, histórico, revisão e contador local, com `arquivo:linha`.
2. `../desenho-descrever-processo.md`:
   - o contrato do serviço: caso de uso, perguntas de lacuna, operações e origem de cada bloco, e o que muda no OpenAPI, na tabela e na mensagem;
   - o painel: da sequência de partes ao desenho, a posição de cada bloco que chega (sem mover o que já está à vista), foco, leitor de tela e movimento reduzido;
   - aplicar, desfazer, aceitar em parte, resposta obsoleta, duas abas e responsável pendente;
   - segurança: instrução embutida no texto, permissão e limites;
   - observabilidade por camada: o que a base já registra e o que se escreve;
   - o caso de referência e os casos de teste, por critério de aceite da #278;
   - os passos por papel, cada um com lista exclusiva de arquivos, vermelho antes do verde, e o que pode andar ao mesmo tempo.
3. Para cada escolha: as opções, a escolhida e o motivo, com a fonte.

Só leitura no código: você escreve apenas esses dois arquivos e o retorno `../retornos/arquiteto-278.md`, com até 60 linhas e as questões que ficaram. Nenhuma questão trava: escolha a opção mais robusta e siga.
