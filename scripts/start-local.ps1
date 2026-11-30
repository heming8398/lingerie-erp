$ErrorActionPreference = 'Stop'
$projectRoot = (Resolve-Path (Join-Path $PSScriptRoot '..\..')).Path
$toolRoot = Join-Path $projectRoot 'work\tooling'
$mysqlRoot = Join-Path $toolRoot 'mysql-8.4.13-winx64'
$dataDir = Join-Path $toolRoot 'mysql-data'
$mysql = Join-Path $mysqlRoot 'bin\mysqld.exe'
$maven = Join-Path $toolRoot 'apache-maven-3.9.9\bin\mvn.cmd'
$jdk = Get-ChildItem $toolRoot -Directory | Where-Object Name -Like 'jdk-17*' | Select-Object -First 1
if (-not (Test-Path $mysql) -or -not (Test-Path $maven) -or -not $jdk) { throw '本地工具不完整，请重新完成环境安装。' }
$env:JAVA_HOME = $jdk.FullName
$env:DB_URL = 'jdbc:mysql://127.0.0.1:13306/lingerie_erp?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai'
$env:DB_USER = 'root'
$env:DB_PASSWORD = ''
$env:PORT = '18080'
if (-not $env:ERP_BOOTSTRAP_SECRET) { throw '请先设置 ERP_BOOTSTRAP_SECRET，再初始化管理员账号。' }
$alive = Get-NetTCPConnection -LocalPort 13306 -State Listen -ErrorAction SilentlyContinue
if (-not $alive) {
    Start-Process -FilePath $mysql -ArgumentList @("--basedir=$mysqlRoot", "--datadir=$dataDir", '--port=13306', '--bind-address=127.0.0.1', '--mysqlx=0') -WindowStyle Hidden | Out-Null
    Start-Sleep -Seconds 3
}
Push-Location (Join-Path $projectRoot 'outputs\lingerie-erp\backend')
try { & $maven spring-boot:run } finally { Pop-Location }
