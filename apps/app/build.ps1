# dashboard.apk 만들기. 사용법: powershell -ExecutionPolicy Bypass -File build.ps1
# 같은 서명 열쇠(signing 폴더)를 계속 써야 차에 덮어 설치된다. 새로 낼 때마다 $code를 1씩 올린다.
$ErrorActionPreference = 'Stop'
$code = 36
$name = '3.4.11'
$app = $PSScriptRoot
$sdk = Join-Path (Split-Path (Split-Path $app)) 'android-tools'
$bt = "$sdk\android-14"
$jar = "$sdk\android-4.2.2\android.jar"
$jdk = 'C:\Program Files\Microsoft\jdk-21.0.13.103-hotspot\bin'
$out = "$app\out"
function Run([string]$exe) { & $exe @args; if ($LASTEXITCODE -ne 0) { throw "$exe failed ($LASTEXITCODE)" } }

if (Test-Path $out) { Remove-Item -Recurse -Force $out }
New-Item -ItemType Directory -Force "$out\test", "$out\classes", "$out\dex" | Out-Null
$core = (Get-ChildItem "$app\src\com\stinger\dashboard\core\*.java").FullName
$all = (Get-ChildItem "$app\src" -Recurse -Filter *.java).FullName

# 1. 계산 시험
Run "$jdk\javac.exe" -encoding UTF-8 -d "$out\test" $core "$app\test\CoreTest.java"
Run "$jdk\java.exe" "-Dstdout.encoding=UTF-8" -cp "$out\test" CoreTest

# 2. 앱. -parameters가 없으면 JDK 21이 만든 파일을 이 d8이 읽지 못한다
Run "$jdk\javac.exe" -encoding UTF-8 -parameters -source 8 -target 8 -nowarn '-Xlint:-options' -bootclasspath $jar -d "$out\classes" $all
$classes = (Get-ChildItem "$out\classes" -Recurse -Filter *.class).FullName
Run "$jdk\java.exe" -cp "$bt\lib\d8.jar" com.android.tools.r8.D8 --release --min-api 17 --lib $jar --output "$out\dex" $classes
Run "$bt\aapt2.exe" compile --dir "$app\res" -o "$out\res.zip"
Run "$bt\aapt2.exe" link -I $jar --manifest "$app\AndroidManifest.xml" -A "$app\assets" --min-sdk-version 17 --target-sdk-version 17 --version-code $code --version-name $name -o "$out\raw.apk" "$out\res.zip"
Run "$jdk\jar.exe" -uMf "$out\raw.apk" -C "$out\dex" classes.dex
Run "$bt\zipalign.exe" -f 4 "$out\raw.apk" "$out\aligned.apk"

# 3. 서명. 열쇠가 없으면 처음 한 번 만든다
$key = "$app\signing\dashboard.keystore"
$pw = "$app\signing\password.txt"
if (-not (Test-Path $key)) {
    New-Item -ItemType Directory -Force "$app\signing" | Out-Null
    $b = New-Object byte[] 24
    (New-Object Security.Cryptography.RNGCryptoServiceProvider).GetBytes($b)
    [IO.File]::WriteAllText($pw, ([Convert]::ToBase64String($b) -replace '[+/=]', 'x'))
    Run "$jdk\keytool.exe" -genkeypair -keystore $key -storetype PKCS12 '-storepass:file' $pw -alias dashboard -keyalg RSA -keysize 2048 -sigalg SHA256withRSA -validity 36500 -dname "CN=Stinger Dashboard"
}
Run "$jdk\java.exe" -jar "$bt\lib\apksigner.jar" sign --ks $key --ks-key-alias dashboard --ks-pass "file:$pw" --min-sdk-version 17 --v1-signing-enabled true --v2-signing-enabled false --v3-signing-enabled false --v4-signing-enabled false --out "$out\dashboard.apk" "$out\aligned.apk"
Run "$jdk\java.exe" -jar "$bt\lib\apksigner.jar" verify --min-sdk-version 17 --max-sdk-version 17 --verbose --print-certs "$out\dashboard.apk"
Copy-Item "$out\dashboard.apk" (Join-Path (Split-Path $app) 'dashboard.apk') -Force
Get-FileHash -Algorithm SHA256 "$out\dashboard.apk" | Select-Object Hash, Path | Format-List