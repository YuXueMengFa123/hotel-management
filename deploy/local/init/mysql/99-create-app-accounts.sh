#!/bin/sh
set -eu

# 首次初始化数据卷时创建最小权限业务账号；已有数据卷由 deploy/local 的账号初始化步骤重复执行。
: "${MYSQL_ROOT_PASSWORD:?MYSQL_ROOT_PASSWORD required}"
: "${HOTEL_DB_PASSWORD:?HOTEL_DB_PASSWORD required}"
: "${HOTEL_NACOS_DB_PASSWORD:?HOTEL_NACOS_DB_PASSWORD required}"

mysql -uroot -p"$MYSQL_ROOT_PASSWORD" <<SQL
CREATE USER IF NOT EXISTS 'ruoyi_system'@'%' IDENTIFIED BY '${HOTEL_DB_PASSWORD}';
ALTER USER 'ruoyi_system'@'%' IDENTIFIED BY '${HOTEL_DB_PASSWORD}';
CREATE USER IF NOT EXISTS 'hotel_nacos'@'%' IDENTIFIED BY '${HOTEL_NACOS_DB_PASSWORD}';
ALTER USER 'hotel_nacos'@'%' IDENTIFIED BY '${HOTEL_NACOS_DB_PASSWORD}';
CREATE USER IF NOT EXISTS 'hotel_platform'@'%' IDENTIFIED BY '${HOTEL_DB_PASSWORD}';
ALTER USER 'hotel_platform'@'%' IDENTIFIED BY '${HOTEL_DB_PASSWORD}';
CREATE USER IF NOT EXISTS 'hotel_merchant'@'%' IDENTIFIED BY '${HOTEL_DB_PASSWORD}';
ALTER USER 'hotel_merchant'@'%' IDENTIFIED BY '${HOTEL_DB_PASSWORD}';
CREATE USER IF NOT EXISTS 'hotel_product'@'%' IDENTIFIED BY '${HOTEL_DB_PASSWORD}';
ALTER USER 'hotel_product'@'%' IDENTIFIED BY '${HOTEL_DB_PASSWORD}';
CREATE USER IF NOT EXISTS 'hotel_inventory'@'%' IDENTIFIED BY '${HOTEL_DB_PASSWORD}';
ALTER USER 'hotel_inventory'@'%' IDENTIFIED BY '${HOTEL_DB_PASSWORD}';
CREATE USER IF NOT EXISTS 'hotel_order'@'%' IDENTIFIED BY '${HOTEL_DB_PASSWORD}';
ALTER USER 'hotel_order'@'%' IDENTIFIED BY '${HOTEL_DB_PASSWORD}';
CREATE USER IF NOT EXISTS 'hotel_trade'@'%' IDENTIFIED BY '${HOTEL_DB_PASSWORD}';
ALTER USER 'hotel_trade'@'%' IDENTIFIED BY '${HOTEL_DB_PASSWORD}';
CREATE USER IF NOT EXISTS 'hotel_member'@'%' IDENTIFIED BY '${HOTEL_DB_PASSWORD}';
ALTER USER 'hotel_member'@'%' IDENTIFIED BY '${HOTEL_DB_PASSWORD}';
CREATE USER IF NOT EXISTS 'hotel_message'@'%' IDENTIFIED BY '${HOTEL_DB_PASSWORD}';
ALTER USER 'hotel_message'@'%' IDENTIFIED BY '${HOTEL_DB_PASSWORD}';
CREATE USER IF NOT EXISTS 'hotel_ops'@'%' IDENTIFIED BY '${HOTEL_DB_PASSWORD}';
ALTER USER 'hotel_ops'@'%' IDENTIFIED BY '${HOTEL_DB_PASSWORD}';
GRANT SELECT, INSERT, UPDATE, DELETE ON \`ry-cloud\`.* TO 'ruoyi_system'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON \`hotel_platform\`.* TO 'hotel_platform'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON \`hotel_merchant\`.* TO 'hotel_merchant'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON \`hotel_product\`.* TO 'hotel_product'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON \`hotel_inventory\`.* TO 'hotel_inventory'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON \`hotel_order\`.* TO 'hotel_order'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON \`hotel_trade\`.* TO 'hotel_trade'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON \`hotel_member\`.* TO 'hotel_member'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON \`hotel_message\`.* TO 'hotel_message'@'%';
GRANT SELECT, INSERT, UPDATE, DELETE ON \`hotel_ops\`.* TO 'hotel_ops'@'%';
GRANT ALL PRIVILEGES ON \`ry-config\`.* TO 'hotel_nacos'@'%';
FLUSH PRIVILEGES;
SQL
