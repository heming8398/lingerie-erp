param(
    [Parameter(Mandatory)][string]$BackupFile,
    [ValidatePattern('^[A-Za-z0-9_]+$')][string]$Database='lingerie_erp',
    [Parameter(Mandatory)][string]$ConfirmDatabase,
    [string]$BinDir=''
)
$ErrorActionPreference='Stop'
if($ConfirmDatabase -cne $Database){throw '恢复目标确认不匹配'}
$source=(Resolve-Path -LiteralPath $BackupFile).Path
if(!(Test-Path -LiteralPath $source -PathType Leaf)){throw '备份文件不存在'}
$mysql=if($BinDir){Join-Path $BinDir 'mysql.exe'}else{(Get-Command mysql -CommandType Application).Source}
$dbHost=$env:DB_HOST ?? '127.0.0.1'
$dbPort=$env:DB_PORT ?? '3306'
$dbUser=$env:DB_USER ?? 'root'
$argsDb=@("--host=$dbHost","--port=$dbPort","--user=$dbUser",'--default-character-set=utf8mb4')
$previous=$env:MYSQL_PWD
$env:MYSQL_PWD=$env:DB_PASSWORD
try {
    # single-database 拒绝备份中切换到其他数据库的语句。
    $job=Start-Process -FilePath $mysql -ArgumentList ($argsDb+@('--binary-mode','--one-database',$Database)) -RedirectStandardInput $source -PassThru -Wait -NoNewWindow
    if($job.ExitCode -ne 0){throw '数据库恢复失败'}
    "已恢复至 $Database"
} finally {
    $env:MYSQL_PWD=$previous
}
