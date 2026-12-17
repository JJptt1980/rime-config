// 使用說明分頁（12-18 使用者：「這些說明可以放進去 app 我會忘記」「怎麼刪除記得的詞也放在 app 裡」）
// 改了快速鍵或刪詞的按法，這裡要一起改。Mac 刪詞三種情況都用鼠鬚管的引擎在複製的資料夾實測過。
import SwiftUI

struct HelpSection: Identifiable {
    let id: String // 標題
    let rows: [(String, String)] // 左：在哪裡　右：怎麼做
    var note = ""
}

let helpSections = [
    HelpSection(id: "圈選文字，加進片語", rows: [
        ("任何 App（包括 Claude）", "圈選文字，按 Control ＋ Command ＋ P"),
        ("有「服務」的 App", "圈選後按右鍵 → 服務 → 加入快速片語，或加入收藏夾"),
        ("跳出新增視窗後", "看一下代碼，可以改短，按「儲存」才會加入；手機會自動同步"),
    ], note: "破音字的代碼可能不對，要看一眼。文字裡有英文或數字時，代碼要自己填。右鍵找不到這兩項，把那個 App 關掉重開。"),
    HelpSection(id: "刪除輸入法記住的詞", rows: [
        ("Mac", "打出那個詞，用方向鍵 ↓ 選到它，先不要送出，按 Shift ＋ 退格鍵"),
        ("手機", "長按候選字，不要拖動，放開後點「忘記該詞」"),
    ], note: "Mac 和手機要各刪一次；只刪一邊，同步後可能又出現。輸入法自己學會的詞會消失；內建詞庫本來就有的詞不會消失，只會往後排。"),
    HelpSection(id: "刪除自己加的片語", rows: [
        ("快速片語、收藏夾", "在這個 App 的清單裡，對那一則按右鍵 → 刪除；手機會跟著刪"),
    ], note: "打字時按 Shift ＋ 退格鍵，刪不掉快速片語，要在這裡刪。"),
]

struct HelpPane: View {
    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 26) {
                ForEach(helpSections) { s in
                    VStack(alignment: .leading, spacing: 10) {
                        Text(s.id).font(jj(20))
                        ForEach(s.rows, id: \.0) { r in
                            HStack(alignment: .top, spacing: 16) {
                                Text(r.0).font(jj(15)).foregroundStyle(.secondary).frame(width: 180, alignment: .leading)
                                Text(r.1).font(jj(16)).frame(maxWidth: .infinity, alignment: .leading)
                            }
                        }
                        if !s.note.isEmpty { Text(s.note).font(jj(14)).foregroundStyle(.secondary) }
                    }
                    .fixedSize(horizontal: false, vertical: true)
                }
            }
            .lineSpacing(3)
            .textSelection(.enabled)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(16)
        }
    }
}
