"""產生桌面小工具版面 res/layout/widget_main.xml 與按鍵對照 WidgetKeys.kt。
版面規格見 docs/DESIGN.md；改版面改這支，再執行：python tools/gen_widget_layout.py"""
import io, os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
A = 'xmlns:android="http://schemas.android.com/apk/res/android"'
keys = []  # (page, label, id)

def kid(page, label):
    names = {'+': 'plus', '−': 'minus', '×': 'times', '÷': 'div', '%': 'pct', '±': 'neg', '⌫': 'back', 'C': 'clear',
             '=': 'eq', '.': 'dot', '00': 'dzero', 'MC': 'mc', 'M+': 'mplus', 'M−': 'mminus', 'MR': 'mr', '⇄': 'swap',
             '帶入計算機結果': 'take', '送出': 'send', '詳細': 'detail'}
    n = f"k_{page}_{names.get(label, label)}"
    keys.append((page, label, n))
    return n

def style(label):
    """回傳 (背景, 文字色, 字級dp, 字型)；DESIGN.md 第 3 節
    按鍵字一律用 dp、不用 autoSize（倬 2026-12-21：OPPO 系統字放大時 autoSize 按鍵字偏左、店家字超出）。
    小工具格子大小是固定 dp，字也用 dp 才保證放得下。"""
    if label in '+−×÷' and len(label) == 1: return 'bg_key_op', 'amber', 36, 'sans-serif'
    if label == '⇄': return 'bg_key_op', 'amber', 36, 'sans-serif'
    if label == '=': return 'bg_key_eq', 'on_strong', 36, 'sans-serif-medium'
    if label == '送出': return 'bg_key_send', 'on_strong', 20, 'sans-serif-medium'
    if label in ('MC', 'M+', 'M−', 'MR'): return 'bg_key_mem', 'ink_soft', 17, 'sans-serif'
    if label == '帶入計算機結果': return 'bg_key', 'accent', 12, 'sans-serif'
    if label == '詳細': return 'bg_key', 'accent', 19, 'sans-serif'
    if label in ('⌫', 'C', '%', '±'): return 'bg_key', 'accent', 28, 'sans-serif'
    return 'bg_key', 'ink', 33, 'sans-serif'

def key(page, label, w='0dp', h='match_parent', weight='1'):
    i = kid(page, label)
    bg, color, size, font = style(label)
    if label in ('⌫', '⇄'):
        src = 'ic_backspace' if label == '⌫' else 'ic_swap'
        return (f'<ImageView android:id="@+id/{i}" android:layout_width="{w}" android:layout_height="{h}" android:layout_weight="{weight}" '
                f'android:layout_margin="3dp" android:background="@drawable/{bg}" android:src="@drawable/{src}" android:scaleType="center" '
                f'android:tint="@color/{color}" android:contentDescription="{"刪除" if label == "⌫" else "換方向"}" />')
    if label == '帶入計算機結果':
        # 倬 2026-12-21：OPPO 上 autoSize 沒縮、左邊被切掉。改成固定字級、三行置中，不靠 autoSize
        return (f'<TextView android:id="@+id/{i}" android:layout_width="{w}" android:layout_height="{h}" android:layout_weight="{weight}" '
                f'android:layout_margin="3dp" android:background="@drawable/{bg}" android:gravity="center" android:textAlignment="center" '
                f'android:text="帶入\\n計算機\\n結果" android:textColor="@color/{color}" android:textSize="{size}dp" android:fontFamily="{font}" '
                f'android:includeFontPadding="false" android:lineSpacingExtra="1dp" android:maxLines="3" android:padding="2dp" />')
    return (f'<TextView android:id="@+id/{i}" android:layout_width="{w}" android:layout_height="{h}" android:layout_weight="{weight}" '
            f'android:layout_margin="3dp" android:background="@drawable/{bg}" android:gravity="center" android:text="{label}" '
            f'android:textAlignment="center" android:textColor="@color/{color}" android:textSize="{size}dp" android:fontFamily="{font}" '
            f'android:includeFontPadding="false" android:maxLines="1" android:padding="2dp" />')

def row(items, h='0dp', weight='1'):
    return f'<LinearLayout android:layout_width="match_parent" android:layout_height="{h}" android:layout_weight="{weight}" android:orientation="horizontal">' + ''.join(items) + '</LinearLayout>'

