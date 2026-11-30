package com.uso.combustivel.dominio

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale

enum class MotivoErro {
    CABECALHO_INVALIDO,
    DATA_INVALIDA,
    ODOMETRO_INVALIDO,
    COMBUSTIVEL_INVALIDO,
    LITROS_INVALIDOS,
    VALOR_INVALIDO,
    TANQUE_INVALIDO,
    PAGAMENTO_INVALIDO,
}

/** [linha] é o número da linha no arquivo (1 = cabeçalho). */
data class ErroLinha(val linha: Int, val motivo: MotivoErro)

data class ResultadoImportacao(
    val abastecimentos: List<Abastecimento>,
    val erros: List<ErroLinha>,
)

/**
 * Importação e exportação em CSV (vírgula como separador, ponto nos decimais).
 *
 * Colunas reconhecidas na importação (o cabeçalho diz quais existem, a ordem não importa):
 * - data_hora ou data (aaaa-mm-dd, com ou sem hora; sem hora vira 12:00)
 * - odometro_km, combustivel, litros
 * - valor_pago ou valor_total (os dois são o valor pago, já com desconto)
 * - valor_bruto (opcional: total na bomba, antes do desconto)
 * - tanque_cheio (1/0, sim/não; se a coluna não existir, vale 1)
 * - posto, pagamento, latitude, longitude (opcionais)
 * Colunas desconhecidas (como media_drivvo_km_l) são ignoradas.
 */
object Csv {
    const val CABECALHO =
        "data_hora,odometro_km,combustivel,litros,valor_pago,valor_bruto,tanque_cheio,posto,pagamento,latitude,longitude"

    fun exportar(lista: List<Abastecimento>): String {
        val sb = StringBuilder(CABECALHO).append('\n')
        for (a in ordenar(lista)) {
            val campos = listOf(
                a.dataHora.withNano(0).toString(),
                a.odometroKm.toString(),
                a.combustivel.name,
                BigDecimal.valueOf(a.litrosMl.toLong(), 3).stripTrailingZeros().toPlainString(),
                BigDecimal.valueOf(a.valorPagoCentavos, 2).toPlainString(),
                a.valorBrutoCentavos?.let { BigDecimal.valueOf(it, 2).toPlainString() } ?: "",
                if (a.tanqueCheio) "1" else "0",
                a.posto ?: "",
                a.formaPagamento?.name ?: "",
                a.latitude?.toString() ?: "",
                a.longitude?.toString() ?: "",
            )
            sb.append(campos.joinToString(",") { escapar(it) }).append('\n')
        }
        return sb.toString()
    }

