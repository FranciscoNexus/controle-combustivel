package com.uso.combustivel.dominio

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Locale

/**
 * Consumo calculado pelo OBD2 (Etapa 2). Parte "pura" (sem Android), toda testada.
 *
 * O Prisma não informa o consumo pronto (PID 5E). Então ele é CALCULADO pela massa de ar que entra no motor (MAF):
 * combustível (g) = ar (g) ÷ relação ar/combustível; litros = gramas ÷ densidade. Depois o resultado é AJUSTADO
 * com os tanques cheios reais: cada tanque cheio com gravação suficiente gera um fator (estimado ÷ real).
 */

/** Uma leitura gravada, só com o que a conta de consumo usa. O Room preenche pelo nome das colunas. */
data class AmostraConsumo(
    val instanteMs: Long,
    val velocidadeKmh: Double?,
    val mafGs: Double?,
)

object Combustao {
    /** Entre duas leituras seguidas, mais que isto é "buraco" (desconectou, reconectou...): não conta. */
    const val LACUNA_MAX_S = 6.0

    /** Mesmo limite do filtro de leituras inválidas de velocidade. */
    const val VELOCIDADE_MAX_KMH = 200.0

    /** Etanol hidratado ~8,7; gasolina brasileira com ~27% de etanol ~12,5. */
    fun relacaoArCombustivel(familia: Familia): Double = when (familia) {
        Familia.ETANOL -> 8.7
        Familia.GASOLINA -> 12.5
    }

    fun densidadeGramasPorLitro(familia: Familia): Double = when (familia) {
        Familia.ETANOL -> 809.0
        Familia.GASOLINA -> 754.0
    }

    /** Litros estimados a partir da massa de ar (g). [fator] é o ajuste aprendido com os tanques cheios. */
    fun litros(arG: Double, familia: Familia, fator: Double = 1.0): Double =
        arG / relacaoArCombustivel(familia) / densidadeGramasPorLitro(familia) * fator
}

/** Soma de um período de gravação. */
data class Acumulado(
    val amostras: Int = 0,
    val segundos: Double = 0.0,
    val km: Double = 0.0,
    /** Massa de ar que passou pelo motor (g). */
    val arG: Double = 0.0,
    val segundosParado: Double = 0.0,
    val arGParado: Double = 0.0,
    val velMaxKmh: Double = 0.0,
) {
    operator fun plus(o: Acumulado) = Acumulado(
        amostras = amostras + o.amostras,
        segundos = segundos + o.segundos,
        km = km + o.km,
        arG = arG + o.arG,
        segundosParado = segundosParado + o.segundosParado,
        arGParado = arGParado + o.arGParado,
        velMaxKmh = maxOf(velMaxKmh, o.velMaxKmh),
    )

    fun litros(familia: Familia, fator: Double = 1.0): Double = Combustao.litros(arG, familia, fator)

    /** km/L estimado, ou null se rodou pouco para a conta fazer sentido. */
    fun kmPorLitro(familia: Familia, fator: Double = 1.0): Double? {
        val l = litros(familia, fator)
        return if (km >= KM_MINIMO && l > 0.0) km / l else null
    }

    /** Fração do tempo gravado com o carro parado (velocidade 0). */
    val fracaoTempoParado: Double get() = if (segundos > 0.0) segundosParado / segundos else 0.0

    /** Fração do combustível gasto com o carro parado (marcha lenta). */
    val fracaoArParado: Double get() = if (arG > 0.0) arGParado / arG else 0.0

    companion object {
        const val KM_MINIMO = 0.3
    }
}

/** Um passo: a leitura [a] vale até o instante da próxima. Sem MAF, buraco grande ou tempo inválido: não conta. */
private fun passo(a: AmostraConsumo, proximoMs: Long): Acumulado {
    val dt = (proximoMs - a.instanteMs) / 1000.0
    if (dt <= 0.0 || dt > Combustao.LACUNA_MAX_S) return Acumulado()
    val maf = a.mafGs?.takeIf { it >= 0.0 } ?: return Acumulado()
    val v = a.velocidadeKmh?.takeIf { it in 0.0..Combustao.VELOCIDADE_MAX_KMH }
    val parado = v != null && v == 0.0
    return Acumulado(
        segundos = dt,
        km = (v ?: 0.0) * dt / 3600.0,
        arG = maf * dt,
        segundosParado = if (parado) dt else 0.0,
        arGParado = if (parado) maf * dt else 0.0,
        velMaxKmh = v ?: 0.0,
    )
}

