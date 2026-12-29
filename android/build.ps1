# Builds and signs out\durian-care.apk plus out\version.json. Tools and the signing key live outside the repo.
param([string]$Repo = '', [string]$Tools = "$HOME\android-build")
$ErrorActionPreference = 'Stop'; $PSNativeCommandUseErrorActionPreference = $true
$here = $PSScriptRoot; $out = "$here\out"; $w = "$out\work"
$bt = "$Tools\sdk\build-tools\android-15"; $jar = "$Tools\sdk\platforms\android-35\android.jar"
$env:JAVA_HOME = (Get-ChildItem "$Tools\jdk" -Directory | Select-Object -First 1).FullName; $jb = "$env:JAVA_HOME\bin"
if ($Repo -and $Repo -notmatch '^[\w.-]+/[\w.-]+$') { throw 'Repo must look like owner/name' }
if (Test-Path $out) { Remove-Item -Recurse -Force $out }
New-Item -ItemType Directory -Force "$w\assets", "$w\gen\th\durian\care", "$w\classes", "$w\dex" | Out-Null
$v = Get-Content "$here\version.json" -Raw | ConvertFrom-Json

# page: same file as the web version, with the fonts taken from the app instead of the network
$html = Get-Content "$here\..\durian\index.html" -Raw
$page = $html -replace '<link rel="stylesheet" href="https://fonts\.googleapis[^>]*>', '<link rel="stylesheet" href="fonts.css">'
if ($page -eq $html) { throw 'font link not found' }
[IO.File]::WriteAllText("$w\assets\index.html", $page)
Copy-Item "$here\fonts\*", "$here\ai\*" "$w\assets"  # flat on purpose: aapt2 on Windows writes sub-folders with a backslash
[IO.File]::WriteAllText("$w\gen\th\durian\care\Config.java", "package th.durian.care;`nfinal class Config { static final String REPO = `"$Repo`"; }`n")

& "$bt\aapt2.exe" compile --dir "$here\res" -o "$w\res.zip"
& "$bt\aapt2.exe" link -o "$w\app.apk" -I $jar --manifest "$here\AndroidManifest.xml" --java "$w\gen" -A "$w\assets" --min-sdk-version 26 --target-sdk-version 34 --version-code $v.code --version-name $v.name "$w\res.zip"
$src = Get-ChildItem "$here\src", "$w\gen" -Recurse -Filter *.java | ForEach-Object FullName
& "$jb\javac.exe" -encoding UTF-8 -nowarn --release 11 -classpath $jar -d "$w\classes" $src
$cls = Get-ChildItem "$w\classes" -Recurse -Filter *.class | ForEach-Object FullName
& "$jb\java.exe" -cp "$bt\lib\d8.jar" com.android.tools.r8.D8 --release --lib $jar --min-api 26 --output "$w\dex" $cls
Push-Location "$w\dex"; try { & "$bt\aapt.exe" add "$w\app.apk" classes.dex | Out-Null } finally { Pop-Location }
& "$bt\zipalign.exe" -p 4 "$w\app.apk" "$w\aligned.apk"

# signing key: made once; every update must use the same one
$k = "$Tools\keys"; $env:KP = ''
if (-not (Test-Path "$k\durian.p12")) {
  New-Item -ItemType Directory -Force $k | Out-Null
  $env:KP = -join ((1..32) | ForEach-Object { '{0:x}' -f [Security.Cryptography.RandomNumberGenerator]::GetInt32(16) })
  [IO.File]::WriteAllText("$k\password.txt", $env:KP)
  & "$jb\keytool.exe" -genkeypair -keystore "$k\durian.p12" -storetype PKCS12 -alias durian -keyalg RSA -keysize 4096 -validity 10950 -dname 'CN=Durian Care' -storepass:env KP
}
$env:KP = [IO.File]::ReadAllText("$k\password.txt")
$apk = "$out\durian-care.apk"
& "$jb\java.exe" -jar "$bt\lib\apksigner.jar" sign --ks "$k\durian.p12" --ks-key-alias durian --ks-pass env:KP --out $apk "$w\aligned.apk"
$env:KP = ''
& "$jb\java.exe" -jar "$bt\lib\apksigner.jar" verify --verbose $apk | Select-String 'Verif|v2|v3'
$sha = (Get-FileHash $apk -Algorithm SHA256).Hash.ToLower()
[IO.File]::WriteAllText("$out\version.json", ([ordered]@{ code = $v.code; name = $v.name; notes = $v.notes; file = 'durian-care.apk'; sha256 = $sha } | ConvertTo-Json))
Remove-Item -Recurse -Force $w; Remove-Item "$out\*.idsig" -ErrorAction SilentlyContinue
"$apk $((Get-Item $apk).Length) bytes, update source: $(if ($Repo) { $Repo } else { 'none' })"
