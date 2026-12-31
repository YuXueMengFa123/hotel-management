-- MySQL dump 10.13  Distrib 8.0.46, for Linux (x86_64)
--
-- Host: localhost    Database: hotel_platform
-- ------------------------------------------------------
-- Server version	8.0.46

/*!40101 SET @OLD_CHARACTER_SET_CLIENT=@@CHARACTER_SET_CLIENT */;
/*!40101 SET @OLD_CHARACTER_SET_RESULTS=@@CHARACTER_SET_RESULTS */;
/*!40101 SET @OLD_COLLATION_CONNECTION=@@COLLATION_CONNECTION */;
/*!50503 SET NAMES utf8mb4 */;
/*!40103 SET @OLD_TIME_ZONE=@@TIME_ZONE */;
/*!40103 SET TIME_ZONE='+00:00' */;
/*!40014 SET @OLD_UNIQUE_CHECKS=@@UNIQUE_CHECKS, UNIQUE_CHECKS=0 */;
/*!40014 SET @OLD_FOREIGN_KEY_CHECKS=@@FOREIGN_KEY_CHECKS, FOREIGN_KEY_CHECKS=0 */;
/*!40101 SET @OLD_SQL_MODE=@@SQL_MODE, SQL_MODE='NO_AUTO_VALUE_ON_ZERO' */;
/*!40111 SET @OLD_SQL_NOTES=@@SQL_NOTES, SQL_NOTES=0 */;

--
-- Current Database: `hotel_platform`
--

/*!40000 DROP DATABASE IF EXISTS `hotel_platform`*/;

CREATE DATABASE /*!32312 IF NOT EXISTS*/ `hotel_platform` /*!40100 DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci */ /*!80016 DEFAULT ENCRYPTION='N' */;

USE `hotel_platform`;

--
-- Table structure for table `ht_city`
--

