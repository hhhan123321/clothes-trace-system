-- ============================================================================
-- 基于批次追踪的旧衣物回收捐赠管理系统 —— 数据库物理设计脚本
-- 阶段二产出 | MySQL 8.0.16+ | InnoDB | utf8mb4
-- 设计要点：
--   1. 以 batch 为溯源与库存核心，库存作为批次属性，避免跨表双写异常
--   2. batch_lineage 以自关联多对多结构表达拆批/合并血缘，支持递归溯源
--   3. batch_event 只追加（Append-only），由触发器在数据库层禁止 UPDATE/DELETE
--   4. CHECK 约束保证数量非负与库存不超过在管实物量
-- ============================================================================

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ----------------------------------------------------------------------------
-- 一、系统权限域
-- ----------------------------------------------------------------------------
CREATE TABLE sys_role (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  role_code VARCHAR(40) NOT NULL COMMENT '角色编码：ADMIN/POINT_STAFF/COURIER/WAREHOUSE/SORTER/APPROVER/ORG_USER/AUDITOR',
  role_name VARCHAR(60) NOT NULL,
  description VARCHAR(255) NULL,
  status TINYINT NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_role_code (role_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='角色表';

CREATE TABLE sys_user (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  username VARCHAR(50) NOT NULL,
  password_hash VARCHAR(255) NOT NULL COMMENT 'BCrypt 哈希，禁止明文',
  real_name VARCHAR(50) NOT NULL,
  phone VARCHAR(20) NULL,
  org_type VARCHAR(20) NOT NULL COMMENT '数据权限归属类型：ADMIN/POINT/ORG/AUDIT',
  org_id BIGINT UNSIGNED NULL COMMENT '归属回收点ID或受赠机构ID，ADMIN/AUDIT 为 NULL',
  status TINYINT NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  deleted TINYINT NOT NULL DEFAULT 0,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_username (username),
  KEY idx_user_org (org_type, org_id),
  CONSTRAINT chk_user_org_type CHECK (org_type IN ('ADMIN', 'POINT', 'ORG', 'AUDIT'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='系统用户表';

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
  dict_type VARCHAR(30) NOT NULL COMMENT 'GRADE/STERILIZE_METHOD/SCRAP_REASON/EXCEPTION_REASON',
  dict_code VARCHAR(30) NOT NULL,
  dict_name VARCHAR(80) NOT NULL,
  sort_order INT NOT NULL DEFAULT 0,
  status TINYINT NOT NULL DEFAULT 1,
  PRIMARY KEY (id),
  UNIQUE KEY uk_dict_type_code (dict_type, dict_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='通用业务字典表';

-- ----------------------------------------------------------------------------
-- 三、批次核心域（系统核心）
-- ----------------------------------------------------------------------------
CREATE TABLE batch (
  id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  batch_no VARCHAR(40) NOT NULL COMMENT '批次号：RK/SORT/MRG-YYYYMMDD-代码-流水，全局唯一不可变',
  batch_type TINYINT NOT NULL COMMENT '1回收批次 2分拣子批 3合并批',
  origin_type TINYINT NOT NULL COMMENT '1回收箱清运 2现场实名捐赠',
  point_id BIGINT UNSIGNED NULL COMMENT '来源回收点，现场捐赠可为空',
  donor_id BIGINT UNSIGNED NULL COMMENT '实名捐赠人，回收箱清运为空',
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
  KEY idx_batch_status_created (status, created_at),
  KEY idx_batch_point (point_id),
  KEY idx_batch_donor (donor_id),
  KEY idx_batch_category_grade (category_id, grade_code),
  CONSTRAINT chk_batch_type CHECK (batch_type IN (1, 2, 3)),
  CONSTRAINT chk_batch_origin CHECK (origin_type IN (1, 2)),
  CONSTRAINT chk_batch_weight_nonneg CHECK (weight_kg >= 0 AND available_weight_kg >= 0 AND locked_weight_kg >= 0),
  CONSTRAINT chk_batch_qty_nonneg CHECK (quantity >= 0 AND available_quantity >= 0 AND locked_quantity >= 0),
  CONSTRAINT chk_batch_weight_le CHECK (available_weight_kg + locked_weight_kg <= weight_kg + 0.01),
  CONSTRAINT chk_batch_qty_le CHECK (available_quantity + locked_quantity <= quantity),
  CONSTRAINT fk_batch_point FOREIGN KEY (point_id) REFERENCES collection_point(id),
  CONSTRAINT fk_batch_donor FOREIGN KEY (donor_id) REFERENCES donor(id),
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
  related_order_no VARCHAR(40) NULL COMMENT '关联业务单号（申请单/出库单/感谢信）',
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
-- 四、作业过程域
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
-- 五、捐赠业务域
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
-- 六、查询视图（逻辑汇总，避免业务表冗余字段）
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

SET FOREIGN_KEY_CHECKS = 1;
