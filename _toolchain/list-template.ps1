Add-Type -AssemblyName System.IO.Compression.FileSystem
$z = [System.IO.Compression.ZipFile]::OpenRead('D:\Python\IconPackStudio\app\assets\iconpack_template.apk')
$z.Entries | Where-Object { $_.FullName -notmatch '/ic_[0-9]{3}\.png$' } | Select-Object FullName, Length | Format-Table -AutoSize
$z.Dispose()
