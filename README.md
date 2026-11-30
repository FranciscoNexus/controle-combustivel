# Bordo

Aplicativo Android para controlar o consumo de combustível: lançar cada abastecimento (odômetro, litros, preço, tanque cheio ou parcial, etanol ou gasolina) e ver km/L, R$/litro e R$/km.

Feito para carros sem computador de bordo. Idioma: português do Brasil.

## Estado atual

Fase 1 (fundação) e passo 0 (nome Bordo e ícone) concluídos. Fase 2 (dados e cálculos): banco Room, motor de cálculo (trechos entre tanques cheios, desconto, média por combustível), importar/exportar CSV e testes automáticos com o histórico do Drivvo. A tela ainda é provisória (importar, exportar e ver o resumo). A tela de lançamento ainda é provisória.

Próximas fases: banco de dados com histórico, telas novas, extras (backup CSV, gráfico, etanol × gasolina) e, no futuro, leitura do carro por OBD2.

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
