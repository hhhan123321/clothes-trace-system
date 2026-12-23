# 基于批次追踪的旧衣物回收捐赠管理系统（v2.0）

数据库系统课程设计项目。系统以**批次（Batch）**为溯源与库存核心，前台覆盖用户注册、旧物上传、在线预约、人工分配、上门回收与服务评价、资讯与论坛社区；后台保留清运、分拣拆批、消杀、捐赠审批、出库签收与全链路血缘溯源。**预约工单完成后在同一事务内自动生成回收批次**，把 C 端服务与批次追踪主线无缝衔接。

## 一、工程化阶段与产出

| 阶段 | 输入 | 产出 | 对应 Git 提交 |
| --- | --- | --- | --- |
| 阶段一 需求分析 | 课程要求、选题 | `docs/01-需求分析.md`（v1.1 → v2.0 需求基线） | `6c3bd96`、`6f829a8`、`3285fc6` |
| 阶段二 方案设计 | 需求基线 | `docs/02-数据库设计.md`、`sql/schema.sql`（20 表 → 38 表） | `e73fdbc`、`6cf23f6` |
| 阶段三 编码实现 | 数据库设计 | `backend/`、`frontend/`、`sql/sample_data.sql` | `3c44d40` 及 v2.0 扩展提交 |
| 阶段四 验证与答辩 | 全部成果 | 实库验证记录、答辩问答与演示脚本 | `a2892ef`、`f004f7a` 及 v2.0 扩展提交 |

## 二、核心功能（8 大模块 + 批次追踪主线）

| 模块 | 实现要点 | 主要数据表 |
| --- | --- | --- |
| 1 管理员与权限分级 | 角色-权限-菜单/按钮/接口三级授权、数据权限隔离 | `sys_role`、`sys_permission`、`sys_role_permission` |
| 2 用户管理 | 自助注册/登录/资料修改、启停、CSV 批量导入导出（兼容 Excel） | `sys_user`、`user_profile` |
| 3 旧物信息管理 | 分类上传图片与详情、手动勾选标签、档案查询与下架 | `user_item`、`user_item_photo`、`item_tag`、`user_item_tag` |
| 4 回收预约管理 | 勾选旧物、填写时间地点，自动生成预约单与工单 | `recovery_appointment`、`recovery_work_order`、`work_order_item` |
| 5 回收分配管理 | 人工指派回收员、排定服务顺序（路线）、改派留痕 | `work_order_dispatch`、`recovery_work_order` |
| 6 上门回收管理 | 实收登记、事务内自动生成回收批次、用户 1~5 星评价 | `doorstep_service`、`service_review`、`batch`、`batch_event` |
| 7 资讯信息管理 | 环保政策/回收小贴士分类发布、上下架 | `news_category`、`news_article` |
| 8 论坛管理 | 旧物改造社区发帖、评论、点赞、置顶与下架 | `forum_post`、`forum_comment`、`forum_post_like` |
| 批次追踪主线 | 清运入库、守恒拆批/合并、消杀、捐赠审批出库签收、递归 CTE 双向溯源 | `batch`、`batch_lineage`、`batch_event` 等 |

> 按需求确认，「智能标签 / 智能分配 / 路线优化 / 实时定位」在课设中简化为**人工选择 + 规则化状态流转**，表结构预留扩展字段，避免不可解释的黑盒算法。

## 三、技术栈

- 后端：Java 21、Spring Boot 3.3.5、MyBatis-Plus 3.5.9、Spring Security + JWT、MySQL 8.0
- 前端：Vue 3、Vite 6、Element Plus、Axios
- 版本管理：Git + GitHub 托管（<https://github.com/hhhan123321/clothes-trace-system>），按阶段提交，提交历史保留需求—设计—实现全过程；推送与日常操作见 `docs/GITHUB-推送指南.md`

## 四、环境与运行

