package com.ulysses.manutencao

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

class MainActivity : Activity() {

    private sealed class Screen {
        object Home : Screen()
        object History : Screen()
        object Plan : Screen()
        class ItemDetail(val id: String) : Screen()
        class Form(val visit: Visit?, val preItem: String?, val back: Screen) : Screen()
    }

    private lateinit var store: Store
    private var screen: Screen = Screen.Home

    companion object {
        private val BG = 0xFF0F1318.toInt()
        private val PANEL = 0xFF1A2029.toInt()
        private val FIELD = 0xFF242B36.toInt()
        private val BTN = 0xFF2A3240.toInt()
        private val INK = 0xFFF1F3F6.toInt()
        private val MUTED = 0xFF98A1B0.toInt()
        private val BLUE = 0xFF3D7BFF.toInt()
        private val RED = 0xFFE5484D.toInt()
        private val YELLOW = 0xFFF5B83D.toInt()
        private val GREEN = 0xFF30A46C.toInt()
        private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
        private val BR = Locale("pt", "BR")
        private val DIA = DateTimeFormatter.ofPattern("dd/MM/yyyy")
        private val MES = DateTimeFormatter.ofPattern("MM/yyyy")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = BG
        window.navigationBarColor = BG
        store = Store(this)
        show(Screen.Home)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when (val s = screen) {
            is Screen.Home -> super.onBackPressed()
            is Screen.Form -> show(s.back)
            else -> show(Screen.Home)
        }
    }

    private fun show(s: Screen) {
        screen = s
        when (s) {
            is Screen.Home -> showHome()
            is Screen.History -> showHistory()
            is Screen.Plan -> showPlan()
            is Screen.ItemDetail -> showItem(s.id)
            is Screen.Form -> showForm(s)
        }
    }

    // ---------------- formatação ----------------

    private fun fmt(n: Int) = String.format(BR, "%,d", n)
    private fun money(v: Double) = NumberFormat.getCurrencyInstance(BR).format(v)
    private fun dia(d: LocalDate) = d.format(DIA)
    private fun mes(d: LocalDate) = d.format(MES)

    private fun intervalText(i: Item): String {
        val parts = listOfNotNull(
            if (i.km > 0) "${fmt(i.km)} km" else null,
            if (i.meses > 0) "${i.meses} meses" else null
        )
        return if (parts.isEmpty()) "Sem intervalo definido (só registro)" else "A cada " + parts.joinToString(" ou ")
    }

    private fun statusLabel(level: Int) = when (level) {
        0 -> "Vencido" to RED
        1 -> "Em breve" to YELLOW
        2 -> "Sem registro" to MUTED
        3 -> "Em dia" to GREEN
        else -> "Só registro" to MUTED
    }

    private fun lastLine(st: Status) =
        st.last?.let { "Última troca: ${dia(it.data)} · ${fmt(it.km)} km" } ?: "Nenhuma troca registrada"

    private fun nextLine(i: Item, st: Status): String? {
        if (st.level == 2) return intervalText(i)
        if (st.level == 4) return null
        val parts = mutableListOf<String>()
        st.remKm?.let { parts.add(if (it > 0) "faltam ${fmt(it)} km" else "passou ${fmt(-it)} km") }
        st.due?.let { parts.add(if (it.isAfter(LocalDate.now())) "prazo até ${mes(it)}" else "prazo venceu em ${mes(it)}") }
        return parts.joinToString(" · ").replaceFirstChar { it.uppercase() }
    }

