[CmdletBinding()]
param(
    [string]$DockerBin = '',
    [string]$Image = 'mysql:8.0',
    [string]$ContainerName = 'init05-db-v14-verify',
    [string]$EvidenceDir = ''
)

$ErrorActionPreference = 'Stop'
$PSNativeCommandUseErrorActionPreference = $false
$scriptDir = $PSScriptRoot
$repoRoot = (Resolve-Path -LiteralPath (Join-Path $scriptDir '..\..\..')).Path
if (-not $EvidenceDir) {
    $EvidenceDir = Join-Path $repoRoot 'docs\engineering\INIT-05\evidence\G2\db-v1.4'
}
$logDir = Join-Path $EvidenceDir 'logs'
$artDir = Join-Path $EvidenceDir 'artifacts'
New-Item -ItemType Directory -Force -Path $logDir, $artDir | Out-Null
if (Test-Path -LiteralPath $logDir) { Get-ChildItem -LiteralPath $logDir -File | Remove-Item -Force }
if (Test-Path -LiteralPath $artDir) { Get-ChildItem -LiteralPath $artDir -File | Remove-Item -Force }

if (-not $DockerBin) {
    $candidates = @(
        'C:\Program Files\Docker\Docker\resources\bin\docker.exe',
        (Join-Path $env:ProgramFiles 'Docker\Docker\resources\bin\docker.exe')
    )
    $DockerBin = $candidates | Where-Object { $_ -and (Test-Path -LiteralPath $_) } | Select-Object -First 1
    if (-not $DockerBin) {
        $cmd = Get-Command docker -ErrorAction SilentlyContinue
        if ($cmd) { $DockerBin = $cmd.Source }
    }
}
if (-not $DockerBin) { throw '未找到 docker 可执行文件；请通过 -DockerBin 指定路径。' }

$pw = [guid]::NewGuid().ToString('N') + 'Aa1!'
$containerStarted = $false

function Copy-ToContainer {
    param([string]$LocalFile, [string]$RemotePath)
    & $DockerBin cp $LocalFile "${ContainerName}:$RemotePath" | Out-Null
    if ($LASTEXITCODE -ne 0) { throw "docker cp 失败: $LocalFile" }
}

function Run-SqlFile {
    param(
        [string]$RemoteFile,
        [string]$LogName,
        [string]$Database = 'hotel_platform',
        [switch]$ExpectFailure
    )
    $dbArg = if ($Database) { "-D $Database " } else { '' }
    $cmd = "mysql -uroot --default-character-set=utf8mb4 --batch --raw ${dbArg}< '$RemoteFile' > '/tmp/init05/logs/$LogName' 2>&1"
    & $DockerBin exec -e "MYSQL_PWD=$pw" $ContainerName sh -c $cmd
    $code = $LASTEXITCODE
    if ($ExpectFailure) {
        if ($code -eq 0) { throw "预期失败但成功: $RemoteFile" }
        Write-Host ("  {0} -> exit {1} (expected failure)" -f $LogName, $code)
    } else {
        if ($code -ne 0) { throw "SQL 执行失败: $RemoteFile (exit $code, 日志 $LogName)" }
        Write-Host ("  {0} -> exit 0" -f $LogName)
    }
}

function Invoke-MysqlText {
    param(
        [string]$Sql,
        [string]$LogName,
        [string]$Database = 'hotel_platform',
        [switch]$ExpectFailure,
        [switch]$Quiet
    )
    $dbArgs = @()
    if ($Database) { $dbArgs = @('-D', $Database) }
    $out = & $DockerBin exec -e "MYSQL_PWD=$pw" $ContainerName mysql -uroot --default-character-set=utf8mb4 --batch --raw @dbArgs -e $Sql 2>&1 | Out-String
    $code = $LASTEXITCODE
    Set-Content -LiteralPath (Join-Path $logDir $LogName) -Value $out -Encoding utf8 -NoNewline
    if ($ExpectFailure) {
        if ($code -eq 0) { throw "预期失败但成功: $LogName" }
        Write-Host ("  {0} -> exit {1} (expected failure)" -f $LogName, $code)
    } else {
        if ($code -ne 0) { throw "MySQL 命令失败: $LogName (exit $code)`n$out" }
        if (-not $Quiet) { Write-Host ("  {0} -> exit 0" -f $LogName) }
    }
    return $out
}

