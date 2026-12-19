param(
    [ValidateSet('course','auth','gateway','user','learning','promotion','message','media','pay','search','data','exam','remark','trade')]
    [string]$Service = 'course',
    [string]$JavaHome = $env:JAVA_11_HOME
)
$ErrorActionPreference = 'Stop'
$module = "mooc-$Service"
if ($Service -in 'auth','message','pay') { $module += "-service" }
$jar = @(Get-ChildItem -LiteralPath "$PSScriptRoot/mooc-$Service" -Recurse -File -Filter "$module.jar" |
    Where-Object { $_.Directory.Name -eq 'target' })
if ($jar.Count -ne 1) { throw "Build first with mvn package -DskipTests" }
if (-not $JavaHome -and $env:JAVA_HOME) {
    $jdk11 = Join-Path (Split-Path $env:JAVA_HOME) "jdk-11"
    $JavaHome = if (Test-Path "$jdk11/bin/java.exe") { $jdk11 } else { $env:JAVA_HOME }
}
$java = if ($JavaHome) { Join-Path $JavaHome 'bin/java.exe' } else { 'java.exe' }
$settings = "$HOME/.mooc/local.properties"
$previous = @{}
try {
    if ($Service -in 'auth','promotion') {
        $prefix = if ($Service -eq 'auth') { 'MOOC_STORE_' } else { 'MOOC_AES_' }
        foreach ($line in Get-Content -LiteralPath $settings -Encoding UTF8) {
            if ($line.StartsWith($prefix)) {
                $name,$value = $line -split '=',2
                $previous[$name] = [Environment]::GetEnvironmentVariable($name)
                [Environment]::SetEnvironmentVariable($name,$value)
            }
        }
    }
    & $java '-Dfile.encoding=UTF-8' '-Dregistry.type=file' '-Dservice.default.grouplist=127.0.0.1:8099' '-Dseata.registry.type=file' '-XX:ActiveProcessorCount=2' '-XX:+UseSerialGC' '-Xms48m' '-Xmx192m' '-Xss512k' '-XX:TieredStopAtLevel=1' '-Dspring.datasource.hikari.maximum-pool-size=4' -jar $jar[0].FullName '--spring.profiles.active=local' '--seata.registry.type=file' '--seata.service.grouplist.default=127.0.0.1:8099'
    if ($LASTEXITCODE) { throw "Service exited with code $LASTEXITCODE" }
} finally {
    foreach ($name in $previous.Keys) { [Environment]::SetEnvironmentVariable($name,$previous[$name]) }
}
