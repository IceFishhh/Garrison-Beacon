param([string]$Sdk=$env:ANDROID_HOME,[string]$Jdk=$env:JAVA_HOME)
$ErrorActionPreference = 'Stop'
if(!$Sdk){$Sdk="${env:ProgramFiles(x86)}\Android\android-sdk"}
if(!$Jdk){$Jdk="C:\Program Files\Android\openjdk\jdk-21.0.8"}
$env:JAVA_HOME=$Jdk
$env:Path="$Jdk\bin;$env:Path"
$tools="$Sdk\build-tools\36.0.0"
$android="$Sdk\platforms\android-36\android.jar"
function Invoke-BuildStep {
    param([string]$Tool,[string[]]$ToolArgs)
    & $Tool @ToolArgs
    if ($LASTEXITCODE -ne 0) {throw "$Tool failed with $LASTEXITCODE"}
}
Push-Location $PSScriptRoot
try {
    $src="app/src/main"
    $out="build/tmp-"+[guid]::NewGuid().ToString('N').Substring(0,8)
    New-Item -ItemType Directory -Force "$out/classes","$out/gen" | Out-Null
    Invoke-BuildStep "$tools/aapt2.exe" @("compile","--dir","$src/res","-o","$out/res.zip")
    Invoke-BuildStep "$tools/aapt2.exe" @("link","-I",$android,"--manifest","$src/AndroidManifest.xml","--java","$out/gen","--min-sdk-version","31","--target-sdk-version","36","--version-code","15","--version-name","0.15-terminal","-A","$src/assets","-o","$out/base.apk","$out/res.zip")
    $files=(Get-ChildItem "$src/java","$out/gen" -Filter *.java -Recurse).FullName
    Invoke-BuildStep "$Jdk/bin/javac.exe" (@("-encoding","UTF-8","-source","11","-target","11","-Xlint:-options","-classpath","$android;ocr/classes.jar","-d","$out/classes")+$files)
    Invoke-BuildStep "$Jdk/bin/jar.exe" @("cf","$out/code.jar","-C","$out/classes",".")
    Invoke-BuildStep "$tools/d8.bat" @("--min-api","31","--lib",$android,"--output",$out,"$out/code.jar","ocr/classes.jar")
    Invoke-BuildStep "$Jdk/bin/jar.exe" @("uf","$out/base.apk","-C",$out,"classes.dex","-C","ocr","lib")
    Invoke-BuildStep "$tools/zipalign.exe" @("-P","16","-f","4","$out/base.apk","$out/aligned.apk")
    $key="build/local-debug.p12"
    if (!(Test-Path $key)) {
        Invoke-BuildStep "$Jdk/bin/keytool.exe" @("-genkeypair","-keystore",$key,"-storepass","android","-keypass","android","-alias","lab","-keyalg","RSA","-keysize","2048","-validity","3650","-dname","CN=Beacon Local Test")
    }
    Invoke-BuildStep "$tools/apksigner.bat" @("sign","--ks",$key,"--ks-pass","pass:android","--out","build/Beacon.apk","$out/aligned.apk")
    Invoke-BuildStep "$tools/apksigner.bat" @("verify","--verbose","build/Beacon.apk")
} finally {Pop-Location}
