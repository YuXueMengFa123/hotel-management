-- 负向/正向事务用例执行后的残留检查：预期 RESIDUE_CHECK_PASS。
SET NAMES utf8mb4;

SELECT IF(
    (SELECT COUNT(*) FROM hotel_platform.ht_tenant_membership WHERE id = 1901) = 0
    AND (SELECT COUNT(*) FROM hotel_merchant.ht_merchant WHERE id IN (2901, 2904, 2905)) = 0
    AND (SELECT COUNT(*) FROM hotel_platform.ht_tenant_role WHERE id = 2902) = 0
    AND (SELECT COUNT(*) FROM hotel_platform.ht_tenant WHERE id = 2903) = 0
    AND (SELECT COUNT(*) FROM hotel_merchant.ht_store WHERE id IN (2910, 2911)) = 0,
    'RESIDUE_CHECK_PASS', 'RESIDUE_CHECK_FAILED') AS residue_result,
    (SELECT COUNT(*) FROM hotel_platform.ht_tenant_membership WHERE id = 1901) AS owner_membership_residue,
    (SELECT COUNT(*) FROM hotel_merchant.ht_merchant WHERE id IN (2901, 2904, 2905)) AS merchant_residue,
    (SELECT COUNT(*) FROM hotel_platform.ht_tenant_role WHERE id = 2902) AS role_residue,
    (SELECT COUNT(*) FROM hotel_platform.ht_tenant WHERE id = 2903) AS tenant_residue,
    (SELECT COUNT(*) FROM hotel_merchant.ht_store WHERE id IN (2910, 2911)) AS store_residue;
