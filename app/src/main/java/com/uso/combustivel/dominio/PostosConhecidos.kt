package com.uso.combustivel.dominio

/** Postos que já foram identificados pelo CNPJ do cupom (só dígitos). O app aprende os outros quando você os nomeia. */
object PostosConhecidos {
    val porCnpj: Map<String, String> = mapOf(
        "29404716000217" to "Posto BCA Ipiranga (Pedro Taques)",
    )
}
