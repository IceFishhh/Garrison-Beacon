param([Parameter(Mandatory=$true)][string]$Device,[string]$Sdk=$env:ANDROID_HOME,[string]$Jdk=$env:JAVA_HOME)
$ErrorActionPreference='Stop'
if(!$Sdk){$Sdk="${env:ProgramFiles(x86)}\Android\android-sdk"}
if(!$Jdk){$Jdk="C:\Program Files\Android\openjdk\jdk-21.0.8"}
$env:JAVA_HOME=$Jdk
$tools="$Sdk/build-tools/36.0.0"
$android="$Sdk/platforms/android-36/android.jar"
$adb="$Sdk/platform-tools/adb.exe"
function Invoke-TestStep([string]$Tool,[string[]]$Arguments){
    & $Tool @Arguments
    if($LASTEXITCODE){throw "$Tool failed"}
}
Push-Location "$PSScriptRoot/.."
try{
    $app=(Get-ChildItem build -Directory -Filter "tmp-*"|Sort-Object LastWriteTime -Descending|Select-Object -First 1).FullName
    if(!(Test-Path "$app/code.jar")){throw "Run build.ps1 first"}
    $out="build/loopback-"+[guid]::NewGuid().ToString('N').Substring(0,8)
    New-Item -ItemType Directory -Force "$out/classes" | Out-Null
    @'
<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="fan.beacon.checks">
    <uses-permission android:name="android.permission.INTERNET"/>
    <uses-permission android:name="android.permission.BLUETOOTH_CONNECT"/>
    <application android:allowBackup="false" android:label="Beacon TCP test"/>
    <instrumentation android:name="fan.beacon.SocketCheck" android:targetPackage="fan.beacon.checks"/>
</manifest>
'@ | Set-Content "$out/AndroidManifest.xml" -Encoding ascii
    Invoke-TestStep "$tools/aapt2.exe" @("link","-I",$android,"--manifest","$out/AndroidManifest.xml","--min-sdk-version","31","--target-sdk-version","36","-o","$out/base.apk")
    Invoke-TestStep "$Jdk/bin/javac.exe" @("-encoding","UTF-8","--release","11","-classpath","$android;$app/code.jar","-d","$out/classes","tests/SocketCheck.java")
    Invoke-TestStep "$Jdk/bin/jar.exe" @("cf","$out/test.jar","-C","$out/classes",".")
    Invoke-TestStep "$tools/d8.bat" @("--min-api","31","--lib",$android,"--output",$out,"$app/code.jar","$out/test.jar","ocr/classes.jar")
    Invoke-TestStep "$Jdk/bin/jar.exe" @("uf","$out/base.apk","-C",$out,"classes.dex")
    Invoke-TestStep "$tools/apksigner.bat" @("sign","--ks","build/local-debug.p12","--ks-pass","pass:android","--out","$out/test.apk","$out/base.apk")
    Invoke-TestStep $adb @("-s",$Device,"install","--no-incremental","-r","-g","$out/test.apk")
    $result=& $adb -s $Device shell am instrument -w fan.beacon.checks/fan.beacon.SocketCheck
    $result
    if(!($result -match 'check=PASS')){throw 'Socket test failed'}
}finally{Pop-Location}
