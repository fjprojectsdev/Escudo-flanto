# Segurança e privacidade

## Desenho

- O app não pede permissão de internet e não fala com servidor nenhum.
- Regras, listas e histórico ficam só no aparelho
  (`SharedPreferences`, `allowBackup=false`).
- Nenhum segredo, keystore, senha ou número pessoal faz parte deste
  repositório. Números em testes e comentários são fictícios.

## Relatar uma falha

Se você encontrar uma forma de uma ligação bloqueada tocar, vibrar ou
deixar notificação, ou de um contato salvo ser bloqueado:

1. Não abra issue pública com número de telefone de verdade.
2. Descreva o caso com número fictício (`90000-000x`), fabricante do
   aparelho, versão do Android e o que o diagnóstico da tela inicial
   mostrava (papel de triagem, telefone padrão, última decisão).
3. Se preferir, abra a issue só com a descrição do comportamento e peça
   um canal privado para os detalhes.

Falha de privacidade (dado saindo do aparelho) tem prioridade máxima.
