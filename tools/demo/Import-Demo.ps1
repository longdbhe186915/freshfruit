$ErrorActionPreference = 'Stop'
$projectPath = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
Push-Location $projectPath
try {
    & mvn '-DskipTests' compile dependency:build-classpath '-DincludeScope=runtime' '-Dmdep.outputFile=target/demo-classpath.txt'
    if ($LASTEXITCODE -ne 0) { throw 'Maven khong tao duoc classpath.' }
    $demoDependencies = [IO.File]::ReadAllText((Join-Path $projectPath 'target/demo-classpath.txt')).Trim()
    $demoClasspath = (Join-Path $projectPath 'target/classes') + [IO.Path]::PathSeparator + $demoDependencies
    foreach ($mode in @('--import-demo', '--import-promotions')) {
        & java '-Dfile.encoding=UTF-8' '-Dstdout.encoding=UTF-8' --class-path $demoClasspath tools/demo/DuLieuDemo.java $mode
        if ($LASTEXITCODE -ne 0) { throw "Import $mode that bai; transaction cua dot nay da rollback." }
    }
}
finally { Pop-Location }
