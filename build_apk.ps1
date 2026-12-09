$ErrorActionPreference = "Stop"

if (-not $env:JAVA_HOME -or -not (Test-Path "$env:JAVA_HOME\bin\java.exe")) {
    $candidates = @(
        "C:\Users\PC\AppData\Local\Android\Sdk\jdk17",
        "C:\Program Files\Android\Android Studio\jbr",
        "C:\Program Files\Java\jdk-17"
    )
    foreach ($c in $candidates) {
        if (Test-Path "$c\bin\java.exe") {
            $env:JAVA_HOME = $c
            break
        }
    }
}

if (-not $env:ANDROID_HOME -or -not (Test-Path $env:ANDROID_HOME)) {
    if (Test-Path "$env:LOCALAPPDATA\Android\Sdk") {
        $env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
    }
}

if ($env:JAVA_HOME) {
    $env:PATH = "$env:JAVA_HOME\bin;$env:PATH"
}

& .\gradlew.bat testDebugUnitTest assembleDebug --stacktrace
if ($LASTEXITCODE -eq 0) {
    Write-Output "BUILD SUCCESSFUL"
} else {
    Write-Output "BUILD FAILED with exit code $LASTEXITCODE"
    exit $LASTEXITCODE
}
