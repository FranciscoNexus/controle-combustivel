package com.uso.combustivel.obd2

import android.content.Context
import com.uso.combustivel.dados.BancoBordo
import com.uso.combustivel.dados.ObdBanco
import com.uso.combustivel.dados.Repositorio
import com.uso.combustivel.dominio.CalibracaoTanque
import com.uso.combustivel.dominio.ComparacaoTanque
import com.uso.combustivel.dominio.Familia
import com.uso.combustivel.dominio.LinhaDoCombustivel
import com.uso.combustivel.dominio.RelatorioConsumo
import com.uso.combustivel.dominio.TanqueAtual
import com.uso.combustivel.dominio.calcularTrechos
import com.uso.combustivel.dominio.calibracaoDe
import com.uso.combustivel.dominio.compararTrecho
import com.uso.combustivel.dominio.fatorDaFamilia
import com.uso.combustivel.dominio.formatarDiasGuardados
import com.uso.combustivel.dominio.lerDiasGuardados
import com.uso.combustivel.dominio.mesclarDiasGuardados
import com.uso.combustivel.dominio.ultimoDiaCompleto
import com.uso.combustivel.dominio.formatarCalibracoes
import com.uso.combustivel.dominio.lerCalibracoes
import com.uso.combustivel.dominio.ordenar
import com.uso.combustivel.dominio.resumirPorDia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Junta o que o app sabe: abastecimentos (bordo.db) e leituras do carro (bordo_obd.db), e monta o relatório
 * de consumo (tanque atual, comparação por tanque cheio, resumo por dia). Não liga nada: só lê o que já foi gravado.
 */
object CarregadorConsumo {
    private const val PREFS = "bordo_obd"
    private const val CHAVE_CALIBRACOES = "calibracoes_consumo"
    private const val CHAVE_DIAS = "dias_consumo"

    /** As leituras detalhadas são apagadas depois de 30 dias (ver MotorObd2.limparAntigas). */
    private const val DIAS_DE_DETALHE = 30L

    /** Quantos tanques cheios (trechos) recentes são comparados. */
    private const val TANQUES = 4

    /** Quantos dias aparecem no resumo por dia. */
    private const val DIAS = 14L

    private fun ms(d: LocalDateTime, zona: ZoneId): Long = d.atZone(zona).toInstant().toEpochMilli()

    suspend fun carregar(contexto: Context): RelatorioConsumo = withContext(Dispatchers.IO) {
        val zona = ZoneId.systemDefault()
        val agora = System.currentTimeMillis()
        val abastecimentos = Repositorio(BancoBordo.obter(contexto)).todos()
        val dao = ObdBanco.obter(contexto).dao()
        val linha = LinhaDoCombustivel(abastecimentos, zona)
        // As leituras detalhadas só existem nos últimos 30 dias; tanques mais antigos não são recalculados.
        val limiteDetalhe = java.time.LocalDate.now(zona).minusDays(30).atStartOfDay(zona).toInstant().toEpochMilli()

        val trechos = calcularTrechos(abastecimentos).filter { it.valido }

        // Comparação por tanque cheio (os mais recentes primeiro).
        val comparacoes = ArrayList<ComparacaoTanque>()
        for (t in trechos.takeLast(TANQUES).reversed()) {
            val ini = ms(t.inicio.dataHora, zona)
            val fim = ms(t.fim.dataHora, zona)
            val amostras = dao.amostrasConsumo(ini, fim)
            comparacoes += compararTrecho(t, resumirPorDia(amostras, linha, zona), fim)
        }

        // O que cada tanque ensinou fica guardado (sobrevive à limpeza das leituras de 30 dias).
        val prefs = contexto.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val fimsValidos = trechos.map { ms(it.fim.dataHora, zona) }.toSet()
        val calibracoes = LinkedHashMap<Long, CalibracaoTanque>()
        lerCalibracoes(prefs.getString(CHAVE_CALIBRACOES, null))
            .filter { it.fimMs in fimsValidos }
            .forEach { calibracoes[it.fimMs] = it }
        for (c in comparacoes) {
            if (ms(c.inicio, zona) < limiteDetalhe) continue // faltam leituras: não mexe no que já foi aprendido
            val nova = calibracaoDe(c)
            if (nova != null) calibracoes[c.fimMs] = nova else calibracoes.remove(c.fimMs)
        }
        prefs.edit().putString(CHAVE_CALIBRACOES, formatarCalibracoes(calibracoes.values.toList())).apply()
        val fatores = Familia.values().mapNotNull { f ->
            fatorDaFamilia(f, calibracoes.values.toList())?.let { f to it }
        }.toMap()

        // Tanque atual: desde o último abastecimento com tanque cheio.
        val ultimoCheio = ordenar(abastecimentos).lastOrNull { it.tanqueCheio }
        val atual = ultimoCheio?.let { cheio ->
            val amostras = dao.amostrasConsumo(ms(cheio.dataHora, zona), agora)
            TanqueAtual(cheio.dataHora, cheio.combustivel, resumirPorDia(amostras, linha, zona))
        }

        // Resumo por dia. Cada dia terminado é guardado (valor bruto) antes de as leituras detalhadas serem apagadas;
        // só o que ainda não foi guardado como completo é calculado de novo a partir das leituras.
        val hoje = java.time.LocalDate.now(zona)
        val purgaMs = agora - DIAS_DE_DETALHE * 24L * 60 * 60 * 1000
        val dataPurga = java.time.Instant.ofEpochMilli(purgaMs).atZone(zona).toLocalDate()
        val primeiroDiaCompleto =
            if (ms(dataPurga.atStartOfDay(), zona) >= purgaMs) dataPurga else dataPurga.plusDays(1)
        val guardados = lerDiasGuardados(prefs.getString(CHAVE_DIAS, null))
        val comecoDoCalculo = maxOf(dataPurga, ultimoDiaCompleto(guardados)?.plusDays(1) ?: dataPurga)
        val calculados = resumirPorDia(dao.amostrasConsumo(ms(comecoDoCalculo.atStartOfDay(), zona), agora), linha, zona)
        val todosOsDias = mesclarDiasGuardados(guardados, calculados, hoje, primeiroDiaCompleto)
        prefs.edit().putString(CHAVE_DIAS, formatarDiasGuardados(todosOsDias)).apply()
        val dias = todosOsDias.map { it.resumo }
            .filter { it.dia >= hoje.minusDays(DIAS - 1) }
            .sortedWith(compareByDescending<com.uso.combustivel.dominio.ResumoDia> { it.dia }.thenBy { it.familia })

        RelatorioConsumo(
            temAbastecimento = abastecimentos.isNotEmpty(),
            atual = atual,
            tanques = comparacoes.filter { it.kmGravados >= com.uso.combustivel.dominio.Acumulado.KM_MINIMO },
            dias = dias,
            fatores = fatores,
        )
    }
}
