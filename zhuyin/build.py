#!/usr/bin/env python3
"""從 android/trime.custom.yaml 產生注音版鍵盤設定：外觀、英文鍵盤、符號頁照用，只換中文鍵盤和工具列。
用法：build.py <輸出檔>"""
import pathlib, re, sys

src = (pathlib.Path(__file__).parent.parent / "android/trime.custom.yaml").read_text()

# 每格：英數鍵＋注音＋長按符號（標在右上角）。第二～四排的符號跟小鶴鍵盤同一個位置
ROWS = [
    "1ㄅ【 2ㄉ】 3ˇ《 4ˋ》 5ㄓ〈 6ˊ〉 7˙“ 8ㄚ” 9ㄞ· 0ㄢ— -ㄦ|",
    "qㄆ% wㄊ~ eㄍ… rㄐ「 tㄔ」 yㄗ『 uㄧ』 iㄛ$ oㄟ^ pㄣ&",
    "aㄇ@ sㄋ* dㄎ+ fㄑ- gㄕ= hㄘ/ jㄨ# kㄜ（ lㄠ） ;ㄤ[",
    "zㄈ\" xㄌ： cㄏ' vㄒ_ bㄖ； nㄙ! mㄩ? ,ㄝ< .ㄡ> /ㄥ]",
]
# 第二～四排最右邊那一顆
LAST = [None, ("?", "？", "、"), ("!", "！", "～"), None]


def q(c):
    return "'" + c.replace("'", "''") + "'"


# 每個字在按鍵正中間要挪多少（sp）：字形本身有高有低（聲調偏上），在 Y21 截圖逐顆量出來的
OFFSET = {
    '1': (0.6, -1.3), '2': (0.1, -1.3), '3': (0.1, -1.3), '4': (0.1, -1.3), '5': (0.1, -1.3), '6': (-0.3, -1.3), '7': (0.1, -1.3), '8': (0.1, -1.3), '9': (-0.3, -1.3), '0': (-0.3, -1.3),
    'ㄅ': (-0.1, -0.8), 'ㄉ': (0.9, -0.8), 'ˇ': (0.6, 3.4), 'ˋ': (0.6, 4.0), 'ㄓ': (0.6, -0.8), 'ˊ': (1.1, 4.4), '˙': (1.2, -0.8), 'ㄚ': (1.1, -1.2), 'ㄞ': (1.5, -1.4), 'ㄢ': (1.5, -1.4), 'ㄦ': (0.4, -1.2),
    'ㄆ': (0.9, -0.8), 'ㄊ': (0.3, -0.8), 'ㄍ': (0.6, -0.8), 'ㄐ': (0.7, -1.2), 'ㄔ': (1.2, -0.8), 'ㄗ': (0.7, -1.8), 'ㄧ': (1.2, -0.8), 'ㄛ': (1.4, -1.4), 'ㄟ': (1.5, -1.3), 'ㄣ': (1.7, -1.2), '？': (0.8, -1.2),
    'ㄇ': (-0.1, -1.3), 'ㄋ': (0.1, -1.4), 'ㄎ': (0.2, -1.4), 'ㄑ': (0.7, -0.8), 'ㄕ': (1.6, -1.8), 'ㄘ': (0.7, -0.8), 'ㄨ': (1.2, -1.2), 'ㄜ': (1.5, -0.8), 'ㄠ': (0.6, -1.3), 'ㄤ': (1.7, -0.8), '！': (0.8, -1.2),
    'ㄈ': (-0.6, -1.3), 'ㄌ': (0.4, -0.8), 'ㄏ': (0.7, -1.8), 'ㄒ': (0.6, -1.8), 'ㄖ': (0.7, -1.3), 'ㄙ': (0.6, -0.8), 'ㄩ': (1.2, -1.3), 'ㄝ': (1.1, -0.8), 'ㄡ': (1.6, -1.8), 'ㄥ': (1.5, -0.8),
}

