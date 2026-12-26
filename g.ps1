# Build helper: uses the JDK bundled with Android Studio when JAVA_HOME is not set. Usage: .\g.ps1 :app:assembleDebug
if (-not $env:JAVA_HOME) { $env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr" }
& "$PSScriptRoot\gradlew.bat" @args
exit $LASTEXITCODE
