package com.ulysses.manutencao

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.max

class Item(val id: String, var nome: String, var km: Int, var meses: Int)

class Visit(
    val id: String,
    var data: LocalDate,
    var km: Int,
    val itens: MutableList<String>,
    var valor: Double,
    var oficina: String,
    var obs: String
)

/** level: 0 vencido, 1 em breve, 2 sem registro, 3 em dia, 4 sem intervalo */
class Status(val level: Int, val last: Visit?, val remKm: Int?, val due: LocalDate?, val frac: Float)

class Store(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("dados", Context.MODE_PRIVATE)

    val itens = mutableListOf<Item>()
    val visitas = mutableListOf<Visit>()
    var kmAtual = 0
    var kmData: LocalDate = LocalDate.now()
    var severo = false
    var plano = 0

    init {
        val saved = prefs.getString("json", null)
        if (saved == null) {
            seed()
            save()
        } else {
            fromJson(saved)
            if (plano < Plano.VERSAO) {
                aplicarPlano()
                save()
            }
        }
    }

    /** Coloca nos itens os intervalos do manual (normal ou severo) e cria os que faltam. */
    fun aplicarPlano() {
        for (p in Plano.trocas) {
            val km = if (severo) p.kmSevero else p.km
            val meses = if (severo) p.mesesSevero else p.meses
            val i = item(p.id)
            if (i == null) itens.add(Item(p.id, p.nome, km, meses)) else { i.km = km; i.meses = meses }
        }
        plano = Plano.VERSAO
    }

    fun save() {
        prefs.edit().putString("json", toJson()).apply()
    }

    fun item(id: String): Item? = itens.firstOrNull { it.id == id }

    fun status(item: Item): Status {
        val last = visitas.filter { item.id in it.itens }
            .maxWithOrNull(compareBy<Visit>({ it.data }, { it.km }))
        if (item.km <= 0 && item.meses <= 0) return Status(4, last, null, null, 0f)
        if (last == null) return Status(2, null, null, null, 0f)

        val today = LocalDate.now()
        val remKm = if (item.km > 0) last.km + item.km - kmAtual else null
        val due = if (item.meses > 0) last.data.plusMonths(item.meses.toLong()) else null
        val remDays = due?.let { ChronoUnit.DAYS.between(today, it) }

        var frac = 0f
        if (item.km > 0) frac = max(frac, (kmAtual - last.km).toFloat() / item.km)
        if (due != null) {
            val total = ChronoUnit.DAYS.between(last.data, due).coerceAtLeast(1)
            frac = max(frac, ChronoUnit.DAYS.between(last.data, today).toFloat() / total)
        }

        val vencido = (remKm != null && remKm <= 0) || (remDays != null && remDays <= 0)
        val breve = (remKm != null && remKm <= max(1000, item.km / 10)) || (remDays != null && remDays <= 30)
        val level = if (vencido) 0 else if (breve) 1 else 3
        return Status(level, last, remKm, due, frac.coerceIn(0f, 1f))
    }

    // ---------------- JSON (também usado no backup) ----------------

    fun toJson(): String {
        val o = JSONObject()
        o.put("versao", 1)
        o.put("kmAtual", kmAtual)
        o.put("kmData", kmData.toString())
        o.put("severo", severo)
        o.put("plano", plano)
        val ia = JSONArray()
        for (i in itens) {
            ia.put(JSONObject().put("id", i.id).put("nome", i.nome).put("km", i.km).put("meses", i.meses))
        }
        o.put("itens", ia)
        val va = JSONArray()
        for (v in visitas) {
            val ids = JSONArray()
            v.itens.forEach { ids.put(it) }
            va.put(
                JSONObject().put("id", v.id).put("data", v.data.toString()).put("km", v.km)
                    .put("itens", ids).put("valor", v.valor).put("oficina", v.oficina).put("obs", v.obs)
            )
        }
        o.put("visitas", va)
        return o.toString()
    }

    /** Lê o JSON; lança exceção se for inválido (nada é alterado nesse caso). */
    fun fromJson(s: String) {
        val o = JSONObject(s)
        val ni = mutableListOf<Item>()
        val ia = o.getJSONArray("itens")
        for (k in 0 until ia.length()) {
            val j = ia.getJSONObject(k)
            ni.add(Item(j.getString("id"), j.getString("nome"), j.optInt("km", 0), j.optInt("meses", 0)))
        }
        val nv = mutableListOf<Visit>()
        val va = o.getJSONArray("visitas")
        for (k in 0 until va.length()) {
            val j = va.getJSONObject(k)
            val ids = mutableListOf<String>()
            val a = j.getJSONArray("itens")
            for (x in 0 until a.length()) ids.add(a.getString(x))
            nv.add(
                Visit(
                    j.getString("id"), LocalDate.parse(j.getString("data")), j.optInt("km", 0), ids,
                    j.optDouble("valor", 0.0), j.optString("oficina", ""), j.optString("obs", "")
                )
            )
        }
        val km = o.optInt("kmAtual", 0)
        val kd = LocalDate.parse(o.optString("kmData", LocalDate.now().toString()))
        severo = o.optBoolean("severo", false)
        plano = o.optInt("plano", 0)
        itens.clear(); itens.addAll(ni)
        visitas.clear(); visitas.addAll(nv)
        kmAtual = km
        kmData = kd
    }

    // ---------------- dados iniciais ----------------
    // Intervalos do plano do manual (Plano.kt) + itens extras.

    private fun seed() {
        fun add(id: String, nome: String, km: Int, meses: Int) = itens.add(Item(id, nome, km, meses))
        aplicarPlano()
        // fora do plano do manual (troca conforme desgaste ou critério próprio)
        add("alinhamento", "Alinhamento e balanceamento", 10000, 12)
        add("pastilhas", "Pastilhas de freio", 0, 0)
        add("pneus", "Pneus", 0, 0)
        add("amortecedores", "Amortecedores", 0, 0)
        add("cabos_vela", "Cabos de vela", 0, 0)
        add("bateria", "Bateria", 0, 0)
        add("bomba_comb", "Bomba de combustível", 0, 0)

        visitas.add(
            Visit(
                "v1", LocalDate.of(2024, 12, 1), 179300,
                mutableListOf("correia_dentada", "tensor", "correia_alt", "fluido_freio"),
                0.0, "", "Dia aproximado: só se sabe que foi em dez/2024. Ajuste se souber a data certa."
            )
        )
        kmAtual = 208000
        kmData = LocalDate.now()
    }
}
