-- 12-17 圈選文字按 ⌃⌘P（Control＋Command＋P）→ 打開「片語收藏」新增視窗，文字和代碼先填好
-- Claude 這類 App 的右鍵選單別的程式加不進去，所以用快速鍵；由 ~/.hammerspoon/init.lua 最後一行載入
local BUNDLE = "tw.jjptt.phrase-collection"

local function send(text)
  text = (text or ""):gsub("^%s+", ""):gsub("%s+$", "")
  if text == "" then hs.alert.show("沒有圈選到文字", 2); return end
  hs.urlevent.openURLWithBundle("jjphrase://add?text=" .. hs.http.encodeForQuery(text), BUNDLE)
end

local function selectedByAX()
  local ok, t = pcall(function()
    local el = hs.axuielement.systemWideElement():attributeValue("AXFocusedUIElement")
    return el and el:attributeValue("AXSelectedText")
  end)
  return ok and type(t) == "string" and t or ""
end

phraseHotkey = hs.hotkey.bind({ "ctrl", "cmd" }, "p", nil, function()
  local t = selectedByAX()
  if t:match("%S") then send(t); return end
  -- 讀不到圈選內容的 App：借用一下複製，再把原本的剪貼簿放回去
  local old, n = hs.pasteboard.readAllData(), hs.pasteboard.changeCount()
  hs.eventtap.keyStroke({ "cmd" }, "c", 0)
  hs.timer.doAfter(0.3, function()
    if hs.pasteboard.changeCount() == n then send(""); return end
    local s = hs.pasteboard.getContents()
    hs.pasteboard.writeAllData(old)
    send(s)
  end)
end)
