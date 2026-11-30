package com.uso.combustivel.dados

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.uso.combustivel.dominio.Abastecimento
import com.uso.combustivel.dominio.Combustivel
import com.uso.combustivel.dominio.FormaPagamento
import java.time.LocalDateTime

/** Posto de combustível. Latitude e longitude servem para reconhecer o posto pela localização (fase 3). */
@Entity(tableName = "postos", indices = [Index(value = ["nome"], unique = true)])
data class PostoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nome: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val cnpj: String? = null,
)

/**
 * Linha da tabela de abastecimentos. Datas e enums ficam como texto (ISO e nome do enum),
 * dinheiro em centavos e litros em mililitros.
 */
@Entity(
    tableName = "abastecimentos",
    foreignKeys = [
        ForeignKey(
            entity = PostoEntity::class,
            parentColumns = ["id"],
            childColumns = ["postoId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("postoId"), Index("odometroKm")],
)
data class AbastecimentoEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dataHora: String,
    val odometroKm: Int,
    val combustivel: String,
    val litrosMl: Int,
    val valorPagoCentavos: Long,
    val valorBrutoCentavos: Long?,
    val tanqueCheio: Boolean,
    val postoId: Long?,
    val formaPagamento: String?,
    val latitude: Double?,
    val longitude: Double?,
)

fun AbastecimentoEntity.paraDominio(nomePosto: String?): Abastecimento = Abastecimento(
    id = id,
    dataHora = LocalDateTime.parse(dataHora),
    odometroKm = odometroKm,
    combustivel = Combustivel.valueOf(combustivel),
    litrosMl = litrosMl,
    valorPagoCentavos = valorPagoCentavos,
    valorBrutoCentavos = valorBrutoCentavos,
    tanqueCheio = tanqueCheio,
    posto = nomePosto,
    formaPagamento = formaPagamento?.let { FormaPagamento.valueOf(it) },
    latitude = latitude,
    longitude = longitude,
)

fun Abastecimento.paraEntidade(postoId: Long?): AbastecimentoEntity = AbastecimentoEntity(
    id = id,
    dataHora = dataHora.withNano(0).toString(),
    odometroKm = odometroKm,
    combustivel = combustivel.name,
    litrosMl = litrosMl,
    valorPagoCentavos = valorPagoCentavos,
    valorBrutoCentavos = valorBrutoCentavos,
    tanqueCheio = tanqueCheio,
    postoId = postoId,
    formaPagamento = formaPagamento?.name,
    latitude = latitude,
    longitude = longitude,
)