function Get-RemoteLog {
    param([string]$LogName)
    $lines = & $DockerBin exec $ContainerName sh -c "cat '/tmp/init05/logs/$LogName'"
    return ($lines -join "`n")
}

function Assert-Log {
    param([string]$LogName, [string]$Needle)
    $text = Get-RemoteLog $LogName
    if (-not $text.Contains($Needle)) {
        $tail = if ($text.Length -gt 1200) { $text.Substring($text.Length - 1200) } else { $text }
        throw "断言失败 [$LogName] 缺少 '$Needle'。日志尾部:`n$tail"
    }
    Write-Host ("  ASSERT OK [{0}] {1}" -f $LogName, $Needle)
}

function Reset-Databases {
    param([string]$Prefix)
    $schemas = 'hotel_platform','hotel_merchant','hotel_product','hotel_inventory','hotel_order',
               'hotel_trade','hotel_member','hotel_message','hotel_ops'
    $dropSql = ($schemas | ForEach-Object { "DROP DATABASE IF EXISTS $_;" }) -join ' '
    Invoke-MysqlText -Sql $dropSql -LogName "${Prefix}_drop_all_schemas.log" -Database '' -Quiet | Out-Null
    Run-SqlFile -RemoteFile '/tmp/init05/scripts/baseline.sql' -LogName "${Prefix}_baseline.log" -Database ''
}

$tables = @(
    'hotel_platform.ht_platform_config',
    'hotel_platform.ht_city',
    'hotel_platform.ht_tenant',
    'hotel_platform.ht_tenant_membership',
    'hotel_platform.ht_tenant_role',
    'hotel_platform.ht_tenant_role_permission',
    'hotel_platform.ht_tenant_membership_role',
    'hotel_platform.ht_event_outbox',
    'hotel_merchant.ht_merchant',
    'hotel_merchant.ht_store',
    'hotel_merchant.ht_store_business_config',
    'hotel_merchant.ht_merchant_user',
    'hotel_merchant.ht_store_user',
    'hotel_merchant.ht_event_outbox'
)

function Capture-ShowCreate {
    param([string]$OutName)
    $sql = @(
        'SHOW CREATE TABLE hotel_platform.ht_platform_config;',
        'SHOW CREATE TABLE hotel_platform.ht_city;',
        'SHOW CREATE TABLE hotel_platform.ht_tenant;',
        'SHOW CREATE TABLE hotel_platform.ht_tenant_membership;',
        'SHOW CREATE TABLE hotel_platform.ht_tenant_role;',
        'SHOW CREATE TABLE hotel_merchant.ht_merchant;',
        'SHOW CREATE TABLE hotel_merchant.ht_store;'
    ) -join ' '
    $out = & $DockerBin exec -e "MYSQL_PWD=$pw" $ContainerName mysql -uroot --default-character-set=utf8mb4 -N -B --raw -e $sql 2>&1
    if ($LASTEXITCODE -ne 0) { throw "SHOW CREATE TABLE 失败: $OutName`n$out" }
    $lines = @($out | ForEach-Object { [string]$_ })
    Set-Content -LiteralPath (Join-Path $artDir $OutName) -Value $lines -Encoding utf8
    return ,$lines
}

function Capture-Checksums {
    param([string]$OutName)
    $sql = ($tables | ForEach-Object { "CHECKSUM TABLE $_;" }) -join ' '
    $out = & $DockerBin exec -e "MYSQL_PWD=$pw" $ContainerName mysql -uroot --default-character-set=utf8mb4 -N -B --raw -e $sql 2>&1
    if ($LASTEXITCODE -ne 0) { throw "CHECKSUM TABLE 失败: $OutName`n$out" }
    $lines = @($out | ForEach-Object { [string]$_ })
    Set-Content -LiteralPath (Join-Path $artDir $OutName) -Value $lines -Encoding utf8
    return ,$lines
}

function Assert-SameLines {
    param([string[]]$Expected, [string[]]$Actual, [string]$Title, [string]$OutName)
    $diff = @(Compare-Object -ReferenceObject $Expected -DifferenceObject $Actual -CaseSensitive)
    $outPath = Join-Path $artDir $OutName
    if ($diff.Count -gt 0) {
        $diff | Format-Table -AutoSize | Out-String | Set-Content -LiteralPath $outPath -Encoding utf8
        throw "$Title 比较不一致，详情: $outPath"
    }
    Set-Content -LiteralPath $outPath -Value "MATCH ($Title): $($Expected.Count) lines" -Encoding utf8
    Write-Host ("  MATCH: {0}" -f $Title)
}

