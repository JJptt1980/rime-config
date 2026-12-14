// 片語收藏：Mac 上編輯 Rime 的「快速片語」和「收藏夾」（12-14 使用者：Mac 也要有 App 入口，像手機一樣分欄位）
// 檔案：~/Library/Rime/sync/shared/custom_phrase.txt（文字<Tab>代碼<Tab>100）、收藏夾.txt（一行一則，換行寫 \n）
// 存檔後：片語會叫鼠鬚管重新部署；兩個檔都由 Syncthing 送到手機。
import AppKit
import CoreText
import SwiftUI

let sharedDir = FileManager.default.homeDirectoryForCurrentUser.appendingPathComponent("Library/Rime/sync/shared")
let phraseURL = sharedDir.appendingPathComponent("custom_phrase.txt")
let collectionURL = sharedDir.appendingPathComponent("收藏夾.txt")
let collectionHeader = "# 收藏夾：一行一則，第一行排最上面；換行寫 \\n。Mac 改完存檔，手機同步時會跟著變。"
let defaultPhraseHeader = ["# Rime table", "# coding: utf-8", "#@/db_name\tcustom_phrase.txt", "#@/db_type\ttabledb", "#@/db_version\t1", "# ---"]

func jj(_ size: CGFloat) -> Font { .custom("JJSans-Regular", size: size) }

struct Item: Identifiable, Equatable {
    let id = UUID()
    var code: String
    var text: String
    var rest: [String]? = nil // 原檔代碼後面的欄位（權重）；原本沒有就不加，新的才寫 100
}

func escape(_ s: String) -> String { s.replacingOccurrences(of: "\\", with: "\\\\").replacingOccurrences(of: "\n", with: "\\n") }
func unescape(_ s: String) -> String {
    var out = ""
    var it = Array(s)
    var i = 0
    while i < it.count {
        if it[i] == "\\", i + 1 < it.count, it[i + 1] == "n" || it[i + 1] == "\\" {
            out.append(it[i + 1] == "n" ? "\n" : "\\")
            i += 2
            continue
        }
        out.append(it[i])
        i += 1
    }
    it = []
    return out
}

final class Store: ObservableObject {
    let isPhrase: Bool
    @Published var items: [Item] = [] // 檔案順序；畫面倒過來顯示（最新的在上）
    @Published var status = ""
    var header: [String] = []
    var url: URL { isPhrase ? phraseURL : collectionURL }

    init(isPhrase: Bool) {
        self.isPhrase = isPhrase
        load()
    }

    func load() {
        guard let raw = try? String(contentsOf: url, encoding: .utf8) else {
            header = isPhrase ? defaultPhraseHeader : [collectionHeader]
            items = []
            return
        }
        let lines = raw.components(separatedBy: "\n")
        header = Array(lines.prefix { $0.hasPrefix("#") || (isPhrase && $0.trimmingCharacters(in: .whitespaces).isEmpty) })
        items = lines.dropFirst(header.count).compactMap { line in
            if line.trimmingCharacters(in: .whitespaces).isEmpty || line.hasPrefix("#") { return nil }
            if isPhrase {
                let p = line.components(separatedBy: "\t")
                return p.count >= 2 ? Item(code: p[1], text: p[0], rest: Array(p.dropFirst(2))) : nil
            }
            return Item(code: "", text: unescape(line))
        }
    }

    func save() {
        let body = items.map { isPhrase ? ([$0.text, $0.code] + ($0.rest ?? ["1000"])).joined(separator: "\t") : escape($0.text) }
        do {
            try FileManager.default.createDirectory(at: sharedDir, withIntermediateDirectories: true)
            try ((header + body).joined(separator: "\n") + "\n").write(to: url, atomically: true, encoding: .utf8)
            if isPhrase {
                redeploy()
                status = "已儲存，輸入法重新載入中；手機會自動同步"
            } else {
                status = "已儲存；手機會自動同步"
            }
        } catch {
            status = "存檔失敗：\(error.localizedDescription)"
        }
    }

    func redeploy() {
        let p = Process()
        p.executableURL = URL(fileURLWithPath: "/Library/Input Methods/Squirrel.app/Contents/MacOS/Squirrel")
        p.arguments = ["--reload"]
        try? p.run()
    }
}

