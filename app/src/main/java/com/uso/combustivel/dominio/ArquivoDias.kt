package com.uso.combustivel.dominio

import java.time.LocalDate
import java.util.Locale

/**
 * Resumo por dia guardado: as leituras detalhadas são apagadas depois de 30 dias, mas o resumo bruto de cada dia
 * (km, ar que passou pelo motor, tempo parado...) fica num texto pequeno. Parte pura (sem Android), testada.
 *
 * Guarda o valor BRUTO (antes do ajuste): quando o fator for aprendido, ele vale para todos os dias.
 */

/** Um dia com um combustível. [completo] = o dia terminou e as leituras detalhadas cobriam o dia inteiro. */
data class DiaGuardado(val resumo: ResumoDia, val completo: Boolean)

/** Dias guardados por mais tempo que isto são esquecidos (para o texto não crescer sem fim). */
const val DIAS_GUARDADOS_MAX = 400L

/** Uma linha por dia e combustível: "D|2026-12-09|ETANOL|1|amostras|segundos|km|arG|segParado|arGParado|velMax". */
fun formatarDiasGuardados(lista: List<DiaGuardado>): String =
    lista.sortedWith(compareBy({ it.resumo.dia }, { it.resumo.familia })).joinToString("\n") {
        val a = it.resumo.acum
        String.format(
            Locale.US, "D|%s|%s|%d|%d|%.1f|%.4f|%.2f|%.1f|%.2f|%.1f",
            it.resumo.dia, it.resumo.familia.name, if (it.completo) 1 else 0,
            a.amostras, a.segundos, a.km, a.arG, a.segundosParado, a.arGParado, a.velMaxKmh,
        )
    }

fun lerDiasGuardados(texto: String?): List<DiaGuardado> =
    texto.orEmpty().lines().mapNotNull { linha ->
        val p = linha.trim().split("|")
        if (p.size != 11 || p[0] != "D") return@mapNotNull null
        val dia = try { LocalDate.parse(p[1]) } catch (e: Exception) { return@mapNotNull null }
        val familia = Familia.values().firstOrNull { it.name == p[2] } ?: return@mapNotNull null
        val completo = when (p[3]) { "1" -> true; "0" -> false; else -> return@mapNotNull null }
        val amostras = p[4].toIntOrNull() ?: return@mapNotNull null
        val numeros = p.subList(5, 11).map { it.toDoubleOrNull() ?: return@mapNotNull null }
        if (numeros.any { it < 0.0 }) return@mapNotNull null
        DiaGuardado(
            ResumoDia(
                dia, familia,
                Acumulado(
                    amostras = amostras, segundos = numeros[0], km = numeros[1], arG = numeros[2],
                    segundosParado = numeros[3], arGParado = numeros[4], velMaxKmh = numeros[5],
                ),
            ),
            completo,
        )
    }

/**
 * Junta o que já estava guardado com o que acabou de ser calculado pelas leituras detalhadas.
 *
 * - [primeiroDiaCompleto]: primeiro dia que as leituras detalhadas ainda cobrem do começo ao fim.
 * - Dia calculado a partir de [primeiroDiaCompleto]: vale o cálculo novo (troca tudo o que havia do dia).
 * - Dia mais antigo (cobertura parcial, as leituras do começo dele já foram apagadas): fica o que já estava guardado;
 *   só entra o parcial se não havia nada.
 * - Só é marcado como completo o dia que já terminou ([hoje] não é completo) e cobre o dia inteiro.
 */
fun mesclarDiasGuardados(
    guardados: List<DiaGuardado>,
    calculados: List<ResumoDia>,
    hoje: LocalDate,
    primeiroDiaCompleto: LocalDate,
): List<DiaGuardado> {
    val resultado = guardados.toMutableList()
    for ((dia, doDia) in calculados.groupBy { it.dia }) {
        val jaGuardado = resultado.any { it.resumo.dia == dia }
        val autoridade = dia >= primeiroDiaCompleto
        if (!autoridade && jaGuardado) continue
        resultado.removeAll { it.resumo.dia == dia }
        val completo = autoridade && dia < hoje
        doDia.forEach { resultado += DiaGuardado(it, completo) }
    }
    val limite = hoje.minusDays(DIAS_GUARDADOS_MAX)
    return resultado.filter { it.resumo.dia >= limite }
        .sortedWith(compareBy({ it.resumo.dia }, { it.resumo.familia }))
}

/** Último dia já guardado como completo (as leituras dele não precisam ser calculadas de novo). */
fun ultimoDiaCompleto(guardados: List<DiaGuardado>): LocalDate? =
    guardados.filter { it.completo }.maxOfOrNull { it.resumo.dia }
