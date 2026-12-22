$dstDir = 'D:\Doubao\deliverables'
Get-ChildItem -LiteralPath $dstDir -Filter '*.apk' | Remove-Item -Force
Copy-Item -LiteralPath 'D:\Python\IconPackStudio\dist\IconPackStudio-5.0.apk' -Destination (Join-Path $dstDir 'IconPackStudio-5.0.apk') -Force
Get-ChildItem -LiteralPath $dstDir | Select-Object Name, Length, LastWriteTime