struct EditSheet: View {
    let isPhrase: Bool
    @State var code: String
    @State var text: String
    let isNew: Bool
    let onSave: (String, String) -> Void
    let onDelete: () -> Void
    @Environment(\.dismiss) var dismiss
    @State private var err = ""
    @State private var askDelete = false

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            Text(isNew ? "新增" : "修改").font(jj(20))
            if isPhrase {
                Text("代碼（只能英文字母或數字，例：xsj）").font(jj(13)).foregroundStyle(.secondary)
                TextField("", text: $code).font(jj(16)).textFieldStyle(.roundedBorder)
                Text("文字（例：鹹酥雞）").font(jj(13)).foregroundStyle(.secondary)
                TextField("", text: $text).font(jj(16)).textFieldStyle(.roundedBorder)
            } else {
                Text("內容").font(jj(13)).foregroundStyle(.secondary)
                TextEditor(text: $text).font(jj(16)).frame(minHeight: 120)
                    .overlay(RoundedRectangle(cornerRadius: 6).stroke(.quaternary))
            }
            if !err.isEmpty { Text(err).font(jj(13)).foregroundStyle(.red) }
            HStack {
                if !isNew {
                    Button("刪除", role: .destructive) { askDelete = true }.font(jj(14))
                }
                Spacer()
                Button("取消") { dismiss() }.keyboardShortcut(.cancelAction).font(jj(14))
                Button("儲存") { trySave() }.keyboardShortcut(.defaultAction).font(jj(14))
            }
        }
        .padding(20)
        .frame(width: 420)
        .confirmationDialog("刪除「\(String(text.prefix(20)))」？", isPresented: $askDelete) {
            Button("刪除", role: .destructive) { onDelete(); dismiss() }
        }
    }

    func trySave() {
        let c = code.trimmingCharacters(in: .whitespaces).lowercased()
        var t = text.trimmingCharacters(in: .whitespacesAndNewlines)
        if isPhrase {
            t = t.components(separatedBy: CharacterSet(charactersIn: "\t\r\n")).joined(separator: " ")
            if c.isEmpty || c.range(of: "^[a-z0-9]+$", options: .regularExpression) == nil {
                err = "代碼只能用英文字母或數字，不能空白"
                return
            }
        }
        if t.isEmpty {
            err = isPhrase ? "文字不能空白" : "內容不能空白"
            return
        }
        onSave(c, t)
        dismiss()
    }
}

struct Editing: Identifiable {
    let id = UUID()
    let item: Item?
}

struct ListPane: View {
    @ObservedObject var store: Store
    @State private var editing: Editing?
    @State private var search = ""

    var shown: [Item] {
        let all = Array(store.items.reversed())
        let q = search.trimmingCharacters(in: .whitespaces)
        if q.isEmpty { return all }
        return all.filter { $0.code.localizedCaseInsensitiveContains(q) || $0.text.localizedCaseInsensitiveContains(q) }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack {
                Button(store.isPhrase ? "＋ 新增片語" : "＋ 新增一則") { editing = Editing(item: nil) }.font(jj(15))
                TextField("搜尋", text: $search).font(jj(14)).textFieldStyle(.roundedBorder).frame(maxWidth: 220)
                Spacer()
                Text("共 \(store.items.count) 則").font(jj(13)).foregroundStyle(.secondary)
            }
            Text(store.isPhrase ? "打代碼，候選字第一個就是這段文字。點兩下一則可以修改或刪除。" : "點兩下一則可以修改或刪除。")
                .font(jj(13)).foregroundStyle(.secondary)
            List(shown) { it in
                HStack(alignment: .top, spacing: 16) {
                    if store.isPhrase {
                        Text(it.code).font(jj(14)).foregroundStyle(.secondary).frame(width: 90, alignment: .leading)
                    }
                    Text(it.text).font(jj(16)).lineLimit(2)
                    Spacer()
                }
                .contentShape(Rectangle())
                .onTapGesture(count: 2) { editing = Editing(item: it) }
                .contextMenu {
                    Button("修改") { editing = Editing(item: it) }
                    Button("刪除", role: .destructive) {
                        store.items.removeAll { $0.id == it.id }
                        store.save()
                    }
                }
            }
            if !store.status.isEmpty { Text(store.status).font(jj(13)).foregroundStyle(.secondary) }
        }
        .padding(16)
        .sheet(item: $editing) { e in
            EditSheet(isPhrase: store.isPhrase, code: e.item?.code ?? "", text: e.item?.text ?? "", isNew: e.item == nil,
                      onSave: { c, t in
                          if let old = e.item, let i = store.items.firstIndex(where: { $0.id == old.id || ($0.code == old.code && $0.text == old.text) }) {
                              store.items[i].code = c
                              store.items[i].text = t
                          } else {
                              store.items.append(Item(code: c, text: t))
                          }
                          store.save()
                      },
                      onDelete: {
                          if let old = e.item { store.items.removeAll { $0.id == old.id || ($0.code == old.code && $0.text == old.text) } }
                          store.save()
                      })
        }
    }
}

struct ContentView: View {
    @StateObject var phrases = Store(isPhrase: true)
    @StateObject var collection = Store(isPhrase: false)

    var body: some View {
        TabView {
            ListPane(store: phrases).tabItem { Text("快速片語") }
            ListPane(store: collection).tabItem { Text("收藏夾") }
        }
        .padding(8)
        .frame(minWidth: 560, minHeight: 520)
        .onReceive(NotificationCenter.default.publisher(for: NSApplication.didBecomeActiveNotification)) { _ in
            // 切回來時重讀，拿到手機剛同步過來的版本
            phrases.load()
            collection.load()
        }
    }
}

@main
struct PhraseApp: App {
    init() {
        if let url = Bundle.main.url(forResource: "JJSans-Regular", withExtension: "ttf") {
            CTFontManagerRegisterFontsForURL(url as CFURL, .process, nil)
        }
    }

    var body: some Scene {
        WindowGroup("片語收藏") { ContentView() }
    }
}