try {
    $existing = & $DockerBin ps -a --filter "name=^/$ContainerName$" --format '{{.Names}}'
    if ($existing -eq $ContainerName) { & $DockerBin rm -f $ContainerName | Out-Null }

    $dockerVersion = (& $DockerBin version --format '{{.Server.Version}}' | Out-String).Trim()
    Write-Host "启动隔离 MySQL 容器 ($Image) ..."
    & $DockerBin run -d --name $ContainerName -e "MYSQL_ROOT_PASSWORD=$pw" $Image `
        --character-set-server=utf8mb4 --collation-server=utf8mb4_0900_ai_ci | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'docker run 失败' }
    $containerStarted = $true

    $ready = $false
    for ($i = 0; $i -lt 90; $i++) {
        & $DockerBin exec -e "MYSQL_PWD=$pw" $ContainerName mysql -uroot -N -e 'SELECT 1' 2>$null | Out-Null
        if ($LASTEXITCODE -eq 0) { $ready = $true; break }
        Start-Sleep -Seconds 2
    }
    if (-not $ready) {
        & $DockerBin logs --tail 30 $ContainerName
        throw 'MySQL 8 验证容器未在 180 秒内就绪'
    }
    $mysqlVersion = (& $DockerBin exec -e "MYSQL_PWD=$pw" $ContainerName mysql -uroot -N -e 'SELECT VERSION()' | Out-String).Trim()
    Write-Host "MySQL 容器就绪: $mysqlVersion"

    & $DockerBin exec $ContainerName sh -c 'rm -rf /tmp/init05 && mkdir -p /tmp/init05/scripts/constraints /tmp/init05/scripts/guard /tmp/init05/logs /tmp/init05/artifacts' | Out-Null
    Copy-ToContainer -LocalFile (Join-Path $repoRoot 'database\baseline\酒店平台_DB_V1.3_全量建表DDL.sql') -RemotePath '/tmp/init05/scripts/baseline.sql'
    Get-ChildItem -LiteralPath $scriptDir -Filter '*.sql' -File | ForEach-Object {
        Copy-ToContainer -LocalFile $_.FullName -RemotePath "/tmp/init05/scripts/$($_.Name)"
    }
    Get-ChildItem -LiteralPath (Join-Path $repoRoot 'database\migration\init05-db-v1.4') -Filter '*.sql' -File | ForEach-Object {
        Copy-ToContainer -LocalFile $_.FullName -RemotePath "/tmp/init05/scripts/$($_.Name)"
    }
    foreach ($sub in 'constraints','guard') {
        Get-ChildItem -LiteralPath (Join-Path $scriptDir $sub) -Filter '*.sql' -File | ForEach-Object {
            Copy-ToContainer -LocalFile $_.FullName -RemotePath "/tmp/init05/scripts/$sub/$($_.Name)"
        }
    }

    Write-Host '=== 场景 1：有效存量 P0->P1->P2->P3->P4 + 数据断言 ==='
    Reset-Databases '01'
    Run-SqlFile -RemoteFile '/tmp/init05/scripts/01_valid_legacy_fixture.sql' -LogName '01_02_fixture_valid.log'
    $baselineShow = Capture-ShowCreate -OutName '01_baseline_show_create.txt'
    $baselineChecksums = Capture-Checksums -OutName '01_pre_checksums.txt'

    $dumpCmd = 'mysqldump -uroot --default-character-set=utf8mb4 --single-transaction --routines --triggers --add-drop-database --databases hotel_platform hotel_merchant > /tmp/init05/artifacts/pre_migration_snapshot.sql'
    & $DockerBin exec -e "MYSQL_PWD=$pw" $ContainerName sh -c $dumpCmd | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'mysqldump 迁移前快照失败' }
    $snapshotHost = Join-Path $artDir 'pre_migration_snapshot.sql'
    & $DockerBin cp "${ContainerName}:/tmp/init05/artifacts/pre_migration_snapshot.sql" $snapshotHost | Out-Null
    if ($LASTEXITCODE -ne 0) { throw '复制迁移前快照失败' }
    $snapshotHash = (Get-FileHash -LiteralPath $snapshotHost -Algorithm SHA256).Hash.ToLowerInvariant()
    Set-Content -LiteralPath (Join-Path $artDir 'pre_migration_snapshot.sha256.txt') -Value "$snapshotHash  pre_migration_snapshot.sql" -Encoding utf8

    Run-SqlFile -RemoteFile '/tmp/init05/scripts/P0_precheck.sql' -LogName '01_03_P0_precheck.log'
    Assert-Log -LogName '01_03_P0_precheck.log' -Needle "0`tP0_PASS"
    Run-SqlFile -RemoteFile '/tmp/init05/scripts/P1_schema.sql' -LogName '01_04_P1_schema.log'
    Assert-Log -LogName '01_04_P1_schema.log' -Needle 'P1_DONE'
    Run-SqlFile -RemoteFile '/tmp/init05/scripts/P2_backfill.sql' -LogName '01_05_P2_backfill.log'
    Assert-Log -LogName '01_05_P2_backfill.log' -Needle "P2-1 tenant DISABLED->SUSPENDED`t1"
    Assert-Log -LogName '01_05_P2_backfill.log' -Needle "P2-2 GROUP init_status->NOT_APPLICABLE`t1"
    Assert-Log -LogName '01_05_P2_backfill.log' -Needle "P2-3 SINGLE SUCCESS legacy key/hash backfill`t4"
    Assert-Log -LogName '01_05_P2_backfill.log' -Needle "P2-4 SINGLE pending->FAILED(LEGACY_NOT_INITIALIZED)`t2"
    Assert-Log -LogName '01_05_P2_backfill.log' -Needle "P2-5 default merchants flagged and keyed`t4"
    Assert-Log -LogName '01_05_P2_backfill.log' -Needle 'P2_DONE'
    Run-SqlFile -RemoteFile '/tmp/init05/scripts/P3_constraints.sql' -LogName '01_06_P3_constraints.log'
    Assert-Log -LogName '01_06_P3_constraints.log' -Needle 'P3_DONE'
    Run-SqlFile -RemoteFile '/tmp/init05/scripts/P4_verify.sql' -LogName '01_07_P4_verify.log'
    Assert-Log -LogName '01_07_P4_verify.log' -Needle "0`tP4_PASS"
    Run-SqlFile -RemoteFile '/tmp/init05/scripts/03_post_migration_checks.sql' -LogName '01_08_post_migration_checks.log'
    Assert-Log -LogName '01_08_post_migration_checks.log' -Needle 'CHECKS_PASS'

    Write-Host '=== 场景 2：唯一约束负向 + 正向作用域 + 残留检查 ==='
    $negCases = @(
        @{ File = 'neg_01_dup_owner.sql'; Key = 'uk_tenant_owner_guard' },
        @{ File = 'neg_02_dup_default_merchant.sql'; Key = 'uk_merchant_tenant_default' },
        @{ File = 'neg_03_dup_role_name.sql'; Key = 'uk_tenant_role_name' },
        @{ File = 'neg_04_dup_tenant_init_key.sql'; Key = 'uk_tenant_init_request_key' },
        @{ File = 'neg_05_dup_merchant_request_key.sql'; Key = 'uk_merchant_tenant_request' },
        @{ File = 'neg_06_dup_store_request_key.sql'; Key = 'uk_store_merchant_request' }
    )
    $n = 1
    foreach ($case in $negCases) {
        $logName = ('02_{0:00}_{1}.log' -f $n, [IO.Path]::GetFileNameWithoutExtension($case.File))
        Run-SqlFile -RemoteFile "/tmp/init05/scripts/constraints/$($case.File)" -LogName $logName -ExpectFailure
        Assert-Log -LogName $logName -Needle 'ERROR 1062'
        Assert-Log -LogName $logName -Needle $case.Key
        $n++
    }
    Run-SqlFile -RemoteFile '/tmp/init05/scripts/constraints/post_negative_residue_check.sql' -LogName '02_07_post_negative_residue_check.log'
    Assert-Log -LogName '02_07_post_negative_residue_check.log' -Needle 'RESIDUE_CHECK_PASS'

    Run-SqlFile -RemoteFile '/tmp/init05/scripts/constraints/pos_01_uniqueness_scope.sql' -LogName '02_08_positive_uniqueness_scope.log'
    Assert-Log -LogName '02_08_positive_uniqueness_scope.log' -Needle "POSITIVE_UNIQUENESS_PASS`t2`t1`t2`t2"
    Run-SqlFile -RemoteFile '/tmp/init05/scripts/constraints/post_negative_residue_check.sql' -LogName '02_09_post_positive_residue_check.log'
    Assert-Log -LogName '02_09_post_positive_residue_check.log' -Needle 'RESIDUE_CHECK_PASS'

    Write-Host '=== 场景 3：P0 已迁移防重入（P0-02C/P0-06/P0-11/P0-12 阻断，exit 0） ==='
    Run-SqlFile -RemoteFile '/tmp/init05/scripts/P0_precheck.sql' -LogName '03_01_p0_reentry_after_migration.log'
    Assert-Log -LogName '03_01_p0_reentry_after_migration.log' -Needle "38`tP0_BLOCKED"
    Assert-Log -LogName '03_01_p0_reentry_after_migration.log' -Needle 'P0-11'
    Assert-Log -LogName '03_01_p0_reentry_after_migration.log' -Needle 'P0-12'

    Write-Host '=== 场景 4：结构回滚 SHOW CREATE TABLE 精确比对 ==='
    Run-SqlFile -RemoteFile '/tmp/init05/scripts/rollback_structure.sql' -LogName '04_01_rollback_structure.log'
    Assert-Log -LogName '04_01_rollback_structure.log' -Needle 'STRUCTURE_ROLLBACK_DONE'
    $rollbackShow = Capture-ShowCreate -OutName '04_after_structure_rollback_show_create.txt'
    Assert-SameLines -Expected $baselineShow -Actual $rollbackShow -Title 'SHOW CREATE TABLE baseline vs structure rollback' -OutName '04_show_create_compare.txt'

    Write-Host '=== 场景 5：迁移前快照恢复 + 全表 CHECKSUM 比对 ==='
    Invoke-MysqlText -Sql 'DROP DATABASE IF EXISTS hotel_platform; DROP DATABASE IF EXISTS hotel_merchant;' -LogName '05_01_drop_for_snapshot_restore.log' -Database '' -Quiet | Out-Null
    Run-SqlFile -RemoteFile '/tmp/init05/artifacts/pre_migration_snapshot.sql' -LogName '05_02_snapshot_restore.log' -Database ''
    Run-SqlFile -RemoteFile '/tmp/init05/scripts/snapshot_restore_check.sql' -LogName '05_03_snapshot_restore_check.log'
    Assert-Log -LogName '05_03_snapshot_restore_check.log' -Needle 'RESTORE_CHECK_PASS'
    $restoreShow = Capture-ShowCreate -OutName '05_after_snapshot_restore_show_create.txt'
    Assert-SameLines -Expected $baselineShow -Actual $restoreShow -Title 'SHOW CREATE TABLE baseline vs snapshot restore' -OutName '05_show_create_compare.txt'
    $restoreChecksums = Capture-Checksums -OutName '05_after_snapshot_restore_checksums.txt'
    Assert-SameLines -Expected $baselineChecksums -Actual $restoreChecksums -Title 'CHECKSUM TABLE baseline vs snapshot restore' -OutName '05_checksums_compare.txt'

    Write-Host '=== 场景 6：P2 默认商户幂等键不一致保护（先于事务阻断） ==='
    Reset-Databases '06'
    Run-SqlFile -RemoteFile '/tmp/init05/scripts/01_valid_legacy_fixture.sql' -LogName '06_02_fixture_valid.log'
    Run-SqlFile -RemoteFile '/tmp/init05/scripts/P0_precheck.sql' -LogName '06_03_P0_precheck.log'
    Assert-Log -LogName '06_03_P0_precheck.log' -Needle "0`tP0_PASS"
    Run-SqlFile -RemoteFile '/tmp/init05/scripts/P1_schema.sql' -LogName '06_04_P1_schema.log'
    $mutSql = "UPDATE hotel_merchant.ht_merchant SET request_key = 'wrong-key-0001' WHERE id = 201; UPDATE hotel_merchant.ht_merchant SET request_hash = SHA2('WRONG_HASH_FOR_GUARD_TEST', 256) WHERE id = 205;"
    Invoke-MysqlText -Sql $mutSql -LogName '06_05_mutate_guard_input.log' -Database 'hotel_platform' -Quiet | Out-Null
    Run-SqlFile -RemoteFile '/tmp/init05/scripts/P2_backfill.sql' -LogName '06_06_P2_guard_blocked.log' -ExpectFailure
    Assert-Log -LogName '06_06_P2_guard_blocked.log' -Needle 'ERROR 1644'
    Assert-Log -LogName '06_06_P2_guard_blocked.log' -Needle 'P2 blocked: default merchant request key/hash mismatch'
    Run-SqlFile -RemoteFile '/tmp/init05/scripts/guard/p2_guard_unchanged_check.sql' -LogName '06_07_p2_guard_unchanged_check.log'
    Assert-Log -LogName '06_07_p2_guard_unchanged_check.log' -Needle 'P2_GUARD_UNCHANGED_PASS'

    Write-Host '=== 场景 7：P0 阻断矩阵（20 项）且不执行 DDL ==='
    Reset-Databases '07'
    Run-SqlFile -RemoteFile '/tmp/init05/scripts/02_blocker_matrix.sql' -LogName '07_02_fixture_blocker.log'
    Run-SqlFile -RemoteFile '/tmp/init05/scripts/P0_precheck.sql' -LogName '07_03_P0_blocker.log'
    Assert-Log -LogName '07_03_P0_blocker.log' -Needle "20`tP0_BLOCKED"
    Run-SqlFile -RemoteFile '/tmp/init05/scripts/blocker_post_check.sql' -LogName '07_04_blocker_schema_unchanged.log'
    Assert-Log -LogName '07_04_blocker_schema_unchanged.log' -Needle 'BLOCKER_SCHEMA_UNCHANGED_PASS'

    Write-Host '=== 场景 8：P0-10A/10B 既有唯一键重复检测（隔离库临时移除既有 UK 构造） ==='
    Reset-Databases '08'
    Run-SqlFile -RemoteFile '/tmp/init05/scripts/01_valid_legacy_fixture.sql' -LogName '08_02_fixture_valid.log'
    $dropUkSql = 'ALTER TABLE hotel_platform.ht_tenant_membership DROP INDEX uk_tenant_user; ALTER TABLE hotel_platform.ht_tenant_role DROP INDEX uk_tenant_role_code;'
    Invoke-MysqlText -Sql $dropUkSql -LogName '08_03_drop_legacy_uk_test_only.log' -Database 'hotel_platform' -Quiet | Out-Null
    Run-SqlFile -RemoteFile '/tmp/init05/scripts/03_existing_unique_keys_duplicates.sql' -LogName '08_04_insert_duplicate_fixture.log'
    Run-SqlFile -RemoteFile '/tmp/init05/scripts/P0_precheck.sql' -LogName '08_05_P0_detects_existing_duplicates.log'
    Assert-Log -LogName '08_05_P0_detects_existing_duplicates.log' -Needle "2`tP0_BLOCKED"
    Assert-Log -LogName '08_05_P0_detects_existing_duplicates.log' -Needle 'P0-10A'
    Assert-Log -LogName '08_05_P0_detects_existing_duplicates.log' -Needle '101:1199'
    Assert-Log -LogName '08_05_P0_detects_existing_duplicates.log' -Needle 'P0-10B'
    Assert-Log -LogName '08_05_P0_detects_existing_duplicates.log' -Needle '101:R_TENANT_ADMIN'

    $gitHead = (& git -C $repoRoot rev-parse HEAD | Out-String).Trim()
    $summary = @(
        'INIT-05 DB V1.4 隔离 MySQL 8 验证：PASS',
        "run_at_local=$((Get-Date).ToString('yyyy-MM-ddTHH:mm:ssK'))",
        "docker_server=$dockerVersion",
        "mysql_image=$Image",
        "mysql_server=$mysqlVersion",
        "repo_head=$gitHead",
        'scenarios=valid_migration;unique_constraints;P0_reentry;structure_rollback;snapshot_restore;P2_guard;P0_blocker_matrix;P0_10_detection',
        'result=ALL_PASS'
    ) -join "`n"
    Set-Content -LiteralPath (Join-Path $EvidenceDir 'run-summary.txt') -Value $summary -Encoding utf8
    Write-Host '=== ALL_PASS ==='
}
finally {
    if ($containerStarted) {
        & $DockerBin cp "${ContainerName}:/tmp/init05/logs/." $logDir 2>$null | Out-Null
        & $DockerBin rm -f $ContainerName 2>$null | Out-Null
    }
}
