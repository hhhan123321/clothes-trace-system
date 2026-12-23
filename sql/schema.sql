-- ============================================================================
-- 基于批次追踪的旧衣物回收捐赠管理系统 —— 数据库物理设计脚本（v2.0）
-- 阶段二产出 | MySQL 8.0.16+ | InnoDB | utf8mb4
-- 设计要点：
--   1. 以 batch 为溯源与库存核心，库存作为批次属性，避免跨表双写异常
--   2. batch_lineage 以自关联多对多结构表达拆批/合并血缘，支持递归溯源
--   3. batch_event 只追加（Append-only），由触发器在数据库层禁止 UPDATE/DELETE
--   4. CHECK 约束保证数量非负与库存不超过在管实物量
--   5. v2.0 扩展：C 端用户/旧物/预约/人工分配/上门评价/资讯/论坛，
--      并以 batch.work_order_id 唯一外键保证「一工单最多生成一批次」，无循环引用
-- ============================================================================

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ----------------------------------------------------------------------------
-- 一、系统权限域（管理员分级控制）
-- ----------------------------------------------------------------------------
CREATE TABLE sys_role (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  role_code VARCHAR(40) NOT NULL COMMENT '角色编码：ADMIN/POINT_STAFF/COURIER/WAREHOUSE/SORTER/APPROVER/ORG_USER/AUDITOR/USER/CONTENT_OPS',
  role_name VARCHAR(60) NOT NULL,
  description VARCHAR(255) NULL,
  status TINYINT NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_role_code (role_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='角色表';

CREATE TABLE sys_permission (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  perm_code VARCHAR(60) NOT NULL COMMENT '权限编码：MENU:BATCH / BTN:BATCH:SPLIT / API:USER:IMPORT',
  perm_name VARCHAR(60) NOT NULL,
  perm_type VARCHAR(10) NOT NULL COMMENT 'MENU菜单 / BUTTON按钮 / API接口',
  parent_id BIGINT UNSIGNED NULL COMMENT '上级权限，形成分级菜单树',
  path VARCHAR(120) NULL COMMENT '前端路由或接口路径',
  sort_order INT NOT NULL DEFAULT 0,
  status TINYINT NOT NULL DEFAULT 1,
  PRIMARY KEY (id),
  UNIQUE KEY uk_perm_code (perm_code),
  KEY idx_perm_parent (parent_id),
  CONSTRAINT chk_perm_type CHECK (perm_type IN ('MENU', 'BUTTON', 'API')),
  CONSTRAINT fk_perm_parent FOREIGN KEY (parent_id) REFERENCES sys_permission(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='权限资源表（菜单/按钮/接口分级）';

CREATE TABLE sys_role_permission (
  role_id BIGINT UNSIGNED NOT NULL,
  permission_id BIGINT UNSIGNED NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (role_id, permission_id),
  KEY idx_rp_permission (permission_id),
  CONSTRAINT fk_rp_role FOREIGN KEY (role_id) REFERENCES sys_role(id),
  CONSTRAINT fk_rp_permission FOREIGN KEY (permission_id) REFERENCES sys_permission(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='角色-权限多对多授权表';

CREATE TABLE sys_user (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  username VARCHAR(50) NOT NULL,
  password_hash VARCHAR(255) NOT NULL COMMENT 'BCrypt 哈希，禁止明文',
  real_name VARCHAR(50) NOT NULL,
  phone VARCHAR(20) NULL,
  email VARCHAR(100) NULL COMMENT '用户管理与批量导入导出字段',
  org_type VARCHAR(20) NOT NULL COMMENT '数据权限归属类型：ADMIN/POINT/ORG/AUDIT/USER',
  org_id BIGINT UNSIGNED NULL COMMENT '归属回收点ID或受赠机构ID，ADMIN/AUDIT/USER 为 NULL',
  status TINYINT NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  deleted TINYINT NOT NULL DEFAULT 0,
  last_login_at DATETIME NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_username (username),
  KEY idx_user_org (org_type, org_id),
  CONSTRAINT chk_user_org_type CHECK (org_type IN ('ADMIN', 'POINT', 'ORG', 'AUDIT', 'USER'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='系统用户表（含 C 端注册用户）';

CREATE TABLE sys_user_role (
  user_id BIGINT UNSIGNED NOT NULL,
  role_id BIGINT UNSIGNED NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (user_id, role_id),
  KEY idx_user_role_role (role_id),
  CONSTRAINT fk_ur_user FOREIGN KEY (user_id) REFERENCES sys_user(id),
  CONSTRAINT fk_ur_role FOREIGN KEY (role_id) REFERENCES sys_role(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户-角色多对多关联表';

-- ----------------------------------------------------------------------------
-- 二、基础主体与字典域
-- ----------------------------------------------------------------------------
CREATE TABLE collection_point (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  point_code VARCHAR(30) NOT NULL COMMENT '回收点编码，参与批次号生成',
  point_name VARCHAR(100) NOT NULL,
  address VARCHAR(255) NOT NULL,
  contact_person VARCHAR(50) NULL,
  contact_phone VARCHAR(20) NULL,
  status TINYINT NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_point_code (point_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='回收点表';

CREATE TABLE recipient_org (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  org_code VARCHAR(30) NOT NULL,
  org_name VARCHAR(100) NOT NULL,
  org_type VARCHAR(40) NOT NULL COMMENT '福利院/学校/社区/公益组织等',
  province VARCHAR(40) NULL,
  city VARCHAR(40) NULL,
  address VARCHAR(255) NOT NULL,
  contact_person VARCHAR(50) NOT NULL,
  contact_phone VARCHAR(20) NOT NULL,
  status TINYINT NOT NULL DEFAULT 1,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_org_code (org_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='受赠机构表';

CREATE TABLE donor (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  donor_name VARCHAR(50) NOT NULL,
  phone VARCHAR(20) NULL COMMENT '遵循最小必要原则，非必填',
  donor_type TINYINT NOT NULL DEFAULT 1 COMMENT '1个人 2单位',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_donor_phone (phone),
  CONSTRAINT chk_donor_type CHECK (donor_type IN (1, 2))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='实名捐赠人表';

CREATE TABLE cloth_category (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  category_code VARCHAR(30) NOT NULL,
  category_name VARCHAR(50) NOT NULL,
  parent_id BIGINT UNSIGNED NULL COMMENT '支持层级分类',
  sort_order INT NOT NULL DEFAULT 0,
  status TINYINT NOT NULL DEFAULT 1,
  PRIMARY KEY (id),
  UNIQUE KEY uk_category_code (category_code),
  KEY idx_category_parent (parent_id),
  CONSTRAINT fk_category_parent FOREIGN KEY (parent_id) REFERENCES cloth_category(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='衣物分类字典表（层级）';

CREATE TABLE dict_item (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  dict_type VARCHAR(30) NOT NULL COMMENT 'GRADE/STERILIZE_METHOD/SCRAP_REASON/EXCEPTION_REASON/MATERIAL',
  dict_code VARCHAR(30) NOT NULL,
  dict_name VARCHAR(80) NOT NULL,
  sort_order INT NOT NULL DEFAULT 0,
  status TINYINT NOT NULL DEFAULT 1,
  PRIMARY KEY (id),
  UNIQUE KEY uk_dict_type_code (dict_type, dict_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='通用业务字典表';

CREATE TABLE item_tag (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  tag_code VARCHAR(30) NOT NULL,
  tag_name VARCHAR(50) NOT NULL,
  tag_type VARCHAR(20) NOT NULL COMMENT 'CATEGORY品类/MATERIAL材质/GRADE成色/USE用途',
  sort_order INT NOT NULL DEFAULT 0,
  status TINYINT NOT NULL DEFAULT 1,
  PRIMARY KEY (id),
  UNIQUE KEY uk_tag_code (tag_code),
  KEY idx_tag_type (tag_type),
  CONSTRAINT chk_tag_type CHECK (tag_type IN ('CATEGORY', 'MATERIAL', 'GRADE', 'USE'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='旧物标签字典表（手动选择）';

-- ----------------------------------------------------------------------------
-- 三、C 端用户与旧物信息域
-- ----------------------------------------------------------------------------
CREATE TABLE user_profile (
  user_id BIGINT UNSIGNED NOT NULL COMMENT '与 sys_user 一对一扩展',
  avatar_url VARCHAR(255) NULL,
  default_address VARCHAR(255) NULL COMMENT '默认上门地址',
  contact_person VARCHAR(50) NULL,
  contact_phone VARCHAR(20) NULL,
  verified TINYINT NOT NULL DEFAULT 0 COMMENT '1已实名核验 0未核验',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (user_id),
  CONSTRAINT fk_profile_user FOREIGN KEY (user_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='C端用户扩展资料表';

CREATE TABLE user_item (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  user_id BIGINT UNSIGNED NOT NULL,
  category_id BIGINT UNSIGNED NULL COMMENT '衣物分类',
  title VARCHAR(100) NOT NULL COMMENT '旧物名称',
  description VARCHAR(500) NULL COMMENT '详情描述',
  cover_url VARCHAR(255) NULL COMMENT '封面图，多图见 user_item_photo',
  grade_code VARCHAR(16) NULL COMMENT '成色：A/B/C，用户手动选择',
  material VARCHAR(50) NULL COMMENT '材质，如棉/羊毛/化纤',
  estimated_weight_kg DECIMAL(12,2) NULL COMMENT '预估重量（上门实称为准）',
  status VARCHAR(20) NOT NULL DEFAULT 'AVAILABLE'
    COMMENT 'AVAILABLE可预约 / RESERVED已预约 / RECYCLED已回收 / OFFLINE已下架',
  deleted TINYINT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_item_user_status (user_id, status),
  KEY idx_item_category (category_id),
  CONSTRAINT chk_item_status CHECK (status IN ('AVAILABLE', 'RECYCLED', 'RESERVED', 'OFFLINE')),
  CONSTRAINT chk_item_weight CHECK (estimated_weight_kg IS NULL OR estimated_weight_kg >= 0),
  CONSTRAINT fk_item_user FOREIGN KEY (user_id) REFERENCES sys_user(id),
  CONSTRAINT fk_item_category FOREIGN KEY (category_id) REFERENCES cloth_category(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='旧物信息档案表';

CREATE TABLE user_item_photo (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  item_id BIGINT UNSIGNED NOT NULL,
  photo_url VARCHAR(255) NOT NULL,
  sort_order INT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_item_photo_item (item_id),
  CONSTRAINT fk_item_photo_item FOREIGN KEY (item_id) REFERENCES user_item(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='旧物图片明细表（分类多图上传）';

CREATE TABLE user_item_tag (
  item_id BIGINT UNSIGNED NOT NULL,
  tag_id BIGINT UNSIGNED NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (item_id, tag_id),
  KEY idx_item_tag_tag (tag_id),
  CONSTRAINT fk_item_tag_item FOREIGN KEY (item_id) REFERENCES user_item(id),
  CONSTRAINT fk_item_tag_tag FOREIGN KEY (tag_id) REFERENCES item_tag(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='旧物-标签多对多关联表（手选标签）';

-- ----------------------------------------------------------------------------
-- 四、回收预约与工单域（工单主体先于 batch 建立，避免循环外键）
-- ----------------------------------------------------------------------------
CREATE TABLE recovery_appointment (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  appointment_no VARCHAR(40) NOT NULL COMMENT '预约单号：APT-YYYYMMDD-流水',
  user_id BIGINT UNSIGNED NOT NULL,
  appointment_time DATETIME NOT NULL COMMENT '期望上门时间',
  address VARCHAR(255) NOT NULL COMMENT '上门地址',
  contact_person VARCHAR(50) NOT NULL,
  contact_phone VARCHAR(20) NOT NULL,
  remark VARCHAR(500) NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'PENDING'
    COMMENT 'PENDING待生成工单 / CONVERTED已转工单 / CANCELLED已取消',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_appointment_no (appointment_no),
  KEY idx_apt_user_status (user_id, status),
  KEY idx_apt_time (appointment_time),
  CONSTRAINT chk_apt_status CHECK (status IN ('PENDING', 'CONVERTED', 'CANCELLED')),
  CONSTRAINT fk_apt_user FOREIGN KEY (user_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='回收预约单表';

CREATE TABLE recovery_work_order (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  work_order_no VARCHAR(40) NOT NULL COMMENT '工单号：WO-YYYYMMDD-流水',
  appointment_id BIGINT UNSIGNED NOT NULL COMMENT '来源预约单，一对一',
  user_id BIGINT UNSIGNED NOT NULL,
  appointment_time DATETIME NOT NULL,
  address VARCHAR(255) NOT NULL,
  contact_person VARCHAR(50) NOT NULL,
  contact_phone VARCHAR(20) NOT NULL,
  route_order INT NULL COMMENT '人工排定的服务顺序（路线），NULL表示未排',
  courier_user_id BIGINT UNSIGNED NULL COMMENT '当前指派回收员快照；改派历史见 work_order_dispatch',
  status VARCHAR(20) NOT NULL DEFAULT 'PENDING_ASSIGN'
    COMMENT 'PENDING_ASSIGN待分配 / ASSIGNED已指派 / IN_SERVICE上门中 / COMPLETED已完成 / CANCELLED已取消',
  completed_at DATETIME NULL,
  remark VARCHAR(500) NULL,
  deleted TINYINT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_work_order_no (work_order_no),
  UNIQUE KEY uk_wo_appointment (appointment_id) COMMENT '一个预约单最多生成一个工单',
  KEY idx_wo_status_time (status, appointment_time),
  KEY idx_wo_courier (courier_user_id),
  KEY idx_wo_user (user_id),
  CONSTRAINT chk_wo_status CHECK (status IN ('PENDING_ASSIGN', 'ASSIGNED', 'IN_SERVICE', 'COMPLETED', 'CANCELLED')),
  CONSTRAINT fk_wo_appointment FOREIGN KEY (appointment_id) REFERENCES recovery_appointment(id),
  CONSTRAINT fk_wo_user FOREIGN KEY (user_id) REFERENCES sys_user(id),
  CONSTRAINT fk_wo_courier FOREIGN KEY (courier_user_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='回收工单表（预约自动生成，人工分配回收员）';

CREATE TABLE work_order_item (
  work_order_id BIGINT UNSIGNED NOT NULL,
  item_id BIGINT UNSIGNED NOT NULL,
  PRIMARY KEY (work_order_id, item_id),
  KEY idx_woi_item (item_id),
  CONSTRAINT fk_woi_order FOREIGN KEY (work_order_id) REFERENCES recovery_work_order(id),
  CONSTRAINT fk_woi_item FOREIGN KEY (item_id) REFERENCES user_item(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='工单-旧物明细表（多对多分解）';

-- ----------------------------------------------------------------------------
-- 五、批次核心域（系统核心，保留并衔接上门工单）
-- ----------------------------------------------------------------------------
CREATE TABLE batch (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  batch_no VARCHAR(40) NOT NULL COMMENT '批次号：RK/SORT/MRG-YYYYMMDD-代码-流水，全局唯一不可变',
  batch_type TINYINT NOT NULL COMMENT '1回收批次 2分拣子批 3合并批',
  origin_type TINYINT NOT NULL COMMENT '1回收箱清运 2现场实名捐赠 3上门回收工单',
  point_id BIGINT UNSIGNED NULL COMMENT '来源回收点，现场捐赠或上门回收可为空',
  donor_id BIGINT UNSIGNED NULL COMMENT '实名捐赠人，回收箱清运为空',
  work_order_id BIGINT UNSIGNED NULL COMMENT '来源上门回收工单，唯一约束保证一工单只建一批',
  category_id BIGINT UNSIGNED NULL COMMENT '分拣后确定品类，未分拣可为空',
  grade_code VARCHAR(16) NULL COMMENT '成色等级：A/B 可捐赠，C 不可捐赠',
  weight_kg DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '当前在管实物重量',
  quantity INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '当前在管实物件数',
  available_weight_kg DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '可分配库存重量',
  available_quantity INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '可分配库存件数',
  locked_weight_kg DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '审批已锁定重量',
  locked_quantity INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '审批已锁定件数',
  origin_weight_kg DECIMAL(12,2) NOT NULL COMMENT '初始登记重量历史快照',
  origin_quantity INT UNSIGNED NOT NULL COMMENT '初始登记件数历史快照',
  status VARCHAR(20) NOT NULL DEFAULT 'CREATED'
    COMMENT 'CREATED/IN_TRANSIT/ARRIVED/SORTED/STERILIZED/IN_STOCK/ALLOCATED/DONATED/SCRAPPED/EXCEPTION/CLOSED/CANCELLED',
  warehouse_location VARCHAR(50) NULL COMMENT '库位',
  operator_id BIGINT UNSIGNED NULL COMMENT '最近操作人',
  remark VARCHAR(500) NULL,
  deleted TINYINT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_batch_no (batch_no),
  UNIQUE KEY uk_batch_work_order (work_order_id) COMMENT '数据库层防重复建批，NULL 不参与唯一性',
  KEY idx_batch_status_created (status, created_at),
  KEY idx_batch_point (point_id),
  KEY idx_batch_donor (donor_id),
  KEY idx_batch_category_grade (category_id, grade_code),
  CONSTRAINT chk_batch_type CHECK (batch_type IN (1, 2, 3)),
  CONSTRAINT chk_batch_origin CHECK (origin_type IN (1, 2, 3)),
  CONSTRAINT chk_batch_weight_nonneg CHECK (weight_kg >= 0 AND available_weight_kg >= 0 AND locked_weight_kg >= 0),
  CONSTRAINT chk_batch_qty_nonneg CHECK (quantity >= 0 AND available_quantity >= 0 AND locked_quantity >= 0),
  CONSTRAINT chk_batch_weight_le CHECK (available_weight_kg + locked_weight_kg <= weight_kg + 0.01),
  CONSTRAINT chk_batch_qty_le CHECK (available_quantity + locked_quantity <= quantity),
  CONSTRAINT fk_batch_point FOREIGN KEY (point_id) REFERENCES collection_point(id),
  CONSTRAINT fk_batch_donor FOREIGN KEY (donor_id) REFERENCES donor(id),
  CONSTRAINT fk_batch_work_order FOREIGN KEY (work_order_id) REFERENCES recovery_work_order(id),
  CONSTRAINT fk_batch_category FOREIGN KEY (category_id) REFERENCES cloth_category(id),
  CONSTRAINT fk_batch_operator FOREIGN KEY (operator_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='批次主档：溯源与库存核心表';

CREATE TABLE batch_lineage (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  parent_batch_id BIGINT UNSIGNED NOT NULL COMMENT '上游批次',
  child_batch_id BIGINT UNSIGNED NOT NULL COMMENT '下游批次',
  relation_type TINYINT NOT NULL COMMENT '1拆分 2合并',
  allocated_weight_kg DECIMAL(12,2) NOT NULL COMMENT '本次流转分配到下游的重量',
  allocated_quantity INT UNSIGNED NOT NULL COMMENT '本次流转分配到下游的件数',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_lineage_pair (parent_batch_id, child_batch_id),
  KEY idx_lineage_child (child_batch_id),
  CONSTRAINT chk_lineage_diff CHECK (parent_batch_id <> child_batch_id),
  CONSTRAINT chk_lineage_type CHECK (relation_type IN (1, 2)),
  CONSTRAINT fk_lineage_parent FOREIGN KEY (parent_batch_id) REFERENCES batch(id),
  CONSTRAINT fk_lineage_child FOREIGN KEY (child_batch_id) REFERENCES batch(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='批次父子血缘关系表（拆分/合并）';

CREATE TABLE batch_event (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  batch_id BIGINT UNSIGNED NOT NULL,
  batch_no VARCHAR(40) NOT NULL,
  event_type VARCHAR(30) NOT NULL
    COMMENT 'CREATE/TRANSIT/ARRIVE/SORT/STERILIZE/STOCK_IN/ALLOCATE/ALLOCATE_RELEASE/OUTBOUND/SIGN/SCRAP/EXCEPTION',
  from_status VARCHAR(20) NULL,
  to_status VARCHAR(20) NOT NULL,
  action_desc VARCHAR(300) NOT NULL,
  weight_delta DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '重量变化量，可为负',
  quantity_delta INT NOT NULL DEFAULT 0 COMMENT '件数变化量，可为负',
  operator_id BIGINT UNSIGNED NULL,
  related_order_no VARCHAR(40) NULL COMMENT '关联业务单号（工单/申请单/出库单/感谢信）',
  voucher_url VARCHAR(255) NULL COMMENT '凭证图片地址',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_event_batch_time (batch_id, created_at),
  KEY idx_event_type_time (event_type, created_at),
  KEY idx_event_operator (operator_id),
  CONSTRAINT fk_event_batch FOREIGN KEY (batch_id) REFERENCES batch(id),
  CONSTRAINT fk_event_operator FOREIGN KEY (operator_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='批次事件日志表（只追加，禁止修改与删除）';

-- 数据库层强制日志不可篡改
DELIMITER $$
CREATE TRIGGER trg_batch_event_no_update BEFORE UPDATE ON batch_event FOR EACH ROW
BEGIN
  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'batch_event is append-only: UPDATE forbidden';
END$$

CREATE TRIGGER trg_batch_event_no_delete BEFORE DELETE ON batch_event FOR EACH ROW
BEGIN
  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'batch_event is append-only: DELETE forbidden';
END$$

CREATE TRIGGER trg_batch_lineage_no_update BEFORE UPDATE ON batch_lineage FOR EACH ROW
BEGIN
  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'batch_lineage is immutable: UPDATE forbidden';
END$$

CREATE TRIGGER trg_batch_lineage_no_delete BEFORE DELETE ON batch_lineage FOR EACH ROW
BEGIN
  SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'batch_lineage is immutable: DELETE forbidden';
END$$
DELIMITER ;

-- ----------------------------------------------------------------------------
-- 六、上门回收与评价域
-- ----------------------------------------------------------------------------
CREATE TABLE work_order_dispatch (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  work_order_id BIGINT UNSIGNED NOT NULL,
  courier_user_id BIGINT UNSIGNED NOT NULL COMMENT '指派回收员',
  route_order INT NOT NULL COMMENT '人工排定的服务顺序',
  assigned_by BIGINT UNSIGNED NULL COMMENT '派单管理员',
  status VARCHAR(20) NOT NULL DEFAULT 'ASSIGNED' COMMENT 'ASSIGNED/REASSIGNED/COMPLETED/CANCELLED',
  assigned_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  remark VARCHAR(300) NULL,
  PRIMARY KEY (id),
  KEY idx_dispatch_order (work_order_id, assigned_at),
  KEY idx_dispatch_courier (courier_user_id),
  CONSTRAINT chk_dispatch_status CHECK (status IN ('ASSIGNED', 'REASSIGNED', 'COMPLETED', 'CANCELLED')),
  CONSTRAINT fk_dispatch_order FOREIGN KEY (work_order_id) REFERENCES recovery_work_order(id),
  CONSTRAINT fk_dispatch_courier FOREIGN KEY (courier_user_id) REFERENCES sys_user(id),
  CONSTRAINT fk_dispatch_admin FOREIGN KEY (assigned_by) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='人工派单与改派历史表';

CREATE TABLE doorstep_service (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  work_order_id BIGINT UNSIGNED NOT NULL,
  courier_user_id BIGINT UNSIGNED NOT NULL,
  actual_weight_kg DECIMAL(12,2) NOT NULL COMMENT '上门实收重量',
  actual_quantity INT UNSIGNED NOT NULL COMMENT '上门实收件数',
  photo_url VARCHAR(255) NULL COMMENT '现场凭证图片地址',
  remark VARCHAR(500) NULL,
  completed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_service_order (work_order_id) COMMENT '一个工单只允许一次上门完成记录',
  KEY idx_service_courier (courier_user_id),
  CONSTRAINT chk_service_weight CHECK (actual_weight_kg > 0),
  CONSTRAINT chk_service_qty CHECK (actual_quantity > 0),
  CONSTRAINT fk_service_order FOREIGN KEY (work_order_id) REFERENCES recovery_work_order(id),
  CONSTRAINT fk_service_courier FOREIGN KEY (courier_user_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='上门回收实收记录表';

CREATE TABLE service_review (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  work_order_id BIGINT UNSIGNED NOT NULL,
  courier_user_id BIGINT UNSIGNED NOT NULL,
  user_id BIGINT UNSIGNED NOT NULL,
  rating TINYINT NOT NULL COMMENT '1~5星评分',
  comment VARCHAR(500) NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_review_order (work_order_id) COMMENT '一个工单最多评价一次',
  KEY idx_review_courier (courier_user_id),
  CONSTRAINT chk_review_rating CHECK (rating BETWEEN 1 AND 5),
  CONSTRAINT fk_review_order FOREIGN KEY (work_order_id) REFERENCES recovery_work_order(id),
  CONSTRAINT fk_review_courier FOREIGN KEY (courier_user_id) REFERENCES sys_user(id),
  CONSTRAINT fk_review_user FOREIGN KEY (user_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='上门服务评价表';

-- ----------------------------------------------------------------------------
-- 七、作业过程域
-- ----------------------------------------------------------------------------
CREATE TABLE recovery_detail (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  batch_id BIGINT UNSIGNED NOT NULL,
  category_id BIGINT UNSIGNED NOT NULL,
  weight_kg DECIMAL(12,2) NOT NULL,
  quantity INT UNSIGNED NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_recovery_batch_cat (batch_id, category_id),
  CONSTRAINT chk_recovery_weight CHECK (weight_kg >= 0),
  CONSTRAINT fk_recovery_batch FOREIGN KEY (batch_id) REFERENCES batch(id),
  CONSTRAINT fk_recovery_category FOREIGN KEY (category_id) REFERENCES cloth_category(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='回收批次品类构成明细表';

CREATE TABLE sorting_record (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  parent_batch_id BIGINT UNSIGNED NOT NULL COMMENT '被分拣的父批次',
  operator_id BIGINT UNSIGNED NULL,
  sorted_weight_kg DECIMAL(12,2) NOT NULL COMMENT '产出子批次总重量',
  sorted_quantity INT UNSIGNED NOT NULL,
  scrap_weight_kg DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '分拣剔除损耗重量',
  scrap_quantity INT UNSIGNED NOT NULL DEFAULT 0 COMMENT '分拣剔除损耗件数',
  loss_reason VARCHAR(200) NULL COMMENT '存在损耗时必填',
  sorted_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  remark VARCHAR(500) NULL,
  PRIMARY KEY (id),
  KEY idx_sorting_parent (parent_batch_id),
  CONSTRAINT fk_sorting_parent FOREIGN KEY (parent_batch_id) REFERENCES batch(id),
  CONSTRAINT fk_sorting_operator FOREIGN KEY (operator_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='分拣作业单表';

CREATE TABLE sterilization_record (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  batch_id BIGINT UNSIGNED NOT NULL,
  method_code VARCHAR(30) NOT NULL COMMENT '对应 dict_item(STERILIZE_METHOD)',
  operator_id BIGINT UNSIGNED NULL,
  sterilized_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  valid_until DATETIME NULL,
  result TINYINT NOT NULL DEFAULT 1 COMMENT '1合格 0不合格',
  remark VARCHAR(500) NULL,
  PRIMARY KEY (id),
  KEY idx_sterilize_batch (batch_id),
  CONSTRAINT fk_sterilize_batch FOREIGN KEY (batch_id) REFERENCES batch(id),
  CONSTRAINT fk_sterilize_operator FOREIGN KEY (operator_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='清洗消杀记录表';

CREATE TABLE scrap_record (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  batch_id BIGINT UNSIGNED NOT NULL,
  reason_code VARCHAR(30) NOT NULL COMMENT '对应 dict_item(SCRAP_REASON)',
  disposal_method VARCHAR(50) NOT NULL COMMENT '填埋/焚烧/再生资源化',
  weight_kg DECIMAL(12,2) NOT NULL,
  quantity INT UNSIGNED NOT NULL,
  operator_id BIGINT UNSIGNED NULL,
  disposed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  remark VARCHAR(500) NULL,
  PRIMARY KEY (id),
  KEY idx_scrap_batch (batch_id),
  CONSTRAINT fk_scrap_batch FOREIGN KEY (batch_id) REFERENCES batch(id),
  CONSTRAINT fk_scrap_operator FOREIGN KEY (operator_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='报废与资源化处理记录表';

-- ----------------------------------------------------------------------------
-- 八、捐赠业务域
-- ----------------------------------------------------------------------------
CREATE TABLE donation_request (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  request_no VARCHAR(40) NOT NULL COMMENT '申请单号：REQ-YYYYMMDD-流水',
  org_id BIGINT UNSIGNED NOT NULL,
  applicant_user_id BIGINT UNSIGNED NULL,
  category_id BIGINT UNSIGNED NULL COMMENT '期望品类，NULL 表示不限',
  required_weight_kg DECIMAL(12,2) NOT NULL,
  required_quantity INT UNSIGNED NOT NULL,
  purpose VARCHAR(300) NOT NULL COMMENT '用途说明',
  expected_date DATE NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'PENDING'
    COMMENT 'PENDING/APPROVED/REJECTED/ALLOCATED/CANCELLED',
  review_user_id BIGINT UNSIGNED NULL,
  review_comment VARCHAR(500) NULL,
  reviewed_at DATETIME NULL,
  deleted TINYINT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_request_no (request_no),
  KEY idx_request_org_status (org_id, status),
  KEY idx_request_status_created (status, created_at),
  CONSTRAINT fk_request_org FOREIGN KEY (org_id) REFERENCES recipient_org(id),
  CONSTRAINT fk_request_applicant FOREIGN KEY (applicant_user_id) REFERENCES sys_user(id),
  CONSTRAINT fk_request_reviewer FOREIGN KEY (review_user_id) REFERENCES sys_user(id),
  CONSTRAINT fk_request_category FOREIGN KEY (category_id) REFERENCES cloth_category(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='受赠机构捐赠申请表';

CREATE TABLE donation_outbound (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  outbound_no VARCHAR(40) NOT NULL COMMENT '出库单号：OUT-YYYYMMDD-流水',
  request_id BIGINT UNSIGNED NULL COMMENT '来源申请单，管理员直接配发时为空',
  org_id BIGINT UNSIGNED NOT NULL,
  operator_id BIGINT UNSIGNED NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'SHIPPED' COMMENT 'SHIPPED/SIGNED/DIFF',
  shipped_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  remark VARCHAR(500) NULL,
  deleted TINYINT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_outbound_no (outbound_no),
  KEY idx_outbound_org (org_id),
  KEY idx_outbound_request (request_id),
  CONSTRAINT fk_outbound_request FOREIGN KEY (request_id) REFERENCES donation_request(id),
  CONSTRAINT fk_outbound_org FOREIGN KEY (org_id) REFERENCES recipient_org(id),
  CONSTRAINT fk_outbound_operator FOREIGN KEY (operator_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='捐赠出库单表';

CREATE TABLE outbound_detail (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  outbound_id BIGINT UNSIGNED NOT NULL,
  batch_id BIGINT UNSIGNED NOT NULL,
  weight_kg DECIMAL(12,2) NOT NULL,
  quantity INT UNSIGNED NOT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_outbound_batch (outbound_id, batch_id),
  KEY idx_detail_batch (batch_id),
  CONSTRAINT fk_detail_outbound FOREIGN KEY (outbound_id) REFERENCES donation_outbound(id),
  CONSTRAINT fk_detail_batch FOREIGN KEY (batch_id) REFERENCES batch(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='出库单-批次明细表（出库单与批次多对多分解）';

CREATE TABLE receipt (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  outbound_id BIGINT UNSIGNED NOT NULL,
  receiver_user_id BIGINT UNSIGNED NULL,
  signed_weight_kg DECIMAL(12,2) NOT NULL,
  signed_quantity INT UNSIGNED NOT NULL,
  diff_reason VARCHAR(300) NULL COMMENT '实收与出库不一致时必填',
  voucher_url VARCHAR(255) NULL,
  signed_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  remark VARCHAR(500) NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_receipt_outbound (outbound_id),
  CONSTRAINT fk_receipt_outbound FOREIGN KEY (outbound_id) REFERENCES donation_outbound(id),
  CONSTRAINT fk_receipt_receiver FOREIGN KEY (receiver_user_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='受赠机构签收单表';

CREATE TABLE thank_letter (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  letter_no VARCHAR(40) NOT NULL COMMENT '感谢信编号，供捐赠人凭编号核对',
  batch_id BIGINT UNSIGNED NOT NULL,
  donor_id BIGINT UNSIGNED NOT NULL,
  donor_name_snapshot VARCHAR(50) NOT NULL COMMENT '捐赠人姓名历史快照，不随档案修改变化',
  issued_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  content VARCHAR(500) NULL,
  status TINYINT NOT NULL DEFAULT 1 COMMENT '1已生成 2已作废',
  PRIMARY KEY (id),
  UNIQUE KEY uk_letter_no (letter_no),
  UNIQUE KEY uk_letter_batch (batch_id),
  KEY idx_letter_donor (donor_id),
  CONSTRAINT fk_letter_batch FOREIGN KEY (batch_id) REFERENCES batch(id),
  CONSTRAINT fk_letter_donor FOREIGN KEY (donor_id) REFERENCES donor(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='实名捐赠感谢信表';

-- ----------------------------------------------------------------------------
-- 九、资讯与论坛社区域
-- ----------------------------------------------------------------------------
CREATE TABLE news_category (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  category_code VARCHAR(30) NOT NULL,
  category_name VARCHAR(50) NOT NULL,
  sort_order INT NOT NULL DEFAULT 0,
  status TINYINT NOT NULL DEFAULT 1,
  PRIMARY KEY (id),
  UNIQUE KEY uk_news_cat_code (category_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='资讯分类表';

CREATE TABLE news_article (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  title VARCHAR(150) NOT NULL,
  category_id BIGINT UNSIGNED NOT NULL,
  cover_url VARCHAR(255) NULL,
  summary VARCHAR(300) NULL,
  content TEXT NOT NULL,
  author_user_id BIGINT UNSIGNED NULL,
  status VARCHAR(20) NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT草稿 / PUBLISHED已发布 / OFFLINE已下架',
  published_at DATETIME NULL,
  deleted TINYINT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_news_cat_status (category_id, status, published_at),
  CONSTRAINT chk_news_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'OFFLINE')),
  CONSTRAINT fk_news_category FOREIGN KEY (category_id) REFERENCES news_category(id),
  CONSTRAINT fk_news_author FOREIGN KEY (author_user_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='环保资讯文章表';

CREATE TABLE forum_post (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  title VARCHAR(150) NOT NULL,
  content TEXT NOT NULL,
  cover_url VARCHAR(255) NULL,
  user_id BIGINT UNSIGNED NOT NULL,
  topic VARCHAR(50) NULL COMMENT '话题：旧物改造/手工教程/经验分享',
  status VARCHAR(20) NOT NULL DEFAULT 'PUBLISHED' COMMENT 'PENDING待审 / PUBLISHED已发布 / OFFLINE已下架',
  top_flag TINYINT NOT NULL DEFAULT 0 COMMENT '1置顶',
  deleted TINYINT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_post_status_time (status, created_at),
  KEY idx_post_user (user_id),
  CONSTRAINT chk_post_status CHECK (status IN ('PENDING', 'PUBLISHED', 'OFFLINE')),
  CONSTRAINT fk_post_user FOREIGN KEY (user_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='论坛帖子表（旧物改造交流）';

CREATE TABLE forum_comment (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  post_id BIGINT UNSIGNED NOT NULL,
  user_id BIGINT UNSIGNED NOT NULL,
  parent_id BIGINT UNSIGNED NULL COMMENT '支持楼中楼回复',
  content VARCHAR(500) NOT NULL,
  status TINYINT NOT NULL DEFAULT 1 COMMENT '1正常 0屏蔽',
  deleted TINYINT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_comment_post (post_id, created_at),
  KEY idx_comment_user (user_id),
  CONSTRAINT fk_comment_post FOREIGN KEY (post_id) REFERENCES forum_post(id),
  CONSTRAINT fk_comment_user FOREIGN KEY (user_id) REFERENCES sys_user(id),
  CONSTRAINT fk_comment_parent FOREIGN KEY (parent_id) REFERENCES forum_comment(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='论坛评论表';

CREATE TABLE forum_post_like (
  post_id BIGINT UNSIGNED NOT NULL,
  user_id BIGINT UNSIGNED NOT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (post_id, user_id),
  KEY idx_like_user (user_id),
  CONSTRAINT fk_like_post FOREIGN KEY (post_id) REFERENCES forum_post(id),
  CONSTRAINT fk_like_user FOREIGN KEY (user_id) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='帖子点赞多对多分解表';

-- ----------------------------------------------------------------------------
-- 十、查询视图（逻辑汇总，避免业务表冗余字段）
-- ----------------------------------------------------------------------------
CREATE VIEW v_batch_available_stock AS
SELECT b.id AS batch_id, b.batch_no, b.category_id, c.category_name, b.grade_code,
       b.available_weight_kg, b.available_quantity, b.locked_weight_kg, b.locked_quantity,
       b.warehouse_location, b.point_id, cp.point_name, b.created_at
FROM batch b
LEFT JOIN cloth_category c ON b.category_id = c.id
LEFT JOIN collection_point cp ON b.point_id = cp.id
WHERE b.deleted = 0 AND b.status = 'IN_STOCK'
  AND (b.available_weight_kg > 0 OR b.available_quantity > 0);

CREATE VIEW v_outbound_summary AS
SELECT o.id AS outbound_id, o.outbound_no, o.org_id, ro.org_name, o.status, o.shipped_at,
       COUNT(d.id) AS batch_count,
       SUM(d.weight_kg) AS total_weight_kg,
       SUM(d.quantity) AS total_quantity
FROM donation_outbound o
JOIN recipient_org ro ON o.org_id = ro.id
LEFT JOIN outbound_detail d ON o.id = d.outbound_id
WHERE o.deleted = 0
GROUP BY o.id, o.outbound_no, o.org_id, ro.org_name, o.status, o.shipped_at;

CREATE VIEW v_work_order_summary AS
SELECT wo.id, wo.work_order_no, wo.status, wo.appointment_time, wo.address, wo.route_order,
       u.real_name AS customer_name, c.real_name AS courier_name,
       b.id AS batch_id, b.batch_no, d.actual_weight_kg, d.actual_quantity, r.rating,
       wo.created_at
FROM recovery_work_order wo
JOIN sys_user u ON wo.user_id = u.id
LEFT JOIN sys_user c ON wo.courier_user_id = c.id
LEFT JOIN batch b ON b.work_order_id = wo.id
LEFT JOIN doorstep_service d ON d.work_order_id = wo.id
LEFT JOIN service_review r ON r.work_order_id = wo.id
WHERE wo.deleted = 0;

CREATE VIEW v_forum_post_summary AS
SELECT p.id, p.title, p.topic, p.status, p.top_flag, u.real_name AS author_name,
       (SELECT COUNT(*) FROM forum_comment c WHERE c.post_id = p.id AND c.deleted = 0) AS comment_count,
       (SELECT COUNT(*) FROM forum_post_like l WHERE l.post_id = p.id) AS like_count,
       p.created_at
FROM forum_post p
JOIN sys_user u ON p.user_id = u.id
WHERE p.deleted = 0;

SET FOREIGN_KEY_CHECKS = 1;