    fun importar(texto: String): ResultadoImportacao {
        val linhas = texto.removePrefix("﻿").lines()
        val indiceCabecalho = linhas.indexOfFirst { it.isNotBlank() }
        if (indiceCabecalho < 0) {
            return ResultadoImportacao(emptyList(), listOf(ErroLinha(1, MotivoErro.CABECALHO_INVALIDO)))
        }
        val nomes = dividirLinha(linhas[indiceCabecalho]).map { it.trim().lowercase(Locale.ROOT) }
        fun coluna(vararg candidatos: String): Int? =
            candidatos.firstNotNullOfOrNull { nome -> nomes.indexOf(nome).takeIf { it >= 0 } }

        val colData = coluna("data_hora", "data")
        val colOdometro = coluna("odometro_km", "odometro")
        val colCombustivel = coluna("combustivel")
        val colLitros = coluna("litros")
        val colPago = coluna("valor_pago", "valor_total")
        val colBruto = coluna("valor_bruto")
        val colCheio = coluna("tanque_cheio")
        val colPosto = coluna("posto")
        val colPagamento = coluna("pagamento")
        val colLatitude = coluna("latitude")
        val colLongitude = coluna("longitude")

        if (colData == null || colOdometro == null || colCombustivel == null || colLitros == null || colPago == null) {
            return ResultadoImportacao(emptyList(), listOf(ErroLinha(indiceCabecalho + 1, MotivoErro.CABECALHO_INVALIDO)))
        }

        val abastecimentos = mutableListOf<Abastecimento>()
        val erros = mutableListOf<ErroLinha>()
        for (i in indiceCabecalho + 1 until linhas.size) {
            if (linhas[i].isBlank()) continue
            val c = dividirLinha(linhas[i])
            fun campo(coluna: Int?): String =
                if (coluna == null || coluna >= c.size) "" else c[coluna].trim()
            try {
                val dataHora = lerDataHora(campo(colData)) ?: throw ErroCsv(MotivoErro.DATA_INVALIDA)
                val odometro = campo(colOdometro).toIntOrNull()?.takeIf { it > 0 }
                    ?: throw ErroCsv(MotivoErro.ODOMETRO_INVALIDO)
                val combustivel = Combustivel.deTexto(campo(colCombustivel))
                    ?: throw ErroCsv(MotivoErro.COMBUSTIVEL_INVALIDO)
                val litros = lerDecimal(campo(colLitros))?.takeIf { it.signum() > 0 }
                    ?: throw ErroCsv(MotivoErro.LITROS_INVALIDOS)
                val pago = lerDecimal(campo(colPago))?.takeIf { it.signum() > 0 }
                    ?: throw ErroCsv(MotivoErro.VALOR_INVALIDO)
                val textoBruto = campo(colBruto)
                val bruto = if (textoBruto.isEmpty()) null else
                    (lerDecimal(textoBruto)?.takeIf { it.signum() > 0 } ?: throw ErroCsv(MotivoErro.VALOR_INVALIDO))
                val textoCheio = campo(colCheio)
                val cheio = if (colCheio == null || textoCheio.isEmpty()) true else
                    (lerSimNao(textoCheio) ?: throw ErroCsv(MotivoErro.TANQUE_INVALIDO))
                val textoPagamento = campo(colPagamento)
                val pagamento = if (textoPagamento.isEmpty()) null else
                    (FormaPagamento.deTexto(textoPagamento) ?: throw ErroCsv(MotivoErro.PAGAMENTO_INVALIDO))

                abastecimentos.add(
                    Abastecimento(
                        dataHora = dataHora,
                        odometroKm = odometro,
                        combustivel = combustivel,
                        litrosMl = litros.movePointRight(3).setScale(0, RoundingMode.HALF_UP).toInt(),
                        valorPagoCentavos = pago.movePointRight(2).setScale(0, RoundingMode.HALF_UP).toLong(),
                        valorBrutoCentavos = bruto?.movePointRight(2)?.setScale(0, RoundingMode.HALF_UP)?.toLong(),
                        tanqueCheio = cheio,
                        posto = campo(colPosto).ifEmpty { null },
                        formaPagamento = pagamento,
                        latitude = campo(colLatitude).toDoubleOrNull(),
                        longitude = campo(colLongitude).toDoubleOrNull(),
                    )
                )
            } catch (e: ErroCsv) {
                erros.add(ErroLinha(i + 1, e.motivo))
            }
        }
        return ResultadoImportacao(abastecimentos, erros)
    }

    private class ErroCsv(val motivo: MotivoErro) : Exception()

    private fun lerDataHora(texto: String): LocalDateTime? {
        if (texto.isEmpty()) return null
        return try {
            LocalDateTime.parse(texto.replace(' ', 'T'))
        } catch (e: Exception) {
            try {
                LocalDate.parse(texto).atTime(12, 0)
            } catch (e2: Exception) {
                null
            }
        }
    }

    /** Aceita "49.17", "49,17", "R$ 1.234,56". */
    private fun lerDecimal(texto: String): BigDecimal? {
        var t = texto.replace("R$", "").replace(" ", "")
        if (t.isEmpty()) return null
        if (t.contains(',')) {
            t = if (t.contains('.')) t.replace(".", "").replace(',', '.') else t.replace(',', '.')
        }
        return t.toBigDecimalOrNull()
    }

    private fun lerSimNao(texto: String): Boolean? = when (texto.trim().lowercase(Locale.ROOT)) {
        "1", "true", "sim", "s" -> true
        "0", "false", "nao", "não", "n" -> false
        else -> null
    }

    private fun escapar(campo: String): String =
        if (campo.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + campo.replace("\"", "\"\"") + "\""
        } else {
            campo
        }

    /** Divide uma linha em campos, respeitando aspas ("a,b" é um campo só; "" dentro de aspas é uma aspa). */
    fun dividirLinha(linha: String): List<String> {
        val campos = mutableListOf<String>()
        val atual = StringBuilder()
        var entreAspas = false
        var i = 0
        while (i < linha.length) {
            val ch = linha[i]
            when {
                entreAspas && ch == '"' && i + 1 < linha.length && linha[i + 1] == '"' -> {
                    atual.append('"')
                    i++
                }
                ch == '"' -> entreAspas = !entreAspas
                ch == ',' && !entreAspas -> {
                    campos.add(atual.toString())
                    atual.setLength(0)
                }
                else -> atual.append(ch)
            }
            i++
        }
        campos.add(atual.toString())
        return campos
    }
}
