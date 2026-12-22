$src = 'D:\Python\IconPackStudio\_toolchain\PackInfoActivity.java'
$dst = 'D:\Python\IconPackStudio\pack_template\java\com\iconpack\studio\generated\PackInfoActivity.java'
Copy-Item -LiteralPath $src -Destination $dst -Force
$b = [System.IO.File]::ReadAllBytes($dst)
"first3: {0} {1} {2}" -f $b[0], $b[1], $b[2]
$t = [System.Text.Encoding]::UTF8.GetString($b)
"has 图标包: " + $t.Contains('图标包')
"has 未署名: " + $t.Contains('未署名')
