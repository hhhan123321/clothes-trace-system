-- ============================================================================
-- 基础主数据脚本（在 schema.sql 之后执行）
-- 系统角色与用户由后端 DataInitializer 以 BCrypt 加密初始化，避免明文密码入库
-- ============================================================================
SET NAMES utf8mb4;

INSERT INTO collection_point (point_code, point_name, address, contact_person, contact_phone) VALUES
('C01', '阳光社区回收点', '高新区阳光路 12 号', '张阿姨', '13800000001'),
('C02', '绿苑小区回收点', '高新区绿苑街 8 号', '李师傅', '13800000002'),
('C03', '大学城回收点', '学府路 66 号', '王老师', '13800000003');

INSERT INTO recipient_org (org_code, org_name, org_type, province, city, address, contact_person, contact_phone) VALUES
('ORG01', '市儿童福利院', '福利院', '示例省', '示例市', '福利路 1 号', '赵主任', '13900000001'),
('ORG02', '山区希望小学', '学校', '示例省', '示例市', '山前镇中心路 5 号', '陈老师', '13900000002'),
('ORG03', '社区帮扶站', '公益组织', '示例省', '示例市', '互助巷 20 号', '刘社工', '13900000003');

INSERT INTO cloth_category (category_code, category_name, parent_id, sort_order) VALUES
('TOPS', '上衣', NULL, 1),
('PANTS', '裤装', NULL, 2),
('COATS', '外套', NULL, 3),
('KIDS', '童装', NULL, 4),
('HOME', '家纺', NULL, 5),
('OTHER', '其他', NULL, 6);

INSERT INTO dict_item (dict_type, dict_code, dict_name, sort_order) VALUES
('GRADE', 'A', 'A级-良好可捐赠', 1),
('GRADE', 'B', 'B级-一般可捐赠', 2),
('GRADE', 'C', 'C级-不可捐赠', 3),
('STERILIZE_METHOD', 'STEAM', '高温蒸汽消毒', 1),
('STERILIZE_METHOD', 'OZONE', '臭氧消杀', 2),
('STERILIZE_METHOD', 'UV', '紫外线消杀', 3),
('SCRAP_REASON', 'DAMAGED', '破损无法修复', 1),
('SCRAP_REASON', 'STAINED', '严重污渍', 2),
('SCRAP_REASON', 'MILDEW', '霉变', 3),
('EXCEPTION_REASON', 'WEIGHT_DIFF', '入库复称差异超阈值', 1),
('EXCEPTION_REASON', 'DAMAGE_IN_TRANSIT', '运输途中受损', 2),
('EXCEPTION_REASON', 'SIGN_DIFF', '签收数量差异', 3);

INSERT INTO item_tag (tag_code, tag_name, tag_type, sort_order) VALUES
('CAT_TOPS', '上衣', 'CATEGORY', 1),
('CAT_PANTS', '裤装', 'CATEGORY', 2),
('CAT_COATS', '外套', 'CATEGORY', 3),
('CAT_KIDS', '童装', 'CATEGORY', 4),
('MAT_COTTON', '纯棉', 'MATERIAL', 5),
('MAT_WOOL', '羊毛', 'MATERIAL', 6),
('MAT_DENIM', '牛仔', 'MATERIAL', 7),
('GRADE_A', '成色良好', 'GRADE', 8),
('GRADE_B', '轻微磨损', 'GRADE', 9),
('USE_WINTER', '冬季保暖', 'USE', 10),
('USE_REMAKE', '适合改造', 'USE', 11);

INSERT INTO news_category (category_code, category_name, sort_order) VALUES
('POLICY', '环保政策', 1),
('TIPS', '回收小贴士', 2),
('STORY', '公益故事', 3);