1. 安装 MySQL 8.0.16+，创建数据库：
   ```sql
   CREATE DATABASE clothes_trace DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
   ```
2. 依次导入 `sql/schema.sql` 与 `sql/sample_data.sql`（`DELIMITER` 需由 MySQL 客户端解析）。
3. 配置数据库密码（**不要将真实密码提交到 Git**）：
   ```bash
   SPRING_DATASOURCE_PASSWORD=你的密码 mvn -f backend/pom.xml spring-boot:run
   ```
   或临时修改 `backend/src/main/resources/application.yml` 中的 `spring.datasource.password`。
   首次启动由 `DataInitializer` 以 BCrypt 加密写入角色、三级权限与演示用户（统一密码 `123456`）。
4. 启动前端：
   ```bash
   cd frontend && npm install && npm run dev
   ```
   浏览器访问 `http://127.0.0.1:5173`（`/api` 已由 Vite 代理到 `127.0.0.1:8080`）。

演示账号：`admin`（管理员）、`user01`（C 端用户）、`courier01`（回收员）、`ops01`（内容运营）、`point01`、`warehouse`、`sorter`、`approver`、`org01`、`auditor`，密码均为 `123456`；也可在登录页直接注册新用户。

## 五、核心演示流程

**C 端上门回收 → 批次追踪闭环**：

1. 注册/登录 → 在「旧物信息管理」上传图片、详情并手选标签；
2. 在「预约 · 分配 · 上门」勾选旧物、填写上门时间与地址 → 自动生成工单；
3. 管理员在工单列表人工指派 `courier01` 并排定服务顺序；
4. 回收员开始上门并登记实收重量/件数 → **自动生成 `RK-...-WO-001` 回收批次**与建批事件；
5. 用户评价打分；管理员在「批次溯源」输入该批次号查看事件时间线；
6. 清运 → 到仓 → 分拣拆批（故意填不守恒数据可看拦截）→ 消杀 → 入库 → 机构申请审批 → 出库 → 签收 → 双向溯源。

**平台运营**：「用户与权限分级」演示角色权限勾选、用户启停与 CSV 批量导入导出；「资讯与论坛」演示发布资讯、发帖、评论与点赞。

## 六、目录结构

```
docs/01-需求分析.md          阶段一需求规格说明书（v2.0）
docs/02-数据库设计.md         阶段二数据库方案设计（E-R、3NF、物理设计、溯源 SQL）
docs/04-验证与答辩材料.md     阶段四验证清单、答辩问答与演示脚本
sql/schema.sql                MySQL 8.0 DDL（38 表 + 4 触发器 + 4 视图）
sql/sample_data.sql           基础主数据（分类、字典、标签、资讯分类）
backend/                      Spring Boot 3 后端（38 实体 + Mapper + 服务 + Controller）
frontend/                     Vue 3 + Element Plus 前端（8 个视图）
```

## 七、数据库设计答辩要点

1. **批次中心化**：以批次为溯源与库存最小单元，`available_* / locked_*` 作为批次属性，避免库存表双写；CHECK 保证 `available + locked <= weight`。
2. **血缘显式化**：`batch_lineage` 表达 1→N 拆批与 N→1 合并，MySQL 8.0 递归 CTE 实现正反向溯源（`depth < 10` 防环）。
3. **工单与批次单向引用**：`batch.work_order_id` 唯一外键指向工单，数据库层保证「一工单最多一批次」，且无循环外键；工单不冗余存 `batch_id`。
4. **3NF 与受控快照**：38 张业务表满足 3NF，多对多均分解为关联表；汇总由视图计算，仅保留 `origin_weight_kg`、`donor_name_snapshot`、`courier_user_id` 等语义明确的历史快照。
5. **完整性下沉**：64 处外键、23 个 CHECK、4 个防篡改触发器 + 应用层 `SELECT ... FOR UPDATE` 事务与状态机，双重保障守恒与防超卖。
