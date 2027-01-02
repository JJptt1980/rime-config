# 筆電上跑：install.ps1 -Setup 安裝檔 -Pack 設定包夾 [-Words]
# 第一塊（不加 -Words）：裝小狼毫、放設定、部署。第二塊（-Words）：匯入個人詞庫
param([string]$Setup, [Parameter(Mandatory)][string]$Pack, [switch]$Words)
$ErrorActionPreference = 'Stop'
$sha = 'f2eebdc008df4516a3392fb581885974a1af4a66aef8609bbdc9f7910b9943a8'
function Dir { foreach ($k in 'HKLM:\SOFTWARE\Rime\Weasel', 'HKLM:\SOFTWARE\WOW6432Node\Rime\Weasel') { $d = (Get-ItemProperty $k -ErrorAction SilentlyContinue).InstallDir; if ($d) { return $d } } }
function Run($exe, $a) { $p = Start-Process $exe $a -PassThru -Wait; "$(Split-Path $exe -Leaf) $a -> $($p.ExitCode)" }
$user = "$env:APPDATA\Rime"
if (-not $Words) {
  if (-not (Dir)) {
    if ((Get-FileHash $Setup -Algorithm SHA256).Hash -ne $sha) { throw '安裝檔雜湊不對，沒有裝' }
    Run $Setup '/S /T'
  }
  $d = Dir; if (-not $d) { throw '小狼毫沒裝成' }
  if ((Test-Path $user) -and (Get-ChildItem $user)) { Copy-Item $user "$user.bak-$(Get-Date -f yyyyMMddHHmmss)" -Recurse }
  New-Item $user -ItemType Directory -Force | Out-Null
  Copy-Item "$Pack\Rime\*" $user -Recurse -Force
  Run "$d\WeaselDeployer.exe" '/deploy'
} else {
  $d = Dir
  Run "$d\WeaselDeployer.exe" '/sync'
}
# 匯入的次序要重開服務才生效
Run "$d\WeaselServer.exe" '/quit'; Start-Process "$d\WeaselServer.exe"
Get-ChildItem "$user\build" -Filter 'rime_ice*' | Select-Object Name, Length
