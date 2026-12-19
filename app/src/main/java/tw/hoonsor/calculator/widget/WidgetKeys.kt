package tw.hoonsor.calculator.widget

import tw.hoonsor.calculator.R

/** 由 tools/gen_widget_layout.py 產生，不要手改：每頁的按鍵（標籤 → view id） */
object WidgetKeys {
    val calc: List<Pair<String, Int>> = listOf("MC" to R.id.k_calc_mc, "M+" to R.id.k_calc_mplus, "M−" to R.id.k_calc_mminus, "MR" to R.id.k_calc_mr, "C" to R.id.k_calc_clear, "⌫" to R.id.k_calc_back, "%" to R.id.k_calc_pct, "÷" to R.id.k_calc_div, "7" to R.id.k_calc_7, "8" to R.id.k_calc_8, "9" to R.id.k_calc_9, "×" to R.id.k_calc_times, "4" to R.id.k_calc_4, "5" to R.id.k_calc_5, "6" to R.id.k_calc_6, "−" to R.id.k_calc_minus, "1" to R.id.k_calc_1, "2" to R.id.k_calc_2, "3" to R.id.k_calc_3, "+" to R.id.k_calc_plus, "±" to R.id.k_calc_neg, "0" to R.id.k_calc_0, "." to R.id.k_calc_dot, "=" to R.id.k_calc_eq)
    val fx: List<Pair<String, Int>> = listOf("7" to R.id.k_fx_7, "8" to R.id.k_fx_8, "9" to R.id.k_fx_9, "⌫" to R.id.k_fx_back, "4" to R.id.k_fx_4, "5" to R.id.k_fx_5, "6" to R.id.k_fx_6, "C" to R.id.k_fx_clear, "1" to R.id.k_fx_1, "2" to R.id.k_fx_2, "3" to R.id.k_fx_3, "⇄" to R.id.k_fx_swap, "00" to R.id.k_fx_dzero, "0" to R.id.k_fx_0, "." to R.id.k_fx_dot, "帶入計算機結果" to R.id.k_fx_take)
    val ledger: List<Pair<String, Int>> = listOf("7" to R.id.k_ledger_7, "8" to R.id.k_ledger_8, "9" to R.id.k_ledger_9, "4" to R.id.k_ledger_4, "5" to R.id.k_ledger_5, "6" to R.id.k_ledger_6, "1" to R.id.k_ledger_1, "2" to R.id.k_ledger_2, "3" to R.id.k_ledger_3, "00" to R.id.k_ledger_dzero, "0" to R.id.k_ledger_0, "詳細" to R.id.k_ledger_detail, "⌫" to R.id.k_ledger_back, "C" to R.id.k_ledger_clear, "送出" to R.id.k_ledger_send)
}
