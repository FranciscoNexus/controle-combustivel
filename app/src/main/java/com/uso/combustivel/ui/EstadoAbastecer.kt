package com.uso.combustivel.ui

import com.uso.combustivel.dominio.Abastecimento
import com.uso.combustivel.dominio.CampoPreco
import com.uso.combustivel.dominio.Combustivel
import com.uso.combustivel.dominio.FormaPagamento
import com.uso.combustivel.dominio.Numeros
import com.uso.combustivel.dominio.ValoresDigitados
import com.uso.combustivel.dominio.completarTres
import java.time.LocalDateTime

enum class StatusLocal {
    NENHUM, BUSCANDO, RECONHECIDO, NOVO, SEM_PERMISSAO, DESLIGADO, FALHOU, IMPRECISO
}

/** Tudo o que está digitado na tela Abastecer. Fica no ViewModel, então não some ao trocar de aba. */
data class EstadoAbastecer(
    val odometro: String = "",
    val combustivel: Combustivel? = null,
    val tanqueCheio: Boolean = true,
    val litros: String = "",
    val preco: String = "",
    val valor: String = "",
    val bruto: String = "",
    /** Os dois campos de preço editados por último (o terceiro é calculado). */
    val editados: List<CampoPreco> = emptyList(),
    /** Verdadeiro enquanto o preço por litro é só a sugestão do último abastecimento. */
    val precoAutomatico: Boolean = true,
    val dataHora: LocalDateTime = LocalDateTime.now(),
    /** Falso = usa o momento exato em que o abastecimento for salvo. */
    val dataHoraManual: Boolean = false,
    val posto: String = "",
    /** Verdadeiro quando o nome do posto veio do reconhecimento pela localização. */
    val postoReconhecido: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val statusLocal: StatusLocal = StatusLocal.NENHUM,
    val pagamento: FormaPagamento? = null,
    val salvando: Boolean = false,
) {
    val odometroKm: Int? get() = odometro.toIntOrNull()?.takeIf { it > 0 }
    val litrosMl: Int? get() = Numeros.lerLitrosMl(litros)
    val valorCentavos: Long? get() = Numeros.lerCentavos(valor)
    val brutoCentavos: Long? get() = Numeros.lerCentavos(bruto)

    /** O valor sem desconto, se informado, não pode ser menor que o pago. */
    val brutoInvalido: Boolean
        get() {
            val b = brutoCentavos ?: return false
            val v = valorCentavos ?: return false
            return b < v
        }

    val valido: Boolean
        get() = odometroKm != null && combustivel != null && litrosMl != null &&
            valorCentavos != null && !brutoInvalido

    /** Recalcula o terceiro campo de preço a partir dos dois editados por último. */
    fun recalculado(): EstadoAbastecer {
        val r = completarTres(ValoresDigitados(litros, preco, valor), editados)
        return copy(
            litros = r.valores.litros,
            preco = r.valores.preco,
            valor = r.valores.valor,
            precoAutomatico = if (r.calculado == CampoPreco.PRECO) false else precoAutomatico,
        )
    }

    /** Monta o abastecimento para salvar, ou null se faltar algo. */
    fun paraAbastecimento(agora: LocalDateTime): Abastecimento? {
        val odo = odometroKm ?: return null
        val comb = combustivel ?: return null
        val ml = litrosMl ?: return null
        val pago = valorCentavos ?: return null
        if (brutoInvalido) return null
        // A localização só vale quando o lançamento é "agora": em outro momento você pode estar em outro lugar.
        val usaLocal = !dataHoraManual
        return Abastecimento(
            dataHora = (if (dataHoraManual) dataHora else agora).withNano(0),
            odometroKm = odo,
            combustivel = comb,
            litrosMl = ml,
            valorPagoCentavos = pago,
            valorBrutoCentavos = brutoCentavos,
            tanqueCheio = tanqueCheio,
            posto = posto.trim().takeIf { it.isNotEmpty() },
            formaPagamento = pagamento,
            latitude = if (usaLocal) latitude else null,
            longitude = if (usaLocal) longitude else null,
        )
    }
}

enum class TipoResultado { MEDIA, PARCIAL, PONTO_DE_PARTIDA, SEM_MEDIA }

/** O que aparece no cartão fixo depois de salvar. */
data class ResultadoAbastecimento(
    val tipo: TipoResultado,
    val odometroKm: Int,
    val litros: Double,
    val valorPagoCentavos: Long,
    val precoLitroEfetivo: Double,
    val descontoCentavos: Long,
    val kmRodados: Int? = null,
    val litrosDoTrecho: Double? = null,
    val mediaKmL: Double? = null,
    val custoPorKm: Double? = null,
    val misto: Boolean = false,
)
