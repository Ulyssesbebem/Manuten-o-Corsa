package com.ulysses.manutencao

/**
 * Plano de manutenção preventiva do Corsa Hatch/Sedan 2012 1.4 Econo.Flex
 * (manual do proprietário, Seção 13). Revisões a cada 10.000 km ou 1 ano.
 * Os textos abaixo são um resumo, não a transcrição do manual.
 */
class PlanoItem(
    val id: String,
    val nome: String,
    val km: Int, val meses: Int,
    val kmSevero: Int, val mesesSevero: Int,
    val quando: String,
    val nota: String = ""
)

object Plano {
    const val VERSAO = 2
    const val URL_MANUAL =
        "https://www.chevrolet.com.br/content/dam/chevrolet/south-america/brazil/portuguese/index/services/owner-manuals/05-pdf/corsa/manual-corsa-2012.pdf"

    val trocas = listOf(
        PlanoItem("oleo", "Óleo do motor", 10000, 12, 5000, 6,
            "10.000 km ou 12 meses", "Uso severo: 5.000 km ou 6 meses."),
        PlanoItem("filtro_oleo", "Filtro de óleo", 20000, 24, 10000, 12,
            "Na 1ª troca de óleo e depois a cada 2 trocas", "Ou seja, 20.000 km no uso normal e 10.000 km no severo."),
        PlanoItem("filtro_comb", "Filtro de combustível", 10000, 12, 10000, 12,
            "Em toda revisão (10.000 km ou 1 ano)", "É o filtro externo, fora do tanque."),
        PlanoItem("pre_filtro", "Pré-filtro de combustível (pescador)", 40000, 48, 40000, 48,
            "Duas vezes nas 10 revisões do plano", "Fica junto da bomba, dentro do tanque. Intervalo de 40.000 km conforme guias de proprietários; confira com a oficina."),
        PlanoItem("filtro_ar", "Filtro de ar do motor", 30000, 36, 30000, 36,
            "A cada 30.000 km (3ª, 6ª e 9ª revisões)", "Verificar e limpar nas revisões intermediárias. Em estrada de terra ou com muita poeira, trocar antes."),
        PlanoItem("filtro_cabine", "Filtro do ar-condicionado", 20000, 24, 20000, 24,
            "A cada 2 revisões (20.000 km)"),
        PlanoItem("velas", "Velas de ignição", 30000, 36, 30000, 36,
            "30.000, 60.000 e 90.000 km"),
        PlanoItem("correia_dentada", "Correia dentada", 50000, 60, 50000, 60,
            "50.000 e 100.000 km", "Inspeção nas revisões de 20.000 e 70.000 km. Se romper, pode danificar o motor."),
        PlanoItem("tensor", "Tensor da correia dentada", 50000, 60, 50000, 60,
            "Junto com a correia dentada", "O manual pede inspeção; na prática as oficinas trocam junto com a correia."),
        PlanoItem("correia_alt", "Correia do alternador", 50000, 60, 50000, 60,
            "Duas vezes nas 10 revisões", "No manual aparece como \"correias de acessórios\"; nas outras revisões, só verificar."),
        PlanoItem("fluido_freio", "Fluido de freio", 0, 24, 0, 24,
            "A cada 2 anos, obrigatório", "DOT 4. O fluido absorve umidade com o tempo, por isso a troca é por prazo."),
        PlanoItem("arrefecimento", "Líquido de arrefecimento", 150000, 60, 150000, 60,
            "150.000 km ou 5 anos"),
        PlanoItem("rodizio", "Rodízio dos pneus", 10000, 0, 10000, 0,
            "No máximo a cada 10.000 km", "Os pneus devem ser trocados quando o sulco chegar perto de 3 mm (mínimo legal: 1,6 mm).")
    )

    /** Itens que o manual manda só verificar em toda revisão. */
    val verificar = listOf(
        "Pastilhas e discos de freio (desgaste)",
        "Nível do fluido de freio/embreagem",
        "Vazamentos no motor e no câmbio",
        "Freio de estacionamento (e lubrificar os cabos)",
        "Reservatório da direção hidráulica",
        "Amortecedores",
        "Pneus (pressão, desgaste e estepe)",
        "Cintos de segurança",
        "Sistema elétrico e iluminação",
        "Limpadores de para-brisa"
    )

    /** Itens verificados só em algumas revisões. */
    val verificarAlgumas = listOf(
        "Lonas e tambores do freio traseiro",
        "Tubulações do freio",
        "Mangueiras e protetores da direção e da suspensão",
        "Sistema do ar-condicionado",
        "Carroceria e assoalho",
        "Regulagem dos faróis"
    )

    const val SEVERO =
        "Em geral, conta como uso severo: muitos trajetos curtos com o motor frio, trânsito anda-e-para, " +
            "estrada de terra ou poeira, reboque ou carga pesada e longos períodos em marcha lenta."

    fun item(id: String) = trocas.firstOrNull { it.id == id }
}