    // ---------------- componentes ----------------

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun rounded(color: Int, r: Int = 14) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(r).toFloat()
    }

    private fun tv(s: String, size: Float = 16f, color: Int = INK, bold: Boolean = false) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun clickable(v: View, color: Int, r: Int = 14) {
        v.background = RippleDrawable(ColorStateList.valueOf(0x33FFFFFF), rounded(color, r), null)
        v.isClickable = true
    }

    private fun button(label: String, color: Int = BTN, onClick: () -> Unit) = TextView(this).apply {
        text = label; textSize = 16f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        setPadding(dp(12), dp(14), dp(12), dp(14))
        clickable(this, color, 12)
        setOnClickListener { onClick() }
    }

    private fun lp(w: Int = MATCH, h: Int = WRAP, top: Int = 0, weight: Float = 0f) =
        LinearLayout.LayoutParams(w, h, weight).apply { topMargin = dp(top) }

    private fun row(vararg views: View): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        views.forEachIndexed { k, v ->
            addView(v, LinearLayout.LayoutParams(0, WRAP, 1f).apply { if (k > 0) marginStart = dp(10) })
        }
    }

    private fun panel(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(14))
        background = rounded(PANEL)
    }

    private fun chip(level: Int): TextView {
        val (label, color) = statusLabel(level)
        return tv(label, 13f, color, true).apply {
            setPadding(dp(10), dp(4), dp(10), dp(4))
            background = rounded((color and 0x00FFFFFF) or 0x2E000000, 20)
        }
    }

    private fun progress(frac: Float, color: Int): View {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = rounded(FIELD, 4)
            weightSum = 1f
        }
        bar.addView(View(this).apply { background = rounded(color, 4) }, LinearLayout.LayoutParams(0, dp(6), frac.coerceIn(0.02f, 1f)))
        return bar
    }

    private fun field(hint: String, value: String = "", type: Int = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES) =
        EditText(this).apply {
            this.hint = hint; setText(value); inputType = type
            setTextColor(INK); setHintTextColor(MUTED); textSize = 16f
            background = rounded(FIELD, 10)
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }

    private fun label(s: String) = tv(s, 14f, MUTED)

    private fun page(title: String?, back: Boolean, build: LinearLayout.() -> Unit) {
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(40))
        }
        if (back) {
            col.addView(tv("‹  Voltar", 16f, BLUE, true).apply {
                setPadding(0, dp(6), dp(16), dp(10))
                setOnClickListener { onBackPressed() }
            }, lp(WRAP))
        }
        if (title != null) col.addView(tv(title, 26f, INK, true))
        col.build()
        val sv = ScrollView(this).apply {
            setBackgroundColor(BG)
            isFillViewport = true
            addView(col)
        }
        setContentView(sv)
    }

    private fun dialog(title: String) =
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert).setTitle(title)

    private fun dialogBox(vararg views: View) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(20), dp(8), dp(20), 0)
        views.forEachIndexed { k, v -> addView(v, lp(top = if (k == 0) 0 else 10)) }
    }

    private fun digits(s: String) = s.filter { it.isDigit() }.take(9).toIntOrNull() ?: 0

    private fun parseMoney(s: String): Double {
        val t = s.trim().replace("R$", "").replace(" ", "")
        val norm = if (t.contains(",")) t.replace(".", "").replace(",", ".") else t
        return norm.toDoubleOrNull() ?: 0.0
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    // ---------------- tela inicial ----------------

    private fun showHome() = page(null, false) {
        addView(tv("Corsa Hatch 2012", 26f, INK, true))
        addView(tv("Manutenção", 15f, MUTED))

        val km = panel()
        km.addView(label("Quilometragem atual"))
        km.addView(tv("${fmt(store.kmAtual)} km", 34f, INK, true))
        km.addView(tv("atualizada em ${dia(store.kmData)}", 13f, MUTED))
        km.addView(button("Atualizar km", BLUE) { askKm() }, lp(top = 12))
        addView(km, lp(top = 16))

        val list = store.itens.map { it to store.status(it) }
        val venc = list.count { it.second.level == 0 }
        val breve = list.count { it.second.level == 1 }
        val resumo = when {
            venc == 0 && breve == 0 -> tv("Tudo em dia", 18f, GREEN, true)
            else -> tv(
                listOfNotNull(
                    if (venc > 0) "$venc vencido" + (if (venc > 1) "s" else "") else null,
                    if (breve > 0) "$breve em breve" else null
                ).joinToString(" · "), 18f, if (venc > 0) RED else YELLOW, true
            )
        }
        addView(resumo, lp(top = 18))

        addView(row(
            button("+ Registrar serviço", BLUE) { show(Screen.Form(null, null, Screen.Home)) },
            button("Histórico") { show(Screen.History) }
        ), lp(top = 12))
        addView(button("Plano de manutenção do manual") { show(Screen.Plan) }, lp(top = 10))

        val sorted = list.sortedWith(compareBy<Pair<Item, Status>>({ it.second.level }, { -it.second.frac }))
        for ((item, st) in sorted) addView(itemCard(item, st), lp(top = 10))

        addView(row(
            button("+ Novo item") { editItem(null) },
            button("Backup") { backupMenu() }
        ), lp(top = 18))
        addView(tv("Intervalos do manual do Corsa 2012 1.4 (uso ${if (store.severo) "severo" else "normal"}). Itens fora do manual têm intervalos seus.", 13f, MUTED), lp(top = 12))
    }

    private fun itemCard(item: Item, st: Status): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        clickable(card, PANEL)
        card.setOnClickListener { show(Screen.ItemDetail(item.id)) }

        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(tv(item.nome, 17f, INK, true), LinearLayout.LayoutParams(0, WRAP, 1f))
        top.addView(chip(st.level))
        card.addView(top)
        card.addView(tv(lastLine(st), 14f, MUTED), lp(top = 6))
        nextLine(item, st)?.let { card.addView(tv(it, 14f, if (st.level == 0) RED else INK), lp(top = 2)) }
        if (st.level == 0 || st.level == 1 || st.level == 3) {
            card.addView(progress(st.frac, statusLabel(st.level).second), lp(top = 10))
        }
        return card
    }

    private fun askKm() {
        val f = field("Km do painel", store.kmAtual.toString(), InputType.TYPE_CLASS_NUMBER)
        dialog("Atualizar quilometragem")
            .setView(dialogBox(f))
            .setPositiveButton("Salvar") { _, _ ->
                val v = digits(f.text.toString())
                if (v > 0) {
                    store.kmAtual = v
                    store.kmData = LocalDate.now()
                    store.save()
                    show(screen)
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    // ---------------- item ----------------

    private fun showItem(id: String) {
        val item = store.item(id) ?: return show(Screen.Home)
        val st = store.status(item)
        page(item.nome, true) {
            addView(chip(st.level), lp(WRAP, top = 8))
            val info = panel()
            info.addView(tv(intervalText(item), 15f, INK))
            val pm = Plano.item(item.id)
            info.addView(tv(if (pm != null) "Manual: ${pm.quando}" else "Não consta como troca no plano do manual", 14f, MUTED), lp(top = 4))
            if (pm != null && pm.nota.isNotEmpty()) info.addView(tv(pm.nota, 14f, MUTED), lp(top = 2))
            info.addView(tv(lastLine(st), 15f, MUTED), lp(top = 6))
            nextLine(item, st)?.let { info.addView(tv(it, 15f, if (st.level == 0) RED else INK), lp(top = 4)) }
            if (st.level == 0 || st.level == 1 || st.level == 3) {
                info.addView(progress(st.frac, statusLabel(st.level).second), lp(top = 12))
            }
            addView(info, lp(top = 12))

            addView(row(
                button("Registrar troca", BLUE) { show(Screen.Form(null, item.id, Screen.ItemDetail(item.id))) },
                button("Editar item") { editItem(item) }
            ), lp(top = 12))

            val vs = store.visitas.filter { item.id in it.itens }.sortedByDescending { it.data }
            addView(tv("Histórico deste item", 18f, INK, true), lp(top = 22))
            if (vs.isEmpty()) addView(tv("Nenhuma troca registrada ainda.", 15f, MUTED), lp(top = 6))
            for (v in vs) addView(visitCard(v, Screen.ItemDetail(item.id)), lp(top = 10))

            addView(button("Excluir item", BTN) { deleteItem(item) }.apply { setTextColor(RED) }, lp(top = 28))
        }
    }

    private fun editItem(item: Item?) {
        val nome = field("Nome (ex.: Embreagem)", item?.nome ?: "")
        val km = field("Intervalo em km (0 = sem)", if (item != null && item.km > 0) item.km.toString() else "", InputType.TYPE_CLASS_NUMBER)
        val meses = field("Intervalo em meses (0 = sem)", if (item != null && item.meses > 0) item.meses.toString() else "", InputType.TYPE_CLASS_NUMBER)
        dialog(if (item == null) "Novo item" else "Editar item")
            .setView(dialogBox(label("Nome"), nome, label("Trocar a cada quantos km"), km, label("Ou a cada quantos meses"), meses))
            .setPositiveButton("Salvar") { _, _ ->
                val n = nome.text.toString().trim()
                if (n.isEmpty()) { toast("Dê um nome ao item"); return@setPositiveButton }
                val k = digits(km.text.toString())
                val m = digits(meses.text.toString()).coerceAtMost(600)
                if (item == null) {
                    store.itens.add(Item(UUID.randomUUID().toString(), n, k, m))
                } else {
                    item.nome = n; item.km = k; item.meses = m
                }
                store.save()
                show(screen)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun deleteItem(item: Item) {
        dialog("Excluir \"${item.nome}\"?")
            .setMessage("O item sai da lista. Os registros de serviço continuam no histórico.")
            .setPositiveButton("Excluir") { _, _ ->
                store.itens.remove(item)
                store.visitas.forEach { it.itens.remove(item.id) }
                store.save()
                show(Screen.Home)
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    // ---------------- histórico ----------------

    private fun visitCard(v: Visit, back: Screen): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
        }
        clickable(card, PANEL)
        card.setOnClickListener { show(Screen.Form(v, null, back)) }
        card.addView(tv("${dia(v.data)} · ${fmt(v.km)} km", 16f, INK, true))
        val nomes = v.itens.map { store.item(it)?.nome ?: "item excluído" }
        card.addView(tv(if (nomes.isEmpty()) "—" else nomes.joinToString(", "), 15f, INK), lp(top = 4))
        val extra = listOfNotNull(
            if (v.valor > 0) money(v.valor) else null,
            v.oficina.ifBlank { null }
        ).joinToString(" · ")
        if (extra.isNotEmpty()) card.addView(tv(extra, 14f, MUTED), lp(top = 4))
        if (v.obs.isNotBlank()) card.addView(tv(v.obs, 14f, MUTED), lp(top = 4))
        return card
    }

    private fun showHistory() = page("Histórico", true) {
        val vs = store.visitas.sortedWith(compareByDescending<Visit> { it.data }.thenByDescending { it.km })
        val total = vs.sumOf { it.valor }
        val p = panel()
        p.addView(label("Total gasto registrado"))
        p.addView(tv(money(total), 28f, INK, true))
        val porAno = vs.groupBy { it.data.year }.toSortedMap(compareByDescending<Int> { it })
        for ((ano, lista) in porAno) {
            val r = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
            r.addView(tv(ano.toString(), 15f, MUTED), LinearLayout.LayoutParams(0, WRAP, 1f))
            r.addView(tv(money(lista.sumOf { it.valor }), 15f, INK))
            p.addView(r, lp(top = 6))
        }
        addView(p, lp(top = 12))
        addView(button("+ Registrar serviço", BLUE) { show(Screen.Form(null, null, Screen.History)) }, lp(top = 12))
        if (vs.isEmpty()) addView(tv("Nenhum serviço registrado.", 15f, MUTED), lp(top = 12))
        for (v in vs) addView(visitCard(v, Screen.History), lp(top = 10))
    }

    // ---------------- formulário de serviço ----------------

    private fun showForm(s: Screen.Form) {
        val v = s.visit
        var data = v?.data ?: LocalDate.now()
        val selected = (v?.itens ?: listOfNotNull(s.preItem)).toMutableSet()

        page(if (v == null) "Registrar serviço" else "Editar serviço", true) {
            addView(label("Data"), lp(top = 12))
            val dateBtn = button(dia(data), FIELD) {}
            dateBtn.setOnClickListener {
                DatePickerDialog(this@MainActivity, { _, y, m, d ->
                    data = LocalDate.of(y, m + 1, d)
                    dateBtn.text = dia(data)
                }, data.year, data.monthValue - 1, data.dayOfMonth).show()
            }
            addView(dateBtn, lp(top = 6))

            addView(label("Km no dia do serviço"), lp(top = 14))
            val km = field("Ex.: 208000", (v?.km ?: store.kmAtual).toString(), InputType.TYPE_CLASS_NUMBER)
            addView(km, lp(top = 6))

            addView(label("O que foi feito"), lp(top = 14))
            val box = panel()
            for (item in store.itens) {
                box.addView(CheckBox(this@MainActivity).apply {
                    text = item.nome; textSize = 16f; setTextColor(INK)
                    buttonTintList = ColorStateList.valueOf(BLUE)
                    isChecked = item.id in selected
                    setPadding(dp(6), dp(8), 0, dp(8))
                    setOnCheckedChangeListener { _, on -> if (on) selected.add(item.id) else selected.remove(item.id) }
                })
            }
            addView(box, lp(top = 6))

            addView(label("Valor total (opcional)"), lp(top = 14))
            val valor = field(
                "Ex.: 350,00",
                if (v != null && v.valor > 0) String.format(BR, "%.2f", v.valor) else "",
                InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            ).apply { keyListener = android.text.method.DigitsKeyListener.getInstance("0123456789.,") }
            addView(valor, lp(top = 6))

            addView(label("Oficina (opcional)"), lp(top = 14))
            val oficina = field("Nome da oficina", v?.oficina ?: "")
            addView(oficina, lp(top = 6))

            addView(label("Observações (opcional)"), lp(top = 14))
            val obs = field("Marca da peça, garantia...", v?.obs ?: "",
                InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES).apply {
                minLines = 2; gravity = Gravity.TOP or Gravity.START
            }
            addView(obs, lp(top = 6))

            addView(button("Salvar", BLUE) {
                val k = digits(km.text.toString())
                if (selected.isEmpty()) { toast("Marque pelo menos um item"); return@button }
                if (k <= 0) { toast("Informe a quilometragem"); return@button }
                val ids = store.itens.map { it.id }.filter { it in selected }.toMutableList()
                if (v == null) {
                    store.visitas.add(Visit(UUID.randomUUID().toString(), data, k, ids,
                        parseMoney(valor.text.toString()), oficina.text.toString().trim(), obs.text.toString().trim()))
                } else {
                    // mantém ids de itens excluídos que já estavam no registro
                    val antigos = v.itens.filter { store.item(it) == null }
                    v.itens.clear(); v.itens.addAll(ids + antigos)
                    v.data = data; v.km = k
                    v.valor = parseMoney(valor.text.toString())
                    v.oficina = oficina.text.toString().trim()
                    v.obs = obs.text.toString().trim()
                }
                if (k > store.kmAtual) { store.kmAtual = k; store.kmData = data }
                store.save()
                toast("Serviço salvo")
                show(s.back)
            }, lp(top = 22))

            if (v != null) {
                addView(button("Excluir registro") {
                    dialog("Excluir este registro?")
                        .setPositiveButton("Excluir") { _, _ ->
                            store.visitas.remove(v)
                            store.save()
                            show(s.back)
                        }
                        .setNegativeButton("Cancelar", null)
                        .show()
                }.apply { setTextColor(RED) }, lp(top = 12))
            }
        }
    }

    // ---------------- plano do manual ----------------

    private fun showPlan() = page("Plano do manual", true) {
        addView(tv("Corsa Hatch 2012 1.4 Econo.Flex", 15f, MUTED))
        val intro = panel()
        intro.addView(tv("Revisão a cada 10.000 km ou 1 ano, o que vier primeiro.", 16f, INK, true))
        intro.addView(tv("Resumo do quadro de manutenção preventiva (seção 13 do manual do proprietário). O plano vai até a 10ª revisão (100.000 km) e depois se repete.", 14f, MUTED), lp(top = 6))
        addView(intro, lp(top = 12))

        addView(label("Como você usa o carro"), lp(top = 16))
        val normal = button("Uso normal", if (store.severo) BTN else BLUE) { setSevero(false) }
        val severo = button("Uso severo", if (store.severo) BLUE else BTN) { setSevero(true) }
        addView(row(normal, severo), lp(top = 6))
        addView(tv(Plano.SEVERO, 13f, MUTED), lp(top = 8))

        addView(tv("O que trocar", 18f, INK, true), lp(top = 22))
        for (p in Plano.trocas) {
            val c = panel()
            c.addView(tv(p.nome, 16f, INK, true))
            c.addView(tv(p.quando, 15f, BLUE), lp(top = 4))
            val km = if (store.severo) p.kmSevero else p.km
            val meses = if (store.severo) p.mesesSevero else p.meses
            c.addView(tv("No app: " + intervalText(Item(p.id, p.nome, km, meses)).replaceFirstChar { it.lowercase() }, 14f, MUTED), lp(top = 2))
            if (p.nota.isNotEmpty()) c.addView(tv(p.nota, 14f, MUTED), lp(top = 4))
            addView(c, lp(top = 8))
        }

        addView(tv("Verificar em toda revisão", 18f, INK, true), lp(top = 22))
        val v1 = panel()
        Plano.verificar.forEach { v1.addView(tv("•  $it", 15f, INK), lp(top = 3)) }
        addView(v1, lp(top = 8))

        addView(tv("Verificar em algumas revisões", 18f, INK, true), lp(top = 22))
        val v2 = panel()
        Plano.verificarAlgumas.forEach { v2.addView(tv("•  $it", 15f, INK), lp(top = 3)) }
        addView(v2, lp(top = 8))

        addView(button("Reaplicar intervalos do manual nos itens") {
            dialog("Reaplicar intervalos?")
                .setMessage("Os itens do plano voltam aos intervalos do manual (uso ${if (store.severo) "severo" else "normal"}). Mudanças que você fez nesses itens serão desfeitas.")
                .setPositiveButton("Aplicar") { _, _ ->
                    store.aplicarPlano(); store.save(); toast("Intervalos do manual aplicados"); show(screen)
                }
                .setNegativeButton("Cancelar", null)
                .show()
        }, lp(top = 22))
        addView(button("Abrir manual completo (site da Chevrolet)") {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(Plano.URL_MANUAL)))
            } catch (e: Exception) {
                toast("Não achei um navegador")
            }
        }, lp(top = 10))
    }

    private fun setSevero(on: Boolean) {
        if (store.severo == on) return
        store.severo = on
        // muda só os itens do plano que estão com o intervalo do outro modo
        for (p in Plano.trocas) {
            val i = store.item(p.id) ?: continue
            val (fromKm, fromM) = if (on) p.km to p.meses else p.kmSevero to p.mesesSevero
            if (i.km == fromKm && i.meses == fromM) {
                i.km = if (on) p.kmSevero else p.km
                i.meses = if (on) p.mesesSevero else p.meses
            }
        }
        store.save()
        toast(if (on) "Intervalos de uso severo" else "Intervalos de uso normal")
        show(screen)
    }

    // ---------------- backup ----------------

    private fun backupMenu() {
        dialog("Backup")
            .setItems(arrayOf<CharSequence>("Enviar backup (WhatsApp, e-mail, Drive...)", "Copiar backup", "Restaurar backup")) { _, which ->
                when (which) {
                    0 -> {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Backup manutenção Corsa ${dia(LocalDate.now())}")
                            putExtra(Intent.EXTRA_TEXT, store.toJson())
                        }
                        startActivity(Intent.createChooser(send, "Enviar backup"))
                    }
                    1 -> {
                        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("backup", store.toJson()))
                        toast("Backup copiado")
                    }
                    else -> restore()
                }
            }
            .show()
    }

    private fun restore() {
        val f = field("Cole aqui o texto do backup", "", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE).apply {
            minLines = 4; maxLines = 8; gravity = Gravity.TOP or Gravity.START
        }
        dialog("Restaurar backup")
            .setMessage("Isso substitui todos os dados atuais.")
            .setView(dialogBox(f))
            .setPositiveButton("Restaurar") { _, _ ->
                try {
                    store.fromJson(f.text.toString().trim())
                    if (store.plano < Plano.VERSAO) store.aplicarPlano()
                    store.save()
                    toast("Backup restaurado")
                    show(Screen.Home)
                } catch (e: Exception) {
                    toast("Texto de backup inválido")
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }
}