# 角落小符號挪多少（sp）：字形空白不一樣，逐顆貼齊右上角，才不會擋到注音字
SYM_OFFSET = {
    'ㄅ': (5.2, -6.7), 'ㄉ': (11.6, -6.7), 'ˇ': (5.7, -7.1), 'ˋ': (11.0, -7.1), 'ㄓ': (5.9, -7.5), 'ˊ': (11.8, -7.1), '˙': (9.0, -7.9), 'ㄚ': (9.8, -7.9),
    'ㄞ': (10.7, -11.2), 'ㄢ': (7.6, -12.0), 'ㄦ': (10.3, -5.9), 'ㄆ': (6.0, -7.9), 'ㄊ': (7.6, -11.6), 'ㄍ': (6.3, -10.4), 'ㄐ': (5.3, -6.7), 'ㄔ': (12.0, -9.5),
    'ㄗ': (6.0, -6.7), 'ㄧ': (11.9, -9.5), 'ㄛ': (9.0, -6.7), 'ㄟ': (9.5, -8.3), 'ㄣ': (8.4, -7.9), '？': (12.3, -13.2), 'ㄇ': (6.0, -7.9), 'ㄋ': (8.0, -7.9),
    'ㄎ': (7.8, -9.9), 'ㄑ': (8.9, -11.6), 'ㄕ': (8.7, -10.8), 'ㄘ': (9.2, -7.5), 'ㄨ': (7.8, -7.9), 'ㄜ': (6.5, -7.1), 'ㄠ': (13.2, -6.7), 'ㄤ': (10.5, -7.5),
    '！': (6.2, -9.9), 'ㄈ': (8.4, -7.9), 'ㄌ': (9.2, -8.3), 'ㄏ': (9.4, -7.9), 'ㄒ': (8.1, -15.2), 'ㄖ': (9.6, -8.3), 'ㄙ': (10.0, -7.9), 'ㄩ': (9.0, -7.9),
    'ㄝ': (9.0, -9.9), 'ㄡ': (8.7, -9.9), 'ㄥ': (10.9, -7.5),
}

SMALL = {'@': 7.2, '$': 7.2, '#': 7.2, '『': 7.2}  # 這幾個比較寬，照一般大小會貼到旁邊的注音


def sym_off(label):
    x, y = SYM_OFFSET[label]
    return f"key_symbol_offset_x: {x}, key_symbol_offset_y: {y}"


def off(label):
    x, y = OFFSET.get(label, (0.1, 0.1))  # 0 會被同文當成沒設
    return f"key_text_offset_x: {x}, key_text_offset_y: {y}"


presets = {}


def commit(c):
    """直接打出符號的鍵：不經過注音（- / ; 這些在注音裡是 ㄦ ㄥ ㄤ）"""
    name = f"Zy_{ord(c):x}"
    presets[name] = f"  preset_keys/{name}: {{label: {q(c)}, commit: {q('...' if c == '…' else c)}, functional: true}}"  # true＝角落字由 label_symbol 畫，位置才調得動
    return name


keys = [f"{{click: {commit(d)}, label: '{d}', key_text_size: 16.2, {off(d)}, label_symbol: ' ', width: 10, height: 30}}" for d in "1234567890"]
for row, last in zip(ROWS, LAST):
    for k, zy, sym in row.split():
        keys.append(f"{{click: {q(k)}, label: '{zy}', key_text_size: 16.2, {off(zy)}, {sym_off(zy)}, label_symbol: {q(sym)}, symbol_text_size: {SMALL.get(sym, 9)}, long_click: {commit(sym)}, swipe_up: {commit(sym)}, width: 9.09}}")
    if last:
        k, label, sym = last
        keys.append(f"{{click: '{k}', label: '{label}', key_text_size: 16.2, {off(label)}, {sym_off(label)}, label_symbol: {q(sym)}, symbol_text_size: 9, long_click: {commit(sym)}, width: 9.1, key_back_color: fn_back}}")
