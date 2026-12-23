# 在 App 源码里按文字定位：不区分大小写，按“字面子串”搜，不用写正则
#
# 用法：
#   pwsh -NoProfile -File .\find-text.ps1 去白底
#   pwsh -NoProfile -File .\find-text.ps1 "使用说明"
#   pwsh -NoProfile -File .\find-text.ps1 未署名 -Context 1     # 顺带显示上下 1 行
param(
    [Parameter(Mandatory = $true, Position = 0)][string]$Text,
    [int]$Context = 0
)
$ErrorActionPreference = 'Stop'
Set-Location (Split-Path -Parent $MyInvocation.MyCommand.Path)

$roots = @("$PWD\app\java", "$PWD\app\res")
$files = Get-ChildItem -Path $roots -Recurse -File -Include *.java, *.xml -ErrorAction SilentlyContinue

$hit = 0
foreach ($f in $files) {
    $lines = Get-Content -LiteralPath $f.FullName -Encoding UTF8
    for ($i = 0; $i -lt $lines.Count; $i++) {
        if ($lines[$i].IndexOf($Text, [System.StringComparison]::OrdinalIgnoreCase) -ge 0) {
            $hit++
            $rel = $f.FullName.Replace("$PWD\", '')
            Write-Output ("{0}:{1}  {2}" -f $rel, ($i + 1), $lines[$i].Trim())
            for ($k = 1; $k -le $Context; $k++) {
                if ($i - $k -ge 0) { Write-Output ("             ↑ " + $lines[$i - $k].Trim()) }
                if ($i + $k -lt $lines.Count) { Write-Output ("             ↓ " + $lines[$i + $k].Trim()) }
            }
        }
    }
}

if ($hit -eq 0) {
    Write-Output "没找到「$Text」。换个更短的片段试试（比如只搜其中 2–4 个字），或确认它是不是拼出来的字符串。"
} else {
    Write-Output ""
    Write-Output "共 $hit 处。改完记得跑：pwsh -NoProfile -File .\build-release.ps1 -Version <新版本号>"
}