/** Soma uma lista de leituras (em ordem de tempo). */
fun acumular(amostras: List<AmostraConsumo>): Acumulado {
    var r = Acumulado(amostras = amostras.size)
    for (i in 0 until amostras.size - 1) r += passo(amostras[i], amostras[i + 1].instanteMs)
    return r
}

/** Que combustível estava no tanque em cada instante: o do último abastecimento até ali. */
class LinhaDoCombustivel(abastecimentos: List<Abastecimento>, zona: ZoneId) {
    private val pontos: List<Pair<Long, Familia>> = abastecimentos
        .map { it.dataHora.atZone(zona).toInstant().toEpochMilli() to it.combustivel.familia }
        .sortedBy { it.first }

    fun familiaEm(instanteMs: Long): Familia {
        if (pontos.isEmpty()) return Familia.ETANOL
        var f = pontos.first().second
        for ((t, familia) in pontos) {
            if (t <= instanteMs) f = familia else break
        }
        return f
    }
}

/** O que foi gravado num dia com um combustível. */
data class ResumoDia(val dia: LocalDate, val familia: Familia, val acum: Acumulado)

/** Agrupa as leituras por dia (fuso do celular) e por combustível. Mais antigo primeiro. */
fun resumirPorDia(amostras: List<AmostraConsumo>, linha: LinhaDoCombustivel, zona: ZoneId): List<ResumoDia> {
    val mapa = LinkedHashMap<Pair<LocalDate, Familia>, Acumulado>()
    for (i in 0 until amostras.size - 1) {
        val a = amostras[i]
        val dia = Instant.ofEpochMilli(a.instanteMs).atZone(zona).toLocalDate()
        val chave = dia to linha.familiaEm(a.instanteMs)
        mapa[chave] = (mapa[chave] ?: Acumulado()) + passo(a, amostras[i + 1].instanteMs).copy(amostras = 1)
    }
    return mapa.map { (k, v) -> ResumoDia(k.first, k.second, v) }
        .sortedWith(compareBy({ it.dia }, { it.familia }))
}

// ------------------------------------------------------------------ comparação com o tanque cheio real

/** Só aprende com um tanque se pelo menos esta fração dos km foi gravada (senão o resto pode ser outro tipo de uso). */
const val COBERTURA_MINIMA = 0.20

/** ...e se pelo menos estes km foram gravados. */
const val KM_GRAVADOS_MINIMOS = 30.0

/** Fatores fora desta faixa indicam erro de dados e não são usados. */
val FAIXA_FATOR = 0.5..2.0

/** Um trecho entre dois tanques cheios: o real (abastecimentos) contra o estimado (OBD2). */
data class ComparacaoTanque(
    val inicio: LocalDateTime,
    val fim: LocalDateTime,
    /** Instante do abastecimento que fechou o trecho (identifica o tanque). */
    val fimMs: Long,
    /** Null se houve troca de etanol por gasolina no trecho (não aprende). */
    val familia: Familia?,
    val kmReais: Int,
    val litrosReais: Double,
    val mediaRealKmL: Double?,
    val kmGravados: Double,
    val segundosGravados: Double,
    val litrosEstimados: Double,
    /** km/L pelo cálculo bruto, sem ajuste. */
    val estimadoKmL: Double?,
    val cobertura: Double,
    /** estimado ÷ real. Multiplicado pelos litros estimados dá o litro real. */
    val fator: Double?,
)

