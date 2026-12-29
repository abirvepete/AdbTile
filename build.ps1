#requires -Version 7.4
$ErrorActionPreference="Stop"
$PSNativeCommandUseErrorActionPreference=$true
Set-Location $PSScriptRoot
$b=".\sdk\android-14"
$j=".\sdk\android-34\android.jar"
New-Item -Force -ItemType Directory out, "$HOME\.android" | Out-Null
javac -encoding UTF-8 --release 8 -d out/tests HotspotRequest.java tests/ConsentTest.java
java -cp out/tests cn.abirve.adbtile.ConsentTest
$key="$HOME\.android\abirve-adbtile.jks"
try {
    if (!(Test-Path $key)) {
        $env:TILEPASS=[Guid]::NewGuid().ToString("N")
        $env:TILEPASS | ConvertTo-SecureString -AsPlainText -Force | ConvertFrom-SecureString | Set-Content "$key.dpapi"
        keytool -genkeypair -keystore $key -storepass:env TILEPASS -keypass:env TILEPASS -alias tile -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=ADB Tile"
    }
    $env:TILEPASS=ConvertTo-SecureString (Get-Content "$key.dpapi") | ConvertFrom-SecureString -AsPlainText
    keytool -exportcert -keystore $key -storepass:env TILEPASS -alias tile -file out/signer.der
    $pin=(Get-FileHash out/signer.der -Algorithm SHA256).Hash.ToLowerInvariant()
    "package cn.abirve.adbtile; final class BuildSigner { static final String SHA256=`"$pin`"; }" | Set-Content out/BuildSigner.java
    & "$b\aapt2.exe" compile --dir res -o out/res.zip
    & "$b\aapt2.exe" link -A assets -I $j --manifest AndroidManifest.xml -o out/base.apk out/res.zip
    $classes="out/classes-$([Guid]::NewGuid().ToString('N'))"
    javac -encoding UTF-8 --release 8 -cp "$j;sdk/xposed.jar" -d $classes AdbTile.java Main.java Hooks.java Bridge.java HotspotRequest.java out/BuildSigner.java
    jar cf out/code.jar -C $classes cn
    & "$b\d8.bat" --min-api 34 --lib $j --classpath sdk/xposed.jar --output out out/code.jar
    jar uf out/base.apk -C out classes.dex
    & "$b\zipalign.exe" -f 4 out/base.apk out/aligned.apk
    & "$b\apksigner.bat" sign --ks $key --ks-pass env:TILEPASS --out AdbTile.apk out/aligned.apk
    & "$b\apksigner.bat" verify --verbose --print-certs AdbTile.apk
} finally {Remove-Item Env:TILEPASS -ErrorAction SilentlyContinue}
