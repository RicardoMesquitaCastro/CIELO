# Verificação local antes de publicar

Execute os comandos Python 3 a partir da raiz do repositório. Se o executável se chamar `python3`, use esse nome nos comandos.

1. Revise os arquivos que pretende incluir e adicione cada caminho explicitamente.
2. Execute `python -B scripts/check_publication.py`. O script examina o conteúdo do índice do Git, inclusive arquivos já versionados. Alterações que ainda estão apenas na cópia de trabalho ficam fora da verificação.
3. Se houver um alerta, use o identificador opaco para localizar o item em ambiente autorizado. Ele corresponde aos primeiros 16 caracteres hexadecimais do SHA-256 do caminho relativo do Git em UTF-8, com barras e sem quebra de linha. Revise a categoria e a linha quando informada. Revise o contexto antes de classificar o item como credencial ou dado pessoal.
4. Execute `python -B -m unittest discover -s scripts -p test_check_publication.py` para testar o verificador. Revise a diferença preparada, os metadados previstos de autoria e os requisitos técnicos antes do commit.
5. Execute `python -B scripts/check_publication.py --tree HEAD` para verificar a árvore do commit selecionado. Antes de publicar, revise também seus ancestrais, as referências que pretende disponibilizar, o licenciamento e as evidências exigidas pela avaliação.

O código de saída é 0 quando a verificação termina sem alertas, 1 quando há achados e 2 quando a inspeção está incompleta. O script não usa a rede nem envia conteúdo para fora do repositório. A saída contém categorias, linhas quando disponíveis, identificadores opacos e totais.

Mantenha relatórios de auditoria e material privado fora do índice. Arquivos de ambiente de exemplo devem usar identificadores genéricos, dados sintéticos e referências a variáveis. Se aparecer uma credencial real, interrompa a inspeção do artefato, preserve a evidência e acione a pessoa responsável pela revogação ou rotação.

O verificador procura padrões conhecidos. Segredos codificados, compactados ou divididos entre arquivos, anexos, histórico, metadados de autoria e combinações de informações podem exigir revisão própria. Arquivos grandes e entradas especiais exigem revisão manual. O resultado local não estabelece a visibilidade anterior nem elimina cópias existentes.

Preserve os prompts, as especificações, as decisões técnicas e a declaração de uso de IA exigidos pelo desafio. Revise em conjunto instruções, exemplos, código e testes para reduzir a exposição de dados dispensáveis à avaliação. Consulte a pessoa responsável pela informação antes de divulgar material confidencial ou de titularidade incerta.