fun compararTrecho(trecho: Trecho, resumos: List<ResumoDia>, fimMs: Long): ComparacaoTanque {
    val km = resumos.sumOf { it.acum.km }
    val segundos = resumos.sumOf { it.acum.segundos }
    val litrosEstimados = resumos.sumOf { it.acum.litros(it.familia) }
    val estimado = if (km >= Acumulado.KM_MINIMO && litrosEstimados > 0.0) km / litrosEstimados else null
    val media = trecho.mediaKmL
    return ComparacaoTanque(
        inicio = trecho.inicio.dataHora,
        fim = trecho.fim.dataHora,
        fimMs = fimMs,
        familia = trecho.familia,
        kmReais = trecho.kmRodados,
        litrosReais = trecho.litros,
        mediaRealKmL = media,
        kmGravados = km,
        segundosGravados = segundos,
        litrosEstimados = litrosEstimados,
        estimadoKmL = estimado,
        cobertura = if (trecho.kmRodados > 0) km / trecho.kmRodados else 0.0,
        fator = if (estimado != null && media != null && media > 0.0) estimado / media else null,
    )
}

/** O que um tanque cheio ensinou ao app. */
data class CalibracaoTanque(val fimMs: Long, val familia: Familia, val kmGravados: Double, val fator: Double)

/** Este tanque serve para calibrar? (sem mistura, gravação suficiente, fator plausível) */
fun calibracaoDe(c: ComparacaoTanque): CalibracaoTanque? {
    val familia = c.familia ?: return null
    val fator = c.fator ?: return null
    if (c.cobertura < COBERTURA_MINIMA || c.kmGravados < KM_GRAVADOS_MINIMOS || fator !in FAIXA_FATOR) return null
    return CalibracaoTanque(c.fimMs, familia, c.kmGravados, fator)
}

data class FatorAjuste(val valor: Double, val tanques: Int)

/** Média dos fatores da família, ponderada pelos km gravados. Null se nenhum tanque calibrou. */
fun fatorDaFamilia(familia: Familia, calibracoes: List<CalibracaoTanque>): FatorAjuste? {
    val c = calibracoes.filter { it.familia == familia && it.kmGravados > 0.0 }
    if (c.isEmpty()) return null
    val peso = c.sumOf { it.kmGravados }
    return FatorAjuste(c.sumOf { it.fator * it.kmGravados } / peso, c.size)
}

// ------------------------------------------------------------------ o que a tela mostra

/** O tanque em andamento: desde o último abastecimento com tanque cheio. */
data class TanqueAtual(val desde: LocalDateTime, val combustivel: Combustivel, val resumos: List<ResumoDia>)

data class RelatorioConsumo(
    val temAbastecimento: Boolean,
    val atual: TanqueAtual?,
    /** Mais recente primeiro; só trechos com alguma gravação. */
    val tanques: List<ComparacaoTanque>,
    /** Mais recente primeiro. */
    val dias: List<ResumoDia>,
    val fatores: Map<Familia, FatorAjuste>,
)

// ------------------------------------------------------------------ guardar o que foi aprendido

/** Texto simples, uma linha por tanque: "T|fimMs|FAMILIA|km|fator". Linhas ruins são ignoradas ao ler. */
fun formatarCalibracoes(lista: List<CalibracaoTanque>): String =
    lista.joinToString("\n") {
        String.format(Locale.US, "T|%d|%s|%.3f|%.5f", it.fimMs, it.familia.name, it.kmGravados, it.fator)
    }

fun lerCalibracoes(texto: String?): List<CalibracaoTanque> =
    texto.orEmpty().lines().mapNotNull { linha ->
        val p = linha.trim().split("|")
        if (p.size != 5 || p[0] != "T") return@mapNotNull null
        val fimMs = p[1].toLongOrNull() ?: return@mapNotNull null
        val familia = Familia.values().firstOrNull { it.name == p[2] } ?: return@mapNotNull null
        val km = p[3].toDoubleOrNull() ?: return@mapNotNull null
        val fator = p[4].toDoubleOrNull() ?: return@mapNotNull null
        if (fator !in FAIXA_FATOR || km <= 0.0) null else CalibracaoTanque(fimMs, familia, km, fator)
    }

// ------------------------------------------------------------------ texto para copiar

private val ptBR: Locale = Locale.forLanguageTag("pt-BR")

private fun n(v: Double?, casas: Int = 1): String =
    if (v == null) "—" else String.format(ptBR, "%.${casas}f", v)

