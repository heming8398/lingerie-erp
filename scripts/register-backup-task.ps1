param(
    [Parameter(Mandatory)][string]$BinDir,
    [Parameter(Mandatory)][string]$OutDir,
    [ValidatePattern('^[A-Za-z0-9_]+$')][string]$Database='lingerie_erp',
    [datetime]$DailyAt='02:00',
    [string]$TaskName='LingerieERP-DailyBackup',
    [int]$DbPort=3306,
    [ValidatePattern('^[A-Za-z0-9_.-]+$')][string]$DbUser='root'
)
$ErrorActionPreference='Stop'
$backup=Join-Path $PSScriptRoot 'backup.ps1'
$engine=(Get-Process -Id $PID).Path
$absoluteBin=(Resolve-Path -LiteralPath $BinDir).Path
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null
$absoluteOutput=(Resolve-Path -LiteralPath $OutDir).Path
$arguments="-NoProfile -NonInteractive -File `"$backup`" -Database $Database -DbPort $DbPort -DbUser $DbUser -BinDir `"$absoluteBin`" -OutDir `"$absoluteOutput`""
$action=New-ScheduledTaskAction -Execute $engine -Argument $arguments -WorkingDirectory $PSScriptRoot
$trigger=New-ScheduledTaskTrigger -Daily -At $DailyAt
$settings=New-ScheduledTaskSettingsSet -StartWhenAvailable -MultipleInstances IgnoreNew
Register-ScheduledTask -TaskName $TaskName -Action $action -Trigger $trigger -Settings $settings -Force
