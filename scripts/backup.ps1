param(
    [ValidatePattern('^[A-Za-z0-9_]+$')][string]$Database='lingerie_erp',
    [string]$OutDir='.\backups',
    [string]$BinDir='',
    [string]$DbHost=($env:DB_HOST ?? '127.0.0.1'),
    [int]$DbPort=($env:DB_PORT ?? 3306),
    [string]$DbUser=($env:DB_USER ?? 'root')
)
$ErrorActionPreference='Stop'
$dump=if($BinDir){Join-Path $BinDir 'mysqldump.exe'}else{'mysqldump'}
$previous=$env:MYSQL_PWD
$env:MYSQL_PWD=$env:DB_PASSWORD
New-Item -ItemType Directory -Force $OutDir | Out-Null
$stamp=Get-Date -Format 'yyyyMMdd-HHmmss-fff'
$file=Join-Path (Resolve-Path $OutDir).Path "$Database-$stamp.sql"
$temp="$file.part"
try {
    & $dump "--host=$dbHost" "--port=$dbPort" "--user=$dbUser" --default-character-set=utf8mb4 --single-transaction --routines --triggers --set-gtid-purged=OFF "--result-file=$temp" $Database
    if($LASTEXITCODE -ne 0 -or !(Test-Path -LiteralPath $temp) -or (Get-Item -LiteralPath $temp).Length -eq 0){
        throw '数据库备份失败'
    }
    Move-Item -LiteralPath $temp -Destination $file
    $file
} finally {
    $env:MYSQL_PWD=$previous
    if(Test-Path -LiteralPath $temp){Remove-Item -LiteralPath $temp}
}