def grid(page, rows):
    return ('<LinearLayout android:layout_width="match_parent" android:layout_height="0dp" android:layout_weight="1" android:orientation="vertical" android:layout_marginTop="5dp">'
            + ''.join(row([key(page, k) for k in r]) for r in rows) + '</LinearLayout>')

def chip(i, text='', bg='bg_chip', color='ink_soft', weight='1'):
    return (f'<TextView android:id="@+id/{i}" android:layout_width="0dp" android:layout_height="32dp" android:layout_weight="{weight}" '
            f'android:layout_margin="2.5dp" android:background="@drawable/{bg}" android:gravity="center" android:textAlignment="center" android:paddingStart="1dp" android:paddingEnd="1dp" android:text="{text}" '
            f'android:textColor="@color/{color}" android:textSize="12dp" android:maxLines="1" android:ellipsize="end" android:includeFontPadding="false" />')

def tv(i, size, color, extra='', w='wrap_content', h='wrap_content', text=''):
    return (f'<TextView android:id="@+id/{i}" android:layout_width="{w}" android:layout_height="{h}" android:text="{text}" '
            f'android:textSize="{size}dp" android:textColor="@color/{color}" android:maxLines="1" {extra} />')

calc = ('<LinearLayout android:layout_width="match_parent" android:layout_height="match_parent" android:orientation="vertical">'
        '<LinearLayout android:id="@+id/calc_display" android:layout_width="match_parent" android:layout_height="86dp" android:orientation="vertical" '
        'android:background="@drawable/bg_display" android:paddingStart="12dp" android:paddingEnd="12dp" android:paddingTop="8dp" android:paddingBottom="6dp">'
        '<LinearLayout android:layout_width="match_parent" android:layout_height="wrap_content" android:orientation="horizontal" android:gravity="center_vertical">'
        + tv('calc_mem', 11, 'amber') +
        tv('calc_expr', 15, 'mute', 'android:gravity="end" android:ellipsize="start" android:layout_marginStart="8dp"', w='0dp') .replace('android:maxLines="1"', 'android:maxLines="1" android:layout_weight="1"') +
        '</LinearLayout>' +
        tv('calc_result', 38, 'ink', 'android:gravity="end|bottom" android:fontFamily="sans-serif-light" android:autoSizeTextType="uniform" android:autoSizeMinTextSize="16dp" android:autoSizeMaxTextSize="38dp"', w='match_parent', h='0dp', text='0').replace('android:maxLines="1"', 'android:maxLines="1" android:layout_weight="1"') +
        '</LinearLayout>'
        + row([key('calc', k, h='match_parent') for k in ('MC', 'M+', 'M−', 'MR')], h='36dp', weight='0').replace('android:orientation="horizontal">', 'android:orientation="horizontal" android:layout_marginTop="5dp">', 1)
        + grid('calc', [['C', '⌫', '%', '÷'], ['7', '8', '9', '×'], ['4', '5', '6', '−'], ['1', '2', '3', '+'], ['±', '0', '.', '=']]).replace('<LinearLayout ', '<LinearLayout android:id="@+id/calc_grid" ', 1)
        # 記憶紀錄：點顯示區展開，取代數字鍵區；再點一次收合
        + '<LinearLayout android:id="@+id/calc_mpanel" android:layout_width="match_parent" android:layout_height="0dp" android:layout_weight="1" '
          'android:orientation="vertical" android:visibility="gone" android:layout_marginTop="8dp" android:background="@drawable/bg_display" '
          'android:paddingStart="12dp" android:paddingEnd="12dp" android:paddingTop="8dp" android:paddingBottom="8dp">'
        + '<LinearLayout android:layout_width="match_parent" android:layout_height="wrap_content" android:orientation="horizontal">'
        + tv('calc_mtitle', 13, 'amber', text='記憶紀錄') + tv('calc_mclose', 13, 'accent', 'android:gravity="end" android:layout_weight="1"', w='0dp', text='收合 ▴')
        + '</LinearLayout>'
        + tv('calc_mlog', 13, 'ink_soft', 'android:gravity="bottom|end" android:lineSpacingExtra="4dp" android:fontFamily="sans-serif"', w='match_parent', h='0dp').replace('android:maxLines="1"', 'android:maxLines="14" android:layout_weight="1" android:layout_marginTop="4dp"')
        + '</LinearLayout>'
        + '</LinearLayout>')

