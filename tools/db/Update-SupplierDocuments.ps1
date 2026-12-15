param(
    [ValidateSet('inspect', 'apply', 'verify')][string]$Mode = 'inspect',
    [string]$Database,
    [string]$BackupDirectory
)
$ErrorActionPreference = 'Stop'
if ($Mode -ne 'inspect' -and -not $Database) { throw 'Can -Database cho apply/verify.' }
if ($Mode -eq 'apply' -and -not $BackupDirectory) { throw 'Can -BackupDirectory moi, ngoai repo.' }
$projectPath = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
Push-Location $projectPath
try {
    & mvn '-DskipTests' compile dependency:build-classpath '-DincludeScope=runtime' '-Dmdep.outputFile=target/db-migration-classpath.txt'
    if ($LASTEXITCODE -ne 0) { throw 'Khong tao duoc classpath.' }
    $dbTaskClasspath = (Join-Path $projectPath 'target/classes') + [IO.Path]::PathSeparator + [IO.File]::ReadAllText((Join-Path $projectPath 'target/db-migration-classpath.txt')).Trim()
    $dbTaskArgs = @('--' + $Mode)
    if ($Mode -ne 'inspect') { $dbTaskArgs += $Database }
    if ($Mode -eq 'apply') { $dbTaskArgs += [IO.Path]::GetFullPath($BackupDirectory) }
    & java '-Dspring.devtools.restart.enabled=false' '-Dfile.encoding=UTF-8' '-Dstdout.encoding=UTF-8' --class-path $dbTaskClasspath tools/db/UpdateSupplierDocuments.java @dbTaskArgs
    if ($LASTEXITCODE -ne 0) { throw 'Migration/verify that bai. Xem backup va kiem tra schema truoc khi chay lai; DDL MySQL tu COMMIT.' }
}
finally { Pop-Location }
