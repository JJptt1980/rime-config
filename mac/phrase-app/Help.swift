// 使用說明分頁（12-18 使用者：「這些說明可以放進去 app 我會忘記」「怎麼刪除記得的詞也放在 app 裡」）
// 改了快速鍵或刪詞的按法，這裡要一起改。Mac 刪詞三種情況都用鼠鬚管的引擎在複製的資料夾實測過。
import SwiftUI

struct HelpSection: Identifiable {
    let id: String // 標題
    let rows: [(String, String)] // 左：在哪裡　右：怎麼做
    var note = ""
}

let helpSections = [
    HelpSection(id: "圈選文字，加進片語（Mac）", rows: [
        ("任何 App（包括 Claude）", "圈選文字，按 Control ＋ Command ＋ P"),
        ("有「服務」的 App", "圈選後按右鍵 → 服務 → 加入快速片語，或加入收藏夾"),
        ("跳出新增視窗後", "看一下代碼，可以改短，按「儲存」才會加入；手機會自動同步"),
    ], note: "破音字的代碼可能不對，要看一眼。文字裡有英文或數字時，代碼要自己填。右鍵找不到這兩項，把那個 App 關掉重開。"),
    HelpSection(id: "刪除輸入法記住的詞", rows: [
        ("Mac", "打出那個詞，按右方向鍵選到它，先不要送出，按 Shift ＋ 退格鍵"),
        ("手機", "長按候選字，不要拖動，放開後點「忘記該詞」"),
    ], note: "Mac 和手機要各刪一次；只刪一邊，同步後可能又出現。輸入法自己學會的詞會消失；內建詞庫本來就有的詞不會消失，只會往後排。"),
    HelpSection(id: "刪除自己加的片語", rows: [
        ("Mac", "在這個 App 的清單裡，對那一則按右鍵 → 刪除"),
        ("手機", "打開「同文改」→ 快速片語或收藏夾 → 點那一則 → 刪除"),
    ], note: "在一邊刪，另一邊同步後會跟著刪。打字時按 Shift ＋ 退格鍵，刪不掉快速片語。"),
    HelpSection(id: "Mac 打字（全拼）", rows: [
        ("選字", "空白鍵選反白的那個，數字 1～9 直接選，左右方向鍵移動"),
        ("翻頁", "下方向鍵或 = 是下一頁，上方向鍵或 - 是上一頁"),
        ("打英文", "打完按 Enter，送出的就是英文字母"),
        ("切換中英", "按一下左邊的 Shift"),
    ]),
    HelpSection(id: "Mac 打代碼，直接出結果", rows: [
        ("rq、sj、xq", "今天日期、現在時間、星期幾"),
        ("nl", "今天的農曆；查別天打大寫 N 加日期，例：N20261218"),
        ("cC 加算式", "計算機，例：cC1+2"),
        ("R 加數字", "中文大寫金額，例：R123"),
        ("uU 加拼音", "不會唸的字，拆開打，例：三個牛打 uUniuniuniu 會出現「犇」"),
    ]),
    HelpSection(id: "Mac 用講的", rows: [
        ("鍵盤", "按 Option ＋ 空白鍵開始講，再按一次結束"),
        ("滑鼠", "按住滾輪講話，放開就送出"),
    ], note: "字沒有進到輸入格時，按 Command ＋ V 貼上。"),
    HelpSection(id: "手機鍵盤（小鶴雙拼）", rows: [
        ("用講的", "按住麥克風，或長按空白鍵，講完放開"),
        ("調候選字順序", "長按候選字，拖到想要的位置；放開後等十幾秒再打字"),
        ("數字和符號", "長按字母，或在字母上往上滑，打出右上角的小字"),
        ("半形逗號、句號", "長按逗號或句號"),
        ("移動游標", "在空白鍵上往左或往右滑"),
        ("切換中英", "按「中／英」鍵"),
        ("剪貼簿、常用語", "沒在打字時，點鍵盤最上面那排的圖示"),
        ("打開同文改的設定", "長按最上面那排的剪貼簿圖示"),
    ]),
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