fx_chips = ''.join(row([chip(f'fx_c{r*5+c}') for c in range(5)], h='wrap_content', weight='0').replace('<LinearLayout ', f'<LinearLayout android:id="@+id/fx_row{r}" ', 1) for r in range(2))
fx = ('<LinearLayout android:layout_width="match_parent" android:layout_height="match_parent" android:orientation="vertical">'
      '<LinearLayout android:layout_width="match_parent" android:layout_height="wrap_content" android:orientation="vertical" android:background="@drawable/bg_display" '
      'android:paddingStart="12dp" android:paddingEnd="12dp" android:paddingTop="8dp" android:paddingBottom="8dp">'
      '<LinearLayout android:layout_width="match_parent" android:layout_height="wrap_content" android:orientation="horizontal">'
      + tv('fx_from', 12, 'mute') + tv('fx_rate', 12, 'amber', 'android:gravity="end" android:layout_weight="1" android:ellipsize="end"', w='0dp') +
      '</LinearLayout>'
      + tv('fx_amount', 26, 'ink', 'android:gravity="end" android:fontFamily="sans-serif-light" android:autoSizeTextType="uniform" android:autoSizeMinTextSize="14dp" android:autoSizeMaxTextSize="26dp"', w='match_parent', h='36dp')
      + tv('fx_result', 30, 'accent', 'android:gravity="end" android:autoSizeTextType="uniform" android:autoSizeMinTextSize="14dp" android:autoSizeMaxTextSize="30dp"', w='match_parent', h='40dp')
      + '</LinearLayout>'
      + '<LinearLayout android:layout_width="match_parent" android:layout_height="wrap_content" android:orientation="vertical" android:layout_marginTop="5dp">' + fx_chips + '</LinearLayout>'
      + grid('fx', [['7', '8', '9', '⌫'], ['4', '5', '6', 'C'], ['1', '2', '3', '⇄'], ['00', '0', '.', '帶入計算機結果']])
      + '</LinearLayout>')

stores = row([chip(f'st{i}', bg='bg_chip_st') for i in range(5)], h='wrap_content', weight='0') + \
         row([chip('st5', bg='bg_chip_st'), chip('st6', bg='bg_chip_st'), chip('led_other', '其他　輸入店名', 'bg_oth', 'accent', weight='3')], h='wrap_content', weight='0')
paysplit = row([chip('pay_z', '倬付', 'bg_chip_pay', 'amber_soft'), chip('pay_j', '姬付', 'bg_chip_pay', 'amber_soft'),
                '<FrameLayout android:layout_width="6dp" android:layout_height="1dp" />',
                chip('sp_h', '平分', 'bg_chip_sp', 'violet_soft'), chip('sp_z', '倬請', 'bg_chip_sp', 'violet_soft'), chip('sp_j', '姬請', 'bg_chip_sp', 'violet_soft')],
               h='wrap_content', weight='0')
left = ''.join(row([key('ledger', k) for k in r]) for r in [['7', '8', '9'], ['4', '5', '6'], ['1', '2', '3'], ['00', '0', '詳細']])
right = key('ledger', '⌫', w='match_parent', h='0dp') + key('ledger', 'C', w='match_parent', h='0dp') + key('ledger', '送出', w='match_parent', h='0dp', weight='2')
ledger = ('<LinearLayout android:layout_width="match_parent" android:layout_height="match_parent" android:orientation="vertical">'
          '<LinearLayout android:layout_width="match_parent" android:layout_height="50dp" android:orientation="horizontal" android:gravity="center_vertical" '
          'android:background="@drawable/bg_display" android:paddingStart="12dp" android:paddingEnd="12dp">'
          + tv('led_store', 14, 'ink_soft', 'android:layout_weight="1" android:ellipsize="end" android:fontFamily="sans-serif-medium"', w='0dp')
          + tv('led_amount', 30, 'ink', 'android:fontFamily="sans-serif-light" android:layout_marginStart="6dp"', text='$ 0') +
          '</LinearLayout>'
          '<LinearLayout android:layout_width="match_parent" android:layout_height="wrap_content" android:orientation="vertical" android:layout_marginTop="5dp">'
          + stores + paysplit + '</LinearLayout>'
          '<LinearLayout android:layout_width="match_parent" android:layout_height="0dp" android:layout_weight="1" android:orientation="horizontal" android:layout_marginTop="3dp">'
          '<LinearLayout android:layout_width="0dp" android:layout_height="match_parent" android:layout_weight="3" android:orientation="vertical">' + left + '</LinearLayout>'
          '<LinearLayout android:layout_width="0dp" android:layout_height="match_parent" android:layout_weight="1" android:orientation="vertical">' + right + '</LinearLayout>'
          '</LinearLayout></LinearLayout>')

