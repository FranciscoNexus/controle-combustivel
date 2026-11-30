# Bordo

Aplicativo Android para controlar o consumo de combustível: lançar cada abastecimento (odômetro, litros, preço, tanque cheio ou parcial, etanol ou gasolina) e ver km/L, R$/litro e R$/km.

Feito para carros sem computador de bordo. Idioma: português do Brasil.

## Estado atual

Fase 1 (fundação), passo 0 (nome Bordo e ícone) e fase 2 (banco Room, motor de cálculo, importar/exportar CSV e testes com o histórico do Drivvo) concluídos.

Fase 3 (telas em Jetpack Compose) em andamento: 3A (tema Material 3, navegação, targetSdk 35, schema do Room e Flow), 3B (tela Abastecer com dois-de-três, posto por localização e data/hora) e 3C (Histórico com editar, excluir e desfazer) prontas. Falta 3D (Início com indicadores e gráfico mensal). Hoje a aba Início tem o resumo e os botões de importar, exportar e apagar.

Depois: leitura de cupom pela câmera, extras (gráfico, etanol × gasolina) e, no futuro, leitura do carro por OBD2.

## Como baixar o APK de teste

1. No GitHub, abra a aba **Actions** e toque na execução mais recente (marcada em verde).
2. Role até **Artifacts** e toque em **MeuCombustivel-APK**. Baixa um `.zip`.
3. Extraia o `.zip` e instale o `.apk` (o Android pede para permitir "instalar apps desconhecidos").

## Assinatura

O APK é assinado com uma chave fixa, lida dos Secrets do repositório: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` e `KEY_PASSWORD`. Com a mesma chave, cada novo APK atualiza o anterior sem apagar os dados. Guarde o arquivo `.jks` em um lugar seguro: se perdê-lo, será preciso desinstalar o app para instalar uma versão assinada com outra chave.

## Estrutura

```
app/src/main/java/com/uso/combustivel/   código Kotlin
app/src/main/res/values/strings.xml      todos os textos (pt-BR)
.github/workflows/build.yml              build automático no GitHub Actions
```