private fun minutos(segundos: Double): String = "${Math.round(segundos / 60.0)} min"

private fun nomeFamilia(f: Familia?): String = when (f) {
    Familia.ETANOL -> "Etanol"
    Familia.GASOLINA -> "Gasolina"
    null -> "Misto"
}

private fun dh(d: LocalDateTime): String =
    String.format(ptBR, "%02d/%02d %02d:%02d", d.dayOfMonth, d.monthValue, d.hour, d.minute)

fun montarRelatorioConsumo(r: RelatorioConsumo, versaoApp: String, geradoEm: String): String = buildString {
    appendLine("RELATÓRIO DE CONSUMO OBD2 — BORDO $versaoApp")
    appendLine("Gerado em: $geradoEm")
    appendLine("Cálculo: MAF ÷ relação ar/combustível (etanol 8,7; gasolina 12,5); ajustado pelos tanques cheios reais.")
    appendLine(
        "Ajuste atual: " + Familia.values().joinToString(" | ") { f ->
            val a = r.fatores[f]
            nomeFamilia(f) + " " + if (a == null) "sem ajuste" else "×" + n(a.valor, 3) + " (${a.tanques} tanque(s))"
        },
    )
    appendLine()
    appendLine("TANQUE ATUAL")
    val atual = r.atual
    if (atual == null) {
        appendLine("  —")
    } else {
        val acum = atual.resumos.fold(Acumulado()) { s, d -> s + d.acum }
        val litros = atual.resumos.sumOf { it.acum.litros(it.familia, r.fatores[it.familia]?.valor ?: 1.0) }
        val litrosBrutos = atual.resumos.sumOf { it.acum.litros(it.familia) }
        appendLine(
            "  Desde ${dh(atual.desde)} (${nomeFamilia(atual.combustivel.familia)}): gravado ${n(acum.km)} km em ${minutos(acum.segundos)}" +
                " | litros estimados ${n(litros, 2)} (bruto ${n(litrosBrutos, 2)})" +
                " | estimado ${n(if (litros > 0.0 && acum.km >= Acumulado.KM_MINIMO) acum.km / litros else null)} km/L" +
                " | parado ${Math.round(acum.fracaoTempoParado * 100)}% do tempo, ${Math.round(acum.fracaoArParado * 100)}% do combustível",
        )
    }
    appendLine()
    appendLine("POR TANQUE CHEIO (mais recente primeiro)")
    if (r.tanques.isEmpty()) appendLine("  —")
    for (t in r.tanques) {
        appendLine(
            "  ${dh(t.inicio)} → ${dh(t.fim)} (${nomeFamilia(t.familia)}): real ${n(t.mediaRealKmL, 2)} km/L em ${t.kmReais} km, ${n(t.litrosReais, 2)} L" +
                " | gravado ${n(t.kmGravados)} km (${Math.round(t.cobertura * 100)}%), ${minutos(t.segundosGravados)}" +
                " | estimado bruto ${n(t.estimadoKmL, 2)} km/L, ${n(t.litrosEstimados, 2)} L" +
                " | fator ${n(t.fator, 3)}" + if (calibracaoDe(t) != null) " (calibra)" else " (não calibra)",
        )
    }
    appendLine()
    appendLine("POR DIA (mais recente primeiro)")
    if (r.dias.isEmpty()) appendLine("  —")
    for (d in r.dias) {
        val fator = r.fatores[d.familia]?.valor ?: 1.0
        appendLine(
            "  ${String.format(ptBR, "%02d/%02d", d.dia.dayOfMonth, d.dia.monthValue)} | ${nomeFamilia(d.familia)}" +
                " | ${n(d.acum.km)} km | ${minutos(d.acum.segundos)} | ${n(d.acum.litros(d.familia, fator), 2)} L" +
                " | ${n(d.acum.kmPorLitro(d.familia, fator))} km/L" +
                " | parado ${Math.round(d.acum.fracaoTempoParado * 100)}% do tempo, ${Math.round(d.acum.fracaoArParado * 100)}% do combustível" +
                " | vel. máx ${n(d.acum.velMaxKmh, 0)} km/h",
        )
    }
}