records = ('<LinearLayout android:layout_width="match_parent" android:layout_height="match_parent" android:orientation="vertical">'
           '<LinearLayout android:layout_width="match_parent" android:layout_height="wrap_content" android:orientation="horizontal" android:gravity="bottom" android:paddingStart="4dp" android:paddingEnd="4dp" android:paddingBottom="6dp">'
           + tv('rec_label', 12, 'mute', text='倬預付餘額') + tv('rec_balance', 22, 'ok_ink', 'android:gravity="end" android:layout_weight="1"', w='0dp', text='—') +
           '</LinearLayout>'
           '<FrameLayout android:layout_width="match_parent" android:layout_height="0dp" android:layout_weight="1">'
           '<ListView android:id="@+id/rec_list" android:layout_width="match_parent" android:layout_height="match_parent" android:divider="@color/line" android:dividerHeight="1dp" />'
           + tv('rec_empty', 13, 'mute', 'android:gravity="center" android:maxLines="3"', w='match_parent', h='match_parent', text='還沒有紀錄') .replace('android:maxLines="1" ', '') +
           '</FrameLayout>'
           + tv('rec_footer', 12, 'accent', 'android:gravity="center" android:paddingTop="8dp"', w='match_parent', text='最近 10 筆・點一筆到 APP 修改') +
           '</LinearLayout>')

tabs = ''
for i, (icon, label) in enumerate([('ic_tab_calc', '計算'), ('ic_tab_fx', '匯率'), ('ic_tab_ledger', '記帳'), ('ic_tab_records', '紀錄')]):
    tabs += (f'<LinearLayout android:id="@+id/tab{i}" android:layout_width="44dp" android:layout_height="68dp" android:layout_marginTop="4dp" android:layout_marginBottom="4dp" '
             f'android:orientation="vertical" android:gravity="center" android:contentDescription="{label}">'
             f'<ImageView android:id="@+id/tab{i}_icon" android:layout_width="20dp" android:layout_height="20dp" android:src="@drawable/{icon}" />'
             f'<TextView android:id="@+id/tab{i}_text" android:layout_width="wrap_content" android:layout_height="wrap_content" android:layout_marginTop="3dp" '
             f'android:text="{label}" android:textSize="11dp" android:textColor="@color/mute" /></LinearLayout>')

xml = (f'<?xml version="1.0" encoding="utf-8"?>\n<!-- 由 tools/gen_widget_layout.py 產生，不要手改 -->\n'
       f'<LinearLayout {A} android:id="@+id/root" android:layout_width="match_parent" android:layout_height="match_parent" android:orientation="horizontal" '
       f'android:background="@drawable/bg_widget" android:paddingStart="12dp" android:paddingTop="12dp" android:paddingBottom="12dp" android:paddingEnd="8dp">'
       f'<ViewFlipper android:id="@+id/flipper" android:layout_width="0dp" android:layout_height="match_parent" android:layout_weight="1">'
       + calc + fx + ledger + records +
       '</ViewFlipper>'
       '<LinearLayout android:layout_width="44dp" android:layout_height="match_parent" android:layout_marginStart="8dp" android:orientation="vertical" android:gravity="center">'
       + tabs + '</LinearLayout></LinearLayout>\n')
io.open(os.path.join(ROOT, 'app/src/main/res/layout/widget_main.xml'), 'w', encoding='utf-8', newline='\n').write(xml)

kt = ['package tw.hoonsor.calculator.widget', '', 'import tw.hoonsor.calculator.R', '',
      '/** 由 tools/gen_widget_layout.py 產生，不要手改：每頁的按鍵（標籤 → view id） */', 'object WidgetKeys {']
for page in ('calc', 'fx', 'ledger'):
    items = ', '.join(f'"{l}" to R.id.{i}' for p, l, i in keys if p == page)
    kt.append(f'    val {page}: List<Pair<String, Int>> = listOf({items})')
kt.append('}')
io.open(os.path.join(ROOT, 'app/src/main/java/tw/hoonsor/calculator/widget/WidgetKeys.kt'), 'w', encoding='utf-8', newline='\n').write('\n'.join(kt) + '\n')
print('ok', len(keys), 'keys')
