command: mvn -B -f backend/pom.xml -DskipTests package dependency:list -DoutputType=text -DoutputStyle=flat
baseline worktree: e056b33 (%TEMP%\\hotel-init04-base)
current worktree: feature/init-04-infrastructure-base working tree
baseline packages=349 unique-announcements=86 hit-rows=94
current packages=347 unique-announcements=72 hit-rows=80
new=0 removed_or_fixed=14 new_CRITICAL=0 new_HIGH=0
current severity: CRITICAL=14 HIGH=29 MODERATE=29
residual: 3 new MODERATE vs INIT-03 eec7d2 (OTel api 1.49.0 x2, netty native x1) are pre-existing in baseline and not new HIGH
osv source: api.osv.dev batch query; see osv-details.json in temp