DROP TABLE IF EXISTS `ht_city`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ht_city` (
  `id` bigint NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
  `parent_id` bigint NOT NULL DEFAULT '0' COMMENT '上级城市或父级记录ID',
  `city_code` varchar(20) NOT NULL COMMENT '城市行政区划代码',
  `city_name` varchar(64) NOT NULL COMMENT '城市名称',
  `city_level` tinyint NOT NULL COMMENT '行政区划级别',
  `sort_no` int NOT NULL DEFAULT '0' COMMENT '显示排序值',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '启用状态：0-禁用，1-启用',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_city_code` (`city_code`),
  KEY `idx_parent_sort` (`parent_id`,`sort_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='城市信息';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `ht_city`
--

LOCK TABLES `ht_city` WRITE;
/*!40000 ALTER TABLE `ht_city` DISABLE KEYS */;
INSERT INTO `ht_city` VALUES (1,0,'110100','北京市',1,1,1);
/*!40000 ALTER TABLE `ht_city` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `ht_event_outbox`
--

DROP TABLE IF EXISTS `ht_event_outbox`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ht_event_outbox` (
  `id` bigint NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
  `tenant_id` bigint DEFAULT NULL COMMENT '租户ID；平台级事件可为空',
  `merchant_id` bigint DEFAULT NULL COMMENT '商户ID；未关联商户的事件可为空',
  `store_id` bigint DEFAULT NULL COMMENT '门店ID；未关联门店的事件可为空',
  `operator_id` bigint DEFAULT NULL COMMENT '操作人用户ID；系统事件可为空',
  `trace_id` varchar(128) DEFAULT NULL COMMENT '请求链路追踪ID',
  `event_id` varchar(128) NOT NULL COMMENT '本地Outbox事件唯一ID，服务内唯一',
  `aggregate_type` varchar(64) NOT NULL COMMENT '事件聚合根类型，例如ORDER、PAYMENT、INVENTORY',
  `aggregate_id` varchar(64) NOT NULL COMMENT '事件聚合根业务主键或业务编号',
  `event_type` varchar(128) NOT NULL COMMENT '事件类型编码',
  `payload` json NOT NULL COMMENT '待发布业务事件完整载荷（JSON），与本地业务事务同库提交',
  `publish_status` varchar(24) NOT NULL DEFAULT 'PENDING' COMMENT '事件发布状态：PENDING-待发布及重试；SUCCESS-已发布',
  `retry_count` int NOT NULL DEFAULT '0' COMMENT '已重试次数',
  `next_retry_time` datetime(3) DEFAULT NULL COMMENT '下次重试时间（UTC）',
  `publish_time` datetime(3) DEFAULT NULL COMMENT '事件发布时间（UTC）',
  `create_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_event_id` (`event_id`),
  KEY `idx_publish` (`publish_status`,`next_retry_time`),
  KEY `idx_tenant_create` (`tenant_id`,`create_time`),
  KEY `idx_aggregate` (`aggregate_type`,`aggregate_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='业务事件Outbox';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `ht_event_outbox`
--

LOCK TABLES `ht_event_outbox` WRITE;
/*!40000 ALTER TABLE `ht_event_outbox` DISABLE KEYS */;
INSERT INTO `ht_event_outbox` VALUES (601,101,201,301,1101,'trace-valid-1','evt-valid-1','TENANT','101','TENANT_STATUS_CHANGED','{\"tenantId\": 101, \"toStatus\": \"ACTIVE\"}','PENDING',0,NULL,NULL,'2026-12-31 07:13:34.725');
/*!40000 ALTER TABLE `ht_event_outbox` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `ht_platform_config`
--

DROP TABLE IF EXISTS `ht_platform_config`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ht_platform_config` (
  `id` bigint NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
  `config_key` varchar(128) NOT NULL COMMENT '配置项键名',
  `config_value` text COMMENT '配置项值',
  `config_type` varchar(32) NOT NULL DEFAULT 'STRING' COMMENT '配置值类型',
  `config_desc` varchar(255) DEFAULT NULL COMMENT '配置项说明',
  `status` tinyint NOT NULL DEFAULT '1' COMMENT '启用状态：0-禁用，1-启用',
  `create_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
  `update_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_config_key` (`config_key`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='平台配置';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `ht_platform_config`
--

LOCK TABLES `ht_platform_config` WRITE;
/*!40000 ALTER TABLE `ht_platform_config` DISABLE KEYS */;
INSERT INTO `ht_platform_config` VALUES (1,'hotel.name','INIT05 验证酒店','STRING','验证平台配置',1,'2026-12-31 07:13:34.672','2026-12-31 07:13:34.672');
/*!40000 ALTER TABLE `ht_platform_config` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `ht_tenant`
--

DROP TABLE IF EXISTS `ht_tenant`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ht_tenant` (
  `id` bigint NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
  `tenant_no` varchar(32) NOT NULL COMMENT '租户编号，全平台唯一',
  `tenant_name` varchar(128) NOT NULL COMMENT '租户名称',
  `tenant_type` varchar(16) NOT NULL DEFAULT 'SINGLE' COMMENT '租户类型：GROUP-集团；SINGLE-单体',
  `tenant_status` varchar(20) NOT NULL DEFAULT 'PENDING' COMMENT '租户状态：PENDING/ACTIVE/SUSPENDED/CLOSED',
  `init_status` varchar(20) NOT NULL DEFAULT 'PENDING' COMMENT '默认商户初始化状态：PENDING/PROCESSING/SUCCESS/FAILED',
  `default_merchant_id` bigint DEFAULT NULL COMMENT '默认商户ID，由商户服务异步创建并回填',
  `contact_name` varchar(64) DEFAULT NULL COMMENT '租户联系人',
  `contact_phone` varchar(32) DEFAULT NULL COMMENT '租户联系电话',
  `expire_time` datetime(3) DEFAULT NULL COMMENT '租户服务到期时间（UTC），为空表示不设到期时间',
  `remark` varchar(500) DEFAULT NULL COMMENT '备注信息',
  `version` bigint NOT NULL DEFAULT '0' COMMENT '乐观锁版本号',
  `create_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
  `update_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_tenant_no` (`tenant_no`),
  KEY `idx_tenant_status` (`tenant_status`,`create_time`),
  KEY `idx_init_status` (`init_status`,`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='租户主表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `ht_tenant`
--

LOCK TABLES `ht_tenant` WRITE;
/*!40000 ALTER TABLE `ht_tenant` DISABLE KEYS */;
INSERT INTO `ht_tenant` VALUES (100,'T100','集团租户','GROUP','ACTIVE','SUCCESS',NULL,'集团联系人','13800000100',NULL,NULL,7,'2026-12-31 07:13:34.689','2026-12-31 07:13:34.689'),(101,'T101','单体已开通租户','SINGLE','ACTIVE','SUCCESS',201,'租户甲','13800000101',NULL,NULL,3,'2026-12-31 07:13:34.689','2026-12-31 07:13:34.689'),(102,'T102','单体待初始化租户','SINGLE','PENDING','PENDING',NULL,'租户乙','13800000102',NULL,NULL,0,'2026-12-31 07:13:34.689','2026-12-31 07:13:34.689'),(103,'T103','单体初始化中租户','SINGLE','PENDING','PROCESSING',NULL,'租户丙','13800000103',NULL,NULL,0,'2026-12-31 07:13:34.689','2026-12-31 07:13:34.689'),(104,'T104','单体旧禁用租户','SINGLE','DISABLED','SUCCESS',205,'租户丁','13800000104',NULL,NULL,2,'2026-01-01 00:00:00.000','2026-01-02 00:00:00.000'),(105,'T105','单体暂停租户','SINGLE','SUSPENDED','SUCCESS',206,'租户戊','13800000105',NULL,NULL,0,'2026-12-31 07:13:34.689','2026-12-31 07:13:34.689'),(106,'T106','单体关闭租户','SINGLE','CLOSED','SUCCESS',207,'租户己','13800000106',NULL,NULL,0,'2026-12-31 07:13:34.689','2026-12-31 07:13:34.689');
/*!40000 ALTER TABLE `ht_tenant` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `ht_tenant_membership`
--

DROP TABLE IF EXISTS `ht_tenant_membership`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ht_tenant_membership` (
  `id` bigint NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
  `tenant_id` bigint NOT NULL COMMENT '所属租户ID',
  `sys_user_id` bigint NOT NULL COMMENT '关联若依系统用户主键ID',
  `membership_status` varchar(20) NOT NULL DEFAULT 'INVITED' COMMENT '成员状态：INVITED/ACTIVE/DISABLED/QUIT',
  `is_owner` tinyint NOT NULL DEFAULT '0' COMMENT '是否租户所有者：0-否，1-是',
  `joined_time` datetime(3) DEFAULT NULL COMMENT '加入租户时间（UTC）',
  `create_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
  `update_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_tenant_user` (`tenant_id`,`sys_user_id`),
  KEY `idx_user_status` (`sys_user_id`,`membership_status`),
  KEY `idx_tenant_status` (`tenant_id`,`membership_status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='租户成员关系';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `ht_tenant_membership`
--

LOCK TABLES `ht_tenant_membership` WRITE;
/*!40000 ALTER TABLE `ht_tenant_membership` DISABLE KEYS */;
INSERT INTO `ht_tenant_membership` VALUES (1001,100,1100,'ACTIVE',1,NULL,'2026-12-31 07:13:34.699','2026-12-31 07:13:34.699'),(1002,101,1101,'ACTIVE',1,NULL,'2026-12-31 07:13:34.699','2026-12-31 07:13:34.699'),(1003,102,1102,'ACTIVE',1,NULL,'2026-12-31 07:13:34.699','2026-12-31 07:13:34.699'),(1004,103,1103,'ACTIVE',1,NULL,'2026-12-31 07:13:34.699','2026-12-31 07:13:34.699'),(1005,104,1104,'ACTIVE',1,NULL,'2026-12-31 07:13:34.699','2026-12-31 07:13:34.699'),(1006,105,1105,'ACTIVE',1,NULL,'2026-12-31 07:13:34.699','2026-12-31 07:13:34.699'),(1007,106,1106,'ACTIVE',1,NULL,'2026-12-31 07:13:34.699','2026-12-31 07:13:34.699'),(1008,101,1199,'ACTIVE',0,NULL,'2026-12-31 07:13:34.699','2026-12-31 07:13:34.699'),(1009,101,1200,'INVITED',0,NULL,'2026-12-31 07:13:34.699','2026-12-31 07:13:34.699');
/*!40000 ALTER TABLE `ht_tenant_membership` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `ht_tenant_membership_role`
--

DROP TABLE IF EXISTS `ht_tenant_membership_role`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ht_tenant_membership_role` (
  `id` bigint NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
  `tenant_id` bigint NOT NULL COMMENT '所属租户ID',
  `membership_id` bigint NOT NULL COMMENT '租户成员关系ID',
  `role_id` bigint NOT NULL COMMENT '租户角色ID',
  `create_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_membership_role` (`membership_id`,`role_id`),
  KEY `idx_tenant_membership` (`tenant_id`,`membership_id`),
  KEY `idx_tenant_role` (`tenant_id`,`role_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='租户成员角色关联';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `ht_tenant_membership_role`
--

LOCK TABLES `ht_tenant_membership_role` WRITE;
/*!40000 ALTER TABLE `ht_tenant_membership_role` DISABLE KEYS */;
INSERT INTO `ht_tenant_membership_role` VALUES (501,101,1002,301,'2026-12-31 07:13:34.718'),(502,101,1008,302,'2026-12-31 07:13:34.718');
/*!40000 ALTER TABLE `ht_tenant_membership_role` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `ht_tenant_role`
--

DROP TABLE IF EXISTS `ht_tenant_role`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ht_tenant_role` (
  `id` bigint NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
  `tenant_id` bigint NOT NULL COMMENT '所属租户ID',
  `role_code` varchar(64) NOT NULL COMMENT '租户内角色编码',
  `role_name` varchar(128) NOT NULL COMMENT '角色名称',
  `data_scope_type` varchar(32) NOT NULL DEFAULT 'ALL_MERCHANT' COMMENT '数据范围：ALL_MERCHANT/ASSIGNED_MERCHANT/ASSIGNED_STORE',
  `is_system` tinyint NOT NULL DEFAULT '0' COMMENT '是否系统内置角色：0-否，1-是',
  `role_status` tinyint NOT NULL DEFAULT '1' COMMENT '角色状态：0-禁用，1-启用',
  `create_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
  `update_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_tenant_role_code` (`tenant_id`,`role_code`),
  KEY `idx_tenant_status` (`tenant_id`,`role_status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='租户角色';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `ht_tenant_role`
--

LOCK TABLES `ht_tenant_role` WRITE;
/*!40000 ALTER TABLE `ht_tenant_role` DISABLE KEYS */;
INSERT INTO `ht_tenant_role` VALUES (300,100,'GROUP_OWNER','集团管理员','ALL_MERCHANT',1,1,'2026-12-31 07:13:34.704','2026-12-31 07:13:34.704'),(301,101,'R_TENANT_ADMIN','租户管理员','ALL_MERCHANT',1,1,'2026-12-31 07:13:34.704','2026-12-31 07:13:34.704'),(302,101,'R_CASHIER','收银员','ASSIGNED_STORE',0,1,'2026-12-31 07:13:34.704','2026-12-31 07:13:34.704'),(303,102,'R_TENANT_ADMIN','租户管理员','ALL_MERCHANT',1,1,'2026-12-31 07:13:34.704','2026-12-31 07:13:34.704');
/*!40000 ALTER TABLE `ht_tenant_role` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `ht_tenant_role_permission`
--

DROP TABLE IF EXISTS `ht_tenant_role_permission`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ht_tenant_role_permission` (
  `id` bigint NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
  `tenant_id` bigint NOT NULL COMMENT '所属租户ID',
  `role_id` bigint NOT NULL COMMENT '租户角色ID',
  `permission_code` varchar(128) NOT NULL COMMENT '权限资源编码',
  `create_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_role_permission` (`tenant_id`,`role_id`,`permission_code`),
  KEY `idx_tenant_role` (`tenant_id`,`role_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='租户角色权限';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `ht_tenant_role_permission`
--

LOCK TABLES `ht_tenant_role_permission` WRITE;
/*!40000 ALTER TABLE `ht_tenant_role_permission` DISABLE KEYS */;
INSERT INTO `ht_tenant_role_permission` VALUES (401,101,301,'tenant:view','2026-12-31 07:13:34.711');
/*!40000 ALTER TABLE `ht_tenant_role_permission` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Dumping routines for database 'hotel_platform'
--

--
-- Current Database: `hotel_merchant`
--

/*!40000 DROP DATABASE IF EXISTS `hotel_merchant`*/;

CREATE DATABASE /*!32312 IF NOT EXISTS*/ `hotel_merchant` /*!40100 DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci */ /*!80016 DEFAULT ENCRYPTION='N' */;

USE `hotel_merchant`;

--
-- Table structure for table `ht_event_outbox`
--

DROP TABLE IF EXISTS `ht_event_outbox`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ht_event_outbox` (
  `id` bigint NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
  `tenant_id` bigint DEFAULT NULL COMMENT '租户ID；平台级事件可为空',
  `merchant_id` bigint DEFAULT NULL COMMENT '商户ID；未关联商户的事件可为空',
  `store_id` bigint DEFAULT NULL COMMENT '门店ID；未关联门店的事件可为空',
  `operator_id` bigint DEFAULT NULL COMMENT '操作人用户ID；系统事件可为空',
  `trace_id` varchar(128) DEFAULT NULL COMMENT '请求链路追踪ID',
  `event_id` varchar(128) NOT NULL COMMENT '本地Outbox事件唯一ID，服务内唯一',
  `aggregate_type` varchar(64) NOT NULL COMMENT '事件聚合根类型，例如ORDER、PAYMENT、INVENTORY',
  `aggregate_id` varchar(64) NOT NULL COMMENT '事件聚合根业务主键或业务编号',
  `event_type` varchar(128) NOT NULL COMMENT '事件类型编码',
  `payload` json NOT NULL COMMENT '待发布业务事件完整载荷（JSON），与本地业务事务同库提交',
  `publish_status` varchar(24) NOT NULL DEFAULT 'PENDING' COMMENT '事件发布状态：PENDING-待发布及重试；SUCCESS-已发布',
  `retry_count` int NOT NULL DEFAULT '0' COMMENT '已重试次数',
  `next_retry_time` datetime(3) DEFAULT NULL COMMENT '下次重试时间（UTC）',
  `publish_time` datetime(3) DEFAULT NULL COMMENT '事件发布时间（UTC）',
  `create_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_event_id` (`event_id`),
  KEY `idx_publish` (`publish_status`,`next_retry_time`),
  KEY `idx_tenant_create` (`tenant_id`,`create_time`),
  KEY `idx_aggregate` (`aggregate_type`,`aggregate_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='业务事件Outbox';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `ht_event_outbox`
--

LOCK TABLES `ht_event_outbox` WRITE;
/*!40000 ALTER TABLE `ht_event_outbox` DISABLE KEYS */;
INSERT INTO `ht_event_outbox` VALUES (1001,101,201,301,1101,'trace-valid-2','evt-valid-2','MERCHANT','201','DEFAULT_MERCHANT_CREATED','{\"tenantId\": 101, \"merchantId\": 201}','PENDING',0,NULL,NULL,'2026-12-31 07:13:34.755');
/*!40000 ALTER TABLE `ht_event_outbox` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `ht_merchant`
--

DROP TABLE IF EXISTS `ht_merchant`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ht_merchant` (
  `id` bigint NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
  `tenant_id` bigint NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
  `merchant_no` varchar(32) NOT NULL COMMENT '商户编号',
  `merchant_name` varchar(128) NOT NULL COMMENT '商户名称',
  `contact_name` varchar(64) DEFAULT NULL COMMENT '联系人姓名',
  `contact_phone` varchar(32) DEFAULT NULL COMMENT '联系人电话',
  `merchant_status` varchar(20) NOT NULL DEFAULT 'PENDING' COMMENT '商户状态',
  `settlement_mode` varchar(20) NOT NULL DEFAULT 'PLATFORM' COMMENT '商户收款模式：PLATFORM-平台统一收款；MERCHANT-商户独立收款',
  `commission_rate` decimal(8,4) NOT NULL DEFAULT '0.0000' COMMENT '商户默认佣金比例，按小数保存，例如0.0500表示5%',
  `remark` varchar(500) DEFAULT NULL COMMENT '备注信息',
  `create_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
  `update_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_merchant_no` (`merchant_no`),
  KEY `idx_tenant_id` (`tenant_id`),
  KEY `idx_merchant_status` (`merchant_status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户主表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `ht_merchant`
--

LOCK TABLES `ht_merchant` WRITE;
/*!40000 ALTER TABLE `ht_merchant` DISABLE KEYS */;
INSERT INTO `ht_merchant` VALUES (201,101,'M201','默认商户甲','联系人甲','13900000201','ACTIVE','PLATFORM',0.0500,'默认商户','2026-12-31 07:13:34.731','2026-12-31 07:13:34.731'),(202,101,'M202','非默认商户甲','联系人乙','13900000202','ACTIVE','PLATFORM',0.0500,'非默认','2026-12-31 07:13:34.731','2026-12-31 07:13:34.731'),(203,101,'M203','非默认暂停商户','联系人丙','13900000203','SUSPENDED','PLATFORM',0.0500,'非默认','2026-12-31 07:13:34.731','2026-12-31 07:13:34.731'),(205,104,'M205','旧禁用租户默认商户','联系人丁','13900000205','ACTIVE','PLATFORM',0.0500,'默认','2026-12-31 07:13:34.731','2026-12-31 07:13:34.731'),(206,105,'M206','暂停租户默认商户','联系人戊','13900000206','SUSPENDED','PLATFORM',0.0500,'默认','2026-12-31 07:13:34.731','2026-12-31 07:13:34.731'),(207,106,'M207','关闭租户默认商户','联系人己','13900000207','CLOSED','PLATFORM',0.0500,'默认','2026-12-31 07:13:34.731','2026-12-31 07:13:34.731'),(210,100,'M210','集团非默认商户','联系人庚','13900000210','ACTIVE','PLATFORM',0.0500,'集团无默认商户','2026-12-31 07:13:34.731','2026-12-31 07:13:34.731');
/*!40000 ALTER TABLE `ht_merchant` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `ht_merchant_user`
--

DROP TABLE IF EXISTS `ht_merchant_user`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ht_merchant_user` (
  `id` bigint NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
  `tenant_id` bigint NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
  `merchant_id` bigint NOT NULL COMMENT '所属商户ID，用于商户数据隔离',
  `sys_user_id` bigint NOT NULL COMMENT '关联若依系统用户主键ID',
  `employee_no` varchar(32) DEFAULT NULL COMMENT '员工编号',
  `employee_name` varchar(64) DEFAULT NULL COMMENT '员工姓名',
  `employee_status` varchar(20) NOT NULL DEFAULT 'ACTIVE' COMMENT '员工状态',
  `create_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_merchant_user` (`merchant_id`,`sys_user_id`),
  KEY `idx_tenant_id` (`tenant_id`),
  KEY `idx_sys_user` (`sys_user_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='商户员工关联';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `ht_merchant_user`
--

LOCK TABLES `ht_merchant_user` WRITE;
/*!40000 ALTER TABLE `ht_merchant_user` DISABLE KEYS */;
INSERT INTO `ht_merchant_user` VALUES (801,101,201,1199,'E1199','商户成员','ACTIVE','2026-12-31 07:13:34.746');
/*!40000 ALTER TABLE `ht_merchant_user` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `ht_store`
--

DROP TABLE IF EXISTS `ht_store`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ht_store` (
  `id` bigint NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
  `tenant_id` bigint NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
  `merchant_id` bigint NOT NULL COMMENT '所属商户ID，用于商户数据隔离',
  `store_no` varchar(32) NOT NULL COMMENT '门店编号',
  `store_name` varchar(128) NOT NULL COMMENT '门店名称',
  `province_code` varchar(20) DEFAULT NULL COMMENT '省级行政区划代码',
  `city_code` varchar(20) DEFAULT NULL COMMENT '城市行政区划代码',
  `district_code` varchar(20) DEFAULT NULL COMMENT '区县行政区划代码',
  `address` varchar(255) DEFAULT NULL COMMENT '地址文本',
  `longitude` decimal(10,7) DEFAULT NULL COMMENT '经度',
  `latitude` decimal(10,7) DEFAULT NULL COMMENT '纬度',
  `timezone` varchar(64) NOT NULL DEFAULT 'Asia/Shanghai' COMMENT '门店IANA时区标识，用于当地入住日期和营业时间换算',
  `store_status` varchar(20) NOT NULL DEFAULT 'PENDING' COMMENT '门店状态',
  `create_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
  `update_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_merchant_store_no` (`merchant_id`,`store_no`),
  KEY `idx_tenant_id` (`tenant_id`),
  KEY `idx_merchant_status` (`merchant_id`,`store_status`),
  KEY `idx_city_status` (`city_code`,`store_status`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='门店主表';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `ht_store`
--

LOCK TABLES `ht_store` WRITE;
/*!40000 ALTER TABLE `ht_store` DISABLE KEYS */;
INSERT INTO `ht_store` VALUES (301,101,201,'S201','默认商户默认门店','11','110100','110101','北京市东城区测试路1号',NULL,NULL,'Asia/Shanghai','ACTIVE','2026-12-31 07:13:34.737','2026-12-31 07:13:34.737'),(302,101,202,'S202','非默认商户门店','11','110100','110101','北京市东城区测试路2号',NULL,NULL,'Asia/Shanghai','ACTIVE','2026-12-31 07:13:34.737','2026-12-31 07:13:34.737'),(303,105,206,'S206','暂停租户门店','11','110100','110101','北京市东城区测试路6号',NULL,NULL,'Asia/Shanghai','SUSPENDED','2026-12-31 07:13:34.737','2026-12-31 07:13:34.737'),(304,104,205,'S205','旧禁用租户门店','11','110100','110101','北京市东城区测试路5号',NULL,NULL,'Asia/Shanghai','ACTIVE','2026-12-31 07:13:34.737','2026-12-31 07:13:34.737');
/*!40000 ALTER TABLE `ht_store` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `ht_store_business_config`
--

DROP TABLE IF EXISTS `ht_store_business_config`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ht_store_business_config` (
  `id` bigint NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
  `tenant_id` bigint NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
  `store_id` bigint NOT NULL COMMENT '所属门店ID，用于门店维度查询和权限校验',
  `merchant_id` bigint NOT NULL COMMENT '所属商户ID，用于商户数据隔离',
  `standard_checkin_time` time NOT NULL DEFAULT '14:00:00' COMMENT '标准入住时间',
  `standard_checkout_time` time NOT NULL DEFAULT '12:00:00' COMMENT '标准退房时间',
  `confirm_mode` varchar(20) NOT NULL DEFAULT 'MANUAL' COMMENT '订单确认模式：AUTO-自动确认；MANUAL-人工确认',
  `confirm_timeout_minutes` int NOT NULL DEFAULT '30' COMMENT '人工确认超时时长（分钟）',
  `hourly_enabled` tinyint NOT NULL DEFAULT '1' COMMENT '是否启用钟点房销售',
  `long_rent_enabled` tinyint NOT NULL DEFAULT '1' COMMENT '是否启用长租销售',
  `oversell_enabled` tinyint NOT NULL DEFAULT '0' COMMENT '是否允许超售',
  `oversell_limit` int NOT NULL DEFAULT '0' COMMENT '门店级房型超售数量上限，不能增加实体房间数',
  `version` bigint NOT NULL DEFAULT '0' COMMENT '乐观锁版本号',
  `create_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
  `update_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '最后更新时间（UTC）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_store_config` (`store_id`),
  KEY `idx_tenant_id` (`tenant_id`),
  KEY `idx_merchant_store` (`merchant_id`,`store_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='门店业务配置';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `ht_store_business_config`
--

LOCK TABLES `ht_store_business_config` WRITE;
/*!40000 ALTER TABLE `ht_store_business_config` DISABLE KEYS */;
INSERT INTO `ht_store_business_config` VALUES (701,101,301,201,'14:00:00','12:00:00','MANUAL',30,1,1,0,0,4,'2026-12-31 07:13:34.741','2026-12-31 07:13:34.741');
/*!40000 ALTER TABLE `ht_store_business_config` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Table structure for table `ht_store_user`
--

DROP TABLE IF EXISTS `ht_store_user`;
/*!40101 SET @saved_cs_client     = @@character_set_client */;
/*!50503 SET character_set_client = utf8mb4 */;
CREATE TABLE `ht_store_user` (
  `id` bigint NOT NULL COMMENT '主键ID，使用雪花算法或统一ID服务生成',
  `tenant_id` bigint NOT NULL COMMENT '所属租户ID，用于租户数据隔离',
  `merchant_id` bigint NOT NULL COMMENT '所属商户ID，用于商户数据隔离',
  `store_id` bigint NOT NULL COMMENT '所属门店ID，用于门店维度查询和权限校验',
  `sys_user_id` bigint NOT NULL COMMENT '关联若依系统用户主键ID',
  `permission_type` varchar(20) NOT NULL DEFAULT 'NORMAL' COMMENT '门店权限类型',
  `create_time` datetime(3) NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（UTC）',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_store_user` (`store_id`,`sys_user_id`),
  KEY `idx_tenant_id` (`tenant_id`),
  KEY `idx_user_merchant` (`sys_user_id`,`merchant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='员工门店授权';
/*!40101 SET character_set_client = @saved_cs_client */;

--
-- Dumping data for table `ht_store_user`
--

LOCK TABLES `ht_store_user` WRITE;
/*!40000 ALTER TABLE `ht_store_user` DISABLE KEYS */;
INSERT INTO `ht_store_user` VALUES (901,101,201,301,1199,'MANAGER','2026-12-31 07:13:34.750');
/*!40000 ALTER TABLE `ht_store_user` ENABLE KEYS */;
UNLOCK TABLES;

--
-- Dumping routines for database 'hotel_merchant'
--
/*!40103 SET TIME_ZONE=@OLD_TIME_ZONE */;

/*!40101 SET SQL_MODE=@OLD_SQL_MODE */;
/*!40014 SET FOREIGN_KEY_CHECKS=@OLD_FOREIGN_KEY_CHECKS */;
/*!40014 SET UNIQUE_CHECKS=@OLD_UNIQUE_CHECKS */;
/*!40101 SET CHARACTER_SET_CLIENT=@OLD_CHARACTER_SET_CLIENT */;
/*!40101 SET CHARACTER_SET_RESULTS=@OLD_CHARACTER_SET_RESULTS */;
/*!40101 SET COLLATION_CONNECTION=@OLD_COLLATION_CONNECTION */;
/*!40111 SET SQL_NOTES=@OLD_SQL_NOTES */;

-- Dump completed on 2026-12-31  7:13:35