keys.append("{click: BackSpace, label_symbol: ' ', key_text_size: 20, width: 9.1, key_back_color: fn_back}")
FN = "key_back_color: fn_back"
keys += [
    f"{{click: Keyboard_symbols, label_symbol: ' ', key_text_size: 10.8, width: 15, {FN}}}",
    f"{{click: Keyboard_number, label_symbol: ' ', key_text_size: 10.8, width: 12, {FN}}}",
    f"{{click: '<', label: '，', long_click: Half_comma, label_symbol: ' ', width: 10, {FN}}}",
    "{click: space, label: ' ', label_symbol: ' ', hint: '注音', long_click: Voice_input, swipe_left: Left, swipe_right: Right, width: 26}",
    f"{{click: '>', label: '。', long_click: Half_period, label_symbol: ' ', width: 10, {FN}}}",
    "{click: To_english, label: '中', label_symbol: ' ', hint: '英', key_text_size: 17, symbol_text_size: 10, key_text_offset_x: -7, key_text_offset_y: -4, key_hint_offset_x: 9, key_hint_offset_y: -7, key_symbol_color: dim_gray, width: 12, key_back_color: fn_back}",
    f"{{click: Return, label_symbol: ' ', key_text_size: 24, width: 15, {FN}}}",
]
kb = "\n".join(presets.values()) + """
  "preset_keyboards/default": &kb
    name: 注音
    author: rime-config
    width: 9.09
    height: 37
    ascii_mode: 0
    reset_ascii_mode: true
    lock: true
    symbol_text_size: 10
    key_symbol_offset_x: 9
    key_symbol_offset_y: -3
    key_hint_offset_y: 5
    keys:
""" + "\n".join("      - " + k for k in keys) + "\n"


def once(pat, new, s, flags=re.S | re.M):
    out, n = re.subn(pat, lambda m: new, s, flags=flags)
    if n != 1:
        sys.exit(f"build.py：找不到（或不只一處）要換的段落：{pat[:60]}（{n} 處）。android/trime.custom.yaml 改過版面，這裡要跟著改")
    return out


# 中文鍵盤整段換掉（到英文鍵盤前的說明為止）
src = once(r'^  "preset_keyboards/default": &kb\n.*?(?=^  # [^\n]*\n  "preset_keyboards/english"|^  "preset_keyboards/english")', kb, src)
# 12-29 淺色浮雕只改拼音、雙拼的預設；注音鍵盤沒說要換，預設留原本的深色，浮雕在設定裡選得到
src = once(r"^  preset_color_schemes/default:", "  preset_color_schemes/emboss_light:", src)
src = once(r"^  preset_color_schemes/sogou_dark:", "  preset_color_schemes/default:", src)
# 數字頁：注音模式下數字鍵會變注音，所以固定英數
src = once(r"^    name: 仿搜狗數字\n", "    name: 數字\n    ascii_mode: 1\n    reset_ascii_mode: true\n", src)
# 多一排數字，整個鍵盤加高
src = once(r"^  style/keyboard_height: 255[^\n]*\n", "  style/keyboard_height: 240\n", src)
# 候選字欄縮成一半（12-20 使用者）：總高 42＋28＝70 → 35。注音碼改顯示在輸入框（嵌入式預編輯模式＝預編輯碼），整欄都給候選字，才不會切到或重疊
for name, value in (("candidate_text_size", 18), ("candidate_view_height", 35), ("comment_height", 0)):
    src = once(rf"^  style/{name}: [^\n]*\n", f"  style/{name}: {value}\n", src)
# 繁簡切換：注音方案的開關叫 zh_hans（開＝簡體），跟小鶴相反
src = once(r"^  preset_keys/Trad_switch: [^\n]*\n", "  preset_keys/Trad_switch: {toggle: zh_hans, send: SWITCH_CHARSET, states: [繁, 簡]}\n", src)
src = once(r'option_styles: \["簡", "繁"\]', 'option_styles: ["繁", "簡"]', src)
src += '\n  "preset_keyboards/bopomofo_tw": *kb\n  "preset_keyboards/bopomofo": *kb\n'
pathlib.Path(sys.argv[1]).write_text("# 由 zhuyin/build.py 產生，不要直接改\n" + src)
