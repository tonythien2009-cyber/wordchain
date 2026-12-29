package com.example.wordchain

import android.app.Activity
import android.content.res.Configuration
import android.graphics.Typeface
import android.os.Bundle
import android.text.InputType
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private var busy = false
    private var playerCount = 2
    private val draftNames = mutableListOf("", "", "", "")
    private var draftLimit = 3
    private var draftWord = ""
    private val nameInputs = mutableListOf<EditText>()
    private var limitInput: EditText? = null
    private var gameInput: EditText? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        render()
    }

    // Khi xoay màn hình, không tạo lại activity; chỉ vẽ lại giao diện từ trạng thái Game
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        render()
    }

    private fun render() {
        saveDraft()
        when {
            Game.players.isEmpty() -> setupView()
            Game.finished -> resultView()
            else -> gameView()
        }
    }

    private fun saveDraft() {
        nameInputs.forEachIndexed { i, e -> draftNames[i] = e.text.toString() }
        limitInput?.text?.toString()?.toIntOrNull()?.let { draftLimit = it }
        gameInput?.let { draftWord = it.text.toString() }
    }

    private fun setupView() {
        val root = box()
        root.addView(text("Nối từ tiếng Anh", 24f, true))
        root.addView(
            text(
                "Luật: từ sau phải bắt đầu bằng chữ cái cuối của từ trước. Không lặp từ. " +
                    "Viết sai thì mất lượt và bị tính 1 lỗi. Vượt quá số lỗi cho phép thì bị loại."
            )
        )
        root.addView(text("Số người chơi (2 đến 4):"))

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        for (n in 2..4) {
            row.addView(btn(n.toString()) { playerCount = n; render() }, weight())
        }
        root.addView(row)

        nameInputs.clear()
        for (i in 0 until playerCount) {
            val e = EditText(this)
            e.hint = "Tên người ${i + 1}"
            e.setText(draftNames[i])
            nameInputs.add(e)
            root.addView(e)
        }

        root.addView(text("Số lỗi tối đa mỗi người (vượt quá là bị loại):"))
        val lim = EditText(this)
        lim.inputType = InputType.TYPE_CLASS_NUMBER
        lim.setText(draftLimit.toString())
        limitInput = lim
        root.addView(lim)

        root.addView(
            text(
                "Kiểm tra từ: danh sách có sẵn trong máy trước, rồi đến từ điển trực tuyến. " +
                    "Từ đã xác thực online sẽ được lưu để dùng khi offline."
            )
        )
        root.addView(btn("Bắt đầu") { startGame() })
        show(root)
    }

    private fun startGame() {
        saveDraft()
        val names = (0 until playerCount).map { i ->
            draftNames[i].trim().ifEmpty { "Người ${i + 1}" }
        }
        if (names.distinct().size != names.size) {
            toast("Tên người chơi không được trùng nhau")
            return
        }
        Game.start(names, draftLimit.coerceIn(0, 20))
        render()
    }

    private fun gameView() {
        nameInputs.clear()
        limitInput = null
        val root = box()
        val p = Game.active()
        root.addView(text("Lượt: ${p.name}", 22f, true))

        val last = Game.lastWord
        root.addView(
            text(
                if (last == null) "Bắt đầu: nhập một từ tiếng Anh bất kỳ."
                else "Từ trước: $last. Từ mới phải bắt đầu bằng \"${last.last()}\"."
            )
        )
        if (Game.message.isNotEmpty()) root.addView(text(Game.message))

        root.addView(text("Điểm (lỗi tối đa ${Game.maxMistakes}):", 18f, true))
        Game.players.forEach { pl ->
            val st = if (pl.out) " (đã bị loại)" else ""
            root.addView(text("${pl.name}: ${pl.words} từ đúng, ${pl.mistakes} lỗi$st"))
        }

        val input = EditText(this)
        input.hint = "Nhập từ..."
        input.setSingleLine(true)
        input.setText(draftWord)
        gameInput = input
        root.addView(input)

        val send = btn(if (busy) "Đang kiểm tra..." else "Gửi") { submit() }
        send.isEnabled = !busy
        root.addView(send)

        root.addView(text("Lịch sử:", 18f, true))
        Game.history.takeLast(30).reversed().forEach { root.addView(text(it, 15f)) }

        root.addView(btn("Kết thúc ván") { Game.finished = true; render() })
        show(root)
    }

    private fun submit() {
        if (busy) return
        val raw = gameInput?.text?.toString()?.trim().orEmpty()
        if (raw.isEmpty()) return
        gameInput?.setText("")
        draftWord = ""
        val who = Game.active().name

        val ruleErr = Game.ruleError(raw)
        if (ruleErr != null) {
            Game.reject(ruleErr)
            Game.message = "$who sai: $ruleErr"
            render()
            return
        }

        busy = true
        Game.message = "Đang kiểm tra \"$raw\"..."
        render()

        Thread {
            val res = WordCheck.check(applicationContext, raw)
            runOnUiThread {
                busy = false
                if (res.first) {
                    Game.accept(raw)
                    Game.message = "$who: \"$raw\" đúng."
                } else {
                    Game.reject(res.second)
                    Game.message = "$who sai: \"$raw\" - ${res.second}"
                }
                render()
            }
        }.start()
    }

    private fun resultView() {
        nameInputs.clear()
        limitInput = null
        gameInput = null
        val root = box()
        root.addView(text("Kết thúc ván", 24f, true))

        val alive = Game.players.filter { !it.out }
        if (alive.size == 1) root.addView(text("Người thắng: ${alive[0].name}", 20f, true))

        Game.players.sortedByDescending { it.words }.forEach { pl ->
            root.addView(text("${pl.name}: ${pl.words} từ đúng, ${pl.mistakes} lỗi"))
        }

        root.addView(text("Các từ đã viết:", 18f, true))
        Game.history.forEach { root.addView(text(it, 15f)) }

        root.addView(btn("Chơi ván mới") {
            Game.players.clear()
            Game.message = ""
            draftWord = ""
            render()
        })
        show(root)
    }

    private fun box(): LinearLayout {
        val l = LinearLayout(this)
        l.orientation = LinearLayout.VERTICAL
        l.setPadding(40, 40, 40, 40)
        return l
    }

    private fun text(s: String, size: Float = 17f, bold: Boolean = false): TextView {
        val t = TextView(this)
        t.text = s
        t.textSize = size
        if (bold) t.setTypeface(null, Typeface.BOLD)
        t.setPadding(0, 8, 0, 8)
        return t
    }

    private fun btn(label: String, onClick: () -> Unit): Button {
        val b = Button(this)
        b.text = label
        b.setOnClickListener { onClick() }
        return b
    }

    private fun weight() = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)

    private fun show(root: LinearLayout) {
        val sv = ScrollView(this)
        sv.addView(root)
        setContentView(sv)
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
    }
}
