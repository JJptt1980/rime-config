// 圈選文字 → 右鍵「服務」或快速鍵 → 加入快速片語／收藏夾（12-17 使用者要求）
import AppKit
import Foundation

struct Incoming: Equatable {
    let isPhrase: Bool
    let text: String
}

final class Inbox: ObservableObject {
    static let shared = Inbox()
    @Published var pending: Incoming?
}

/// 中文 → 拼音音節（不含聲調，ü 寫成 v）；裡面有不是中文的字就回空的，讓使用者自己填代碼
func syllables(_ text: String) -> [String] {
    let han = text.filter { !$0.isWhitespace && !$0.isPunctuation && !$0.isSymbol }
    if han.isEmpty || han.range(of: "^\\p{Han}+$", options: .regularExpression) == nil { return [] }
    let m = NSMutableString(string: han)
    CFStringTransform(m, nil, kCFStringTransformMandarinLatin, false)
    let v = (m as String).decomposedStringWithCanonicalMapping.replacingOccurrences(of: "u\u{0308}", with: "v", options: .literal)
    let plain = String(v.unicodeScalars.filter { !CharacterSet.nonBaseCharacters.contains($0) })
    let s = plain.lowercased().split(separator: " ").map(String.init)
    return s.allSatisfy({ $0.range(of: "^[a-z]+$", options: .regularExpression) != nil }) ? s : []
}

func quanpin(_ text: String) -> String { syllables(text).joined() }

let flypyFinals: [String: String] = [
    "iu": "q", "ei": "w", "e": "e", "uan": "r", "ue": "t", "ve": "t", "un": "y", "u": "u", "i": "i", "uo": "o", "o": "o",
    "ie": "p", "a": "a", "ong": "s", "iong": "s", "ai": "d", "en": "f", "eng": "g", "ang": "h", "an": "j", "uai": "k", "ing": "k",
    "uang": "l", "iang": "l", "ou": "z", "ua": "x", "ia": "x", "ao": "c", "ui": "v", "v": "v", "in": "b", "iao": "n", "ian": "m",
]

/// 小鶴雙拼
func flypy(_ text: String) -> String {
    var out = ""
    for s in syllables(text) {
        if "aoe".contains(s.first!) {
            out += s.count == 1 ? s + s : s.count == 2 ? s : String(s.first!) + (flypyFinals[s] ?? "")
            continue
        }
        let two = ["zh": "v", "ch": "i", "sh": "u"][String(s.prefix(2))]
        guard let f = flypyFinals[String(s.dropFirst(two == nil ? 1 : 2))] else { return "" }
        out += (two ?? String(s.first!)) + f
    }
    return out
}

final class AppDelegate: NSObject, NSApplicationDelegate {
    func applicationDidFinishLaunching(_ n: Notification) { NSApp.servicesProvider = self }
    func applicationShouldTerminateAfterLastWindowClosed(_ a: NSApplication) -> Bool { true }

    private func take(_ pb: NSPasteboard, _ isPhrase: Bool, _ error: AutoreleasingUnsafeMutablePointer<NSString>) {
        guard let t = pb.string(forType: .string)?.trimmingCharacters(in: .whitespacesAndNewlines), !t.isEmpty else {
            error.pointee = "沒有圈選到文字"
            return
        }
        Inbox.shared.pending = Incoming(isPhrase: isPhrase, text: t)
        NSApp.activate(ignoringOtherApps: true)
    }

    /// jjphrase://add?text=…（Hammerspoon 快速鍵用）；只帶進輸入框，要使用者按儲存才會寫檔
    func application(_ a: NSApplication, open urls: [URL]) {
        guard let u = urls.first, u.host == "add",
              let t = URLComponents(url: u, resolvingAgainstBaseURL: false)?.queryItems?.first(where: { $0.name == "text" })?.value?
              .trimmingCharacters(in: .whitespacesAndNewlines), !t.isEmpty else { return }
        Inbox.shared.pending = Incoming(isPhrase: true, text: t)
        NSApp.activate(ignoringOtherApps: true)
    }

    @objc func addPhrase(_ pb: NSPasteboard, userData: String, error: AutoreleasingUnsafeMutablePointer<NSString>) { take(pb, true, error) }
    @objc func addCollection(_ pb: NSPasteboard, userData: String, error: AutoreleasingUnsafeMutablePointer<NSString>) { take(pb, false, error) }
}

/// PhraseApp --selftest：只測代碼轉換，不開視窗、不碰檔案
func selftest() -> Never {
    let cases = [("完整的", "wanzhengde", "wjvgde"), ("幹你娘", "ganniniang", "gjninl"), ("權限", "quanxian", "qrxm"), ("女兒", "nver", "nver"),
                 ("昂首", "angshou", "ahuz"), ("阿嬤", "ama", "aama"), ("鹹酥雞", "xiansuji", "xmsuji"), ("雄壯", "xiongzhuang", "xsvl"),
                 ("學略", "xuelve", "xtlt"), ("台灣，", "taiwan", "tdwj"), ("hello", "", ""), ("去7-11", "", "")]
    var bad = 0
    for (t, q, f) in cases where quanpin(t) != q || flypy(t) != f {
        bad += 1
        print("❌ \(t)：全拼 \(quanpin(t))（要 \(q)）　雙拼 \(flypy(t))（要 \(f)）")
    }
    if testDir != nil { // 有指定測試資料夾才測存檔：同一則加兩次只能有一份
        let st = Store(isPhrase: true)
        let n = st.items.count
        st.add(["zzta", "zztb"], "自測")
        st.add(["zzta", "zztb"], "自測")
        st.load()
        if st.items.count != n + 2 { bad += 1; print("❌ 重複加入：多了 \(st.items.count - n) 筆（要 2）") }
    }
    print(bad == 0 ? "✅ \(cases.count) 組代碼都對" : "\(bad) 組不對")
    exit(bad == 0 ? 0 : 1)
}
