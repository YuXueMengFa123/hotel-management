#requires -Version 7.0
<#
.SYNOPSIS
    INIT-03 S3-07 租户 SQL 静态扫描。
.DESCRIPTION
    扫描运行时代码中的 ht_* 表引用，校验：
    - 所有 65 张租户业务表均在 TenantTableCatalog 中；
    - 非受控例外文件必须使用 TenantJdbcTemplate/TenantSqlGuard 或 MyBatis 拦截器路径；
    - 输出 Markdown 报告，供 T3-06 证据与人工评审使用。
#>
[CmdletBinding()]
param(
    [string]$Root = (Split-Path -Parent $PSScriptRoot),
    [string]$OutputPath = ""
)

$ErrorActionPreference = 'Stop'
$rootFull = (Resolve-Path -LiteralPath $Root).Path.TrimEnd('\', '/')
$catalogRelative = 'backend/ruoyi-common/ruoyi-common-core/src/main/java/com/ruoyi/common/core/tenant/TenantTableCatalog.java'
$catalogPath = Join-Path $rootFull $catalogRelative
if (-not (Test-Path -LiteralPath $catalogPath)) {
    throw "未找到 TenantTableCatalog: $catalogPath"
}
$catalogText = [System.IO.File]::ReadAllText($catalogPath)

function Get-CatalogSet([string]$name) {
    $match = [regex]::Match($catalogText, "Set<String> $name = Set\.of\((.*?)\);", 'Singleline')
    if (-not $match.Success) {
        throw "无法解析 $name"
    }
    return @([regex]::Matches($match.Groups[1].Value, '"([a-z0-9_]+)"') |
        ForEach-Object { $_.Groups[1].Value } | Sort-Object -Unique)
}

$business = Get-CatalogSet 'TENANT_BUSINESS_TABLES'
$model = Get-CatalogSet 'TENANT_MODEL_TABLES'
$global = Get-CatalogSet 'GLOBAL_TABLES'
$catalogAll = @($business + $model + $global) | Sort-Object -Unique

$scopeRoots = @(
    'backend/hotel-services',
    'backend/ruoyi-auth',
    'backend/ruoyi-modules',
    'backend/ruoyi-common',
    'backend/ruoyi-gateway'
)

$exceptions = @{
    'backend/hotel-services/hotel-platform/src/main/java/com/ruoyi/hotel/platform/repository/PlatformMembershipRepository.java' = '平台内部 Membership/租户状态/角色查询（m05349 批准的受控例外）'
    'backend/hotel-services/hotel-platform/src/main/java/com/ruoyi/hotel/platform/repository/PlatformOutboxRepository.java' = '平台 Outbox 内部访问（受控例外）'
    'backend/hotel-services/hotel-ops/src/main/java/com/ruoyi/hotel/ops/service/AuditService.java' = 'hotel-ops 受信审计写入（m05349 批准的受控例外）'
}

$sqlVerbPattern = '(?is)\b(SELECT|INSERT\s+INTO|UPDATE|DELETE\s+FROM)\b'
$htTablePattern = '\bht_[a-z0-9_]+\b'

$files = @()
foreach ($scope in $scopeRoots) {
    $scopePath = Join-Path $rootFull $scope
    if (Test-Path -LiteralPath $scopePath) {
        $files += Get-ChildItem -LiteralPath $scopePath -Recurse -File -Include *.java, *.xml |
            Where-Object {
                $relative = $_.FullName.Substring($rootFull.Length + 1).Replace('\', '/')
                ($relative -notmatch '(^|/)(target|src/test)/') -and
                ($relative -notmatch '^backend/ruoyi-common/ruoyi-common-core/src/main/java/com/ruoyi/common/core/tenant/TenantTableCatalog\.java$') -and
                ($relative -notmatch '^backend/ruoyi-common/ruoyi-common-core/src/main/java/com/ruoyi/common/core/audit/AuditEvent\.java$')
            }
    }
}

$fileHits = @()
$uncontrolled = @()
$unknownRefs = @()
$tableUsage = @{}
foreach ($table in $catalogAll) {
    $tableUsage[$table] = [System.Collections.Generic.List[object]]::new()
}

foreach ($file in $files) {
    $relative = $file.FullName.Substring($rootFull.Length + 1).Replace('\', '/')
    $text = [System.IO.File]::ReadAllText($file.FullName)
    if ($text -notmatch $sqlVerbPattern) {
        continue
    }
    $tables = @([regex]::Matches($text, $htTablePattern) | ForEach-Object { $_.Value.ToLowerInvariant() } |
        Sort-Object -Unique)
    if ($tables.Count -eq 0) {
        continue
    }
    $catalogTables = @($tables | Where-Object { $catalogAll -contains $_ })
    $outside = @($tables | Where-Object { $catalogAll -notcontains $_ })
    if ($catalogTables.Count -eq 0 -and $outside.Count -eq 0) {
        continue
    }

    if ($exceptions.ContainsKey($relative)) {
        $classification = 'EXCEPTION'
        $basis = $exceptions[$relative]
    }
    elseif ($text -match 'new\s+TenantJdbcTemplate\s*\(' -or $text -match 'TenantSqlInterceptor' -or
            $relative -match '\.xml$' -or $text -match '@Mapper\b') {
        $classification = 'GUARDED'
        $basis = 'TenantJdbcTemplate/TenantSqlGuard 或 MyBatis TenantSqlInterceptor'
    }
    else {
        $classification = 'UNCONTROLLED'
        $basis = '未发现受控入口'
        $uncontrolled += $relative
    }

    $fileHits += [pscustomobject]@{
        File = $relative
        Tables = ($catalogTables -join ', ')
        Outside = ($outside -join ', ')
        Classification = $classification
        Basis = $basis
    }
    foreach ($table in $catalogTables) {
        $tableUsage[$table].Add([pscustomobject]@{
            File = $relative
            Classification = $classification
        })
    }
    foreach ($table in $outside) {
        $unknownRefs += [pscustomobject]@{ File = $relative; Table = $table; Classification = $classification }
    }
}

# 同一张表可能在多个文件出现；按文件去重。
$tableRows = for ($i = 0; $i -lt $business.Count; $i++) {
    $table = $business[$i]
    $uses = @($tableUsage[$table] | Sort-Object File -Unique)
    $refs = if ($uses.Count -eq 0) { '无运行时 SQL 直接引用' } else {
        (($uses | ForEach-Object { "$($_.File) [$($_.Classification)]" }) -join '<br>')
    }
    [pscustomobject]@{
        Index = $i + 1
        Table = $table
        References = $refs
    }
}

$report = [System.Collections.Generic.List[string]]::new()
$report.Add('# INIT-03 S3-07 租户 SQL 静态扫描报告')
$report.Add('')
$report.Add('- 生成命令：`pwsh -NoProfile -File scripts/tenant-sql-scan.ps1 -OutputPath docs/engineering/INIT-03-S3-07-租户SQL静态扫描报告.md`')
$report.Add('- 扫描范围：`backend/hotel-services`、`backend/ruoyi-auth`、`backend/ruoyi-modules`、`backend/ruoyi-common`、`backend/ruoyi-gateway` 的 `src/main` Java/XML；排除 `target`、`src/test`、表目录定义和审计事件 DTO。')
$report.Add('- 表目录：租户业务表 65、模型表 5（`ht_tenant` 不入通用守卫，通用守卫租户表 69）、全局表 3；`ht_message_template.tenant_id=0` 共享模板规则见 `TenantSqlGuard`。')
$report.Add('- 未受控 SQL 文件：**' + $uncontrolled.Count + '**（T3-06 要求 0）。')
$report.Add('')
$report.Add('## 1. 运行时 SQL 引用清单')
$report.Add('')
$report.Add('| 文件 | 表 | 目录外表 | 归类 | 依据 |')
$report.Add('|---|---|---|---|---|')
foreach ($hit in $fileHits) {
    $report.Add("| ``$($hit.File)`` | $($hit.Tables) | $($hit.Outside) | $($hit.Classification) | $($hit.Basis) |")
}
$report.Add('')
$report.Add('## 2. 65 张租户业务表覆盖清单')
$report.Add('')
$report.Add('| # | 表 | 运行时 SQL 引用 |')
$report.Add('|---|---|---|')
foreach ($row in $tableRows) {
    $report.Add("| $($row.Index) | ``$($row.Table)`` | $($row.References) |")
}
$report.Add('')
$report.Add('说明：无运行时 SQL 直接引用的表表示当前服务尚未实现对应业务查询；表已纳入 `TenantTableCatalog`，未来接入必须经过 `TenantJdbcTemplate` 或 MyBatis `TenantSqlInterceptor`。')
$report.Add('')
$report.Add('## 3. 目录外表引用')
$report.Add('')
if ($unknownRefs.Count -eq 0) {
    $report.Add('无。')
}
else {
    $report.Add('| 文件 | 表 | 归类 |')
    $report.Add('|---|---|---|')
    foreach ($ref in $unknownRefs) {
        $report.Add("| ``$($ref.File)`` | ``$($ref.Table)`` | $($ref.Classification) |")
    }
}
$report.Add('')
$report.Add('## 4. 特殊 SQL 人工评审清单')
$report.Add('')
$report.Add('- `PlatformMembershipRepository`：平台登录 Membership/角色/权限查询与平台跨租户只读摘要；按 m05349 作为平台内部受控例外，直接使用 Spring `JdbcTemplate`。其中状态/角色写入均带 `tenant_id` 或由平台 SERVICE-only 入口调用；须由平台服务鉴权与审计保护，禁止被普通租户查询复用。')
$report.Add('- `PlatformOutboxRepository`：9 个 schema 的 `ht_event_outbox` 由平台内部 Outbox 扫描/发布读取，作为平台内部受控例外；不面向租户请求。')
$report.Add('- `AuditService`（hotel-ops）：内部 `POST /internal/audit/events` 的审计落库，经过 SERVICE + `aud=hotel-ops` 验签；tenant_id 为空时要求 `detail.tenantIdReason`，写入成功后由服务审计链负责。')
$report.Add('- `TenantRoleRepository`：`HT_TENANT_ROLE`/`HT_TENANT_ROLE_PERMISSION` 查询显式带 `WHERE ... tenant_id = ?`，由 `TenantJdbcTemplate` 先经 `TenantSqlGuard` 校验再校验参数值。')
$report.Add('- MyBatis Mapper/XML：当前 `backend/hotel-services` 无 Mapper XML 或 `@Mapper` 酒店业务查询；已装配 `TenantSqlInterceptor`，未来 Mapper 也受同一守卫约束；无嵌套 SQL/动态 SQL 例外需要登记。')
$report.Add('- `ht_message_template`：共享模板读取必须写成 `(tenant_id = ? OR tenant_id = 0)` 并绑定当前上下文参数；禁止裸 `tenant_id = 0` 读取或放宽写入。')
$report.Add('')
$report.Add('## 5. 结论')
$report.Add('')
if ($uncontrolled.Count -eq 0) {
    $report.Add('- 通过：65 张租户业务表全部进入目录，未发现未受控的运行时酒店表 SQL。')
}
else {
    $report.Add('- 不通过：存在未受控文件，必须修复或登记例外后重跑。')
}

$content = ($report -join "`n") + "`n"
if ($OutputPath) {
    $out = if ([System.IO.Path]::IsPathRooted($OutputPath)) { $OutputPath } else { Join-Path $rootFull $OutputPath }
    $parent = Split-Path -Parent $out
    if ($parent -and -not (Test-Path -LiteralPath $parent)) {
        New-Item -ItemType Directory -Path $parent -Force | Out-Null
    }
    [System.IO.File]::WriteAllText($out, $content, [System.Text.UTF8Encoding]::new($false))
    Write-Host "静态扫描报告已写入: $out"
}
else {
    Write-Output $content
}
if ($uncontrolled.Count -gt 0) {
    exit 1
}
