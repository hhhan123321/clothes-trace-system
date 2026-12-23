# 基于批次追踪的旧衣物回收捐赠管理系统

数据库系统课程设计项目。以**批次（Batch）**为最小溯源与库存粒度，通过父子血缘关系、数量守恒校验和只追加事件日志，实现旧衣物从回收源头到受赠机构签收的全链路追踪。

## 一、工程化阶段与产出

| 阶段 | 输入 | 产出 | 对应 Git 提交 |
| --- | --- | --- | --- |
| 阶段一 需求分析 | 课程要求、选题 | `docs/01-需求分析.md`（v1.1 需求基线） | `6c3bd96`、`6f829a8` |
| 阶段二 方案设计 | 需求基线 | `docs/02-数据库设计.md`、`sql/schema.sql`（20 表 + 4 触发器 + 2 视图） | `e73fdbc` |
| 阶段三 编码实现 | 数据库设计 | `backend/`（Spring Boot 3 后端）、`frontend/`（Vue 3 前端）、`sql/sample_data.sql` | 本阶段提交 |
| 阶段四 验证与答辩 | 全部成果 | 测试数据、链路验证记录、答辩材料 | 待完成 |

## 二、技术栈

- 后端：Java 21、Spring Boot 3.3.5、MyBatis-Plus 3.5.9、Spring Security + JWT、MySQL 8.0
- 前端：Vue 3、Vite 6、Element Plus、Axios
- 版本管理：Git（本地仓库，按阶段提交）

## 三、环境与运行

1. 安装 MySQL 8.0.16+，创建数据库：
   ```sql
   CREATE DATABASE clothes_trace DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
   ```
2. 依次导入 `sql/schema.sql` 与 `sql/sample_data.sql`（命令行或图形化工具执行，注意 `DELIMITER` 需由 MySQL 客户端解析）。
3. 修改 `backend/src/main/resources/application.yml` 中的数据库账号与密码。
4. 启动后端：
   ```bash
   mvn -f backend/pom.xml spring-boot:run
   ```
   首次启动由 `DataInitializer` 自动写入角色与演示用户（密码经 BCrypt 加密，统一为 `123456`）。
5. 启动前端：
   ```bash
   cd frontend && npm install && npm run dev
   ```
   浏览器访问 `http://127.0.0.1:5173`（`/api` 已由 Vite 代理到 `127.0.0.1:8080`）。

演示账号：`admin`、`point01`、`warehouse`、`sorter`、`approver`、`org01`、`auditor`，密码均为 `123456`。

## 四、核心演示流程

1. **回收登记**：填写回收点或实名捐赠人、重量、件数 → 生成 `RK-...` 批次与事件日志；实名捐赠同步生成感谢信。
2. **清运与到仓**：批次状态 `CREATED → IN_TRANSIT → ARRIVED`，每步写入 `batch_event`。
3. **分拣拆批**：录入多个子批次（品类、成色、重量、件数）与损耗，前端与后端双重校验 `Σ子批次 + 损耗 = 父批次`，写入 `batch_lineage` 血缘与 `sorting_record`。
4. **消杀入库**：`SORTED → STERILIZED → IN_STOCK`，入库时初始化 `available_*` 可分配库存。
5. **捐赠申请与审批**：受赠机构提交申请，审批员选择库存批次并锁定（`available → locked`）。
6. **出库与签收**：按锁定批次出库（`locked` 与 `weight` 同步扣减），机构签收并登记差异。
7. **全链路溯源**：输入任一批次号，通过递归 CTE 展示上游来源、下游去向与不可篡改事件时间线。

## 五、目录结构

```
docs/01-需求分析.md          阶段一需求规格说明书
docs/02-数据库设计.md         阶段二数据库方案设计（E-R、3NF、物理设计、溯源 SQL）
sql/schema.sql                MySQL 8.0 建表、约束、触发器与视图
sql/sample_data.sql           基础主数据
backend/                      Spring Boot 3 后端
  src/main/java/.../domain/    20 张表对应实体
  src/main/java/.../mapper/    Mapper 接口与递归 CTE XML
  src/main/java/.../service/   批次生命周期、捐赠业务、溯源统计服务
  src/main/java/.../controller/ REST API
frontend/                     Vue 3 + Element Plus 前端
  src/views/BatchView.vue      批次台账、回收登记、分拣拆批、作业流转
  src/views/TraceView.vue      批次全链路溯源
  src/views/DonationView.vue   捐赠申请、审批锁定、出库与签收
```

## 六、数据库设计答辩要点

1. **为什么以批次而非单件建模**：旧衣物单件价值低、数量大，逐件赋码成本高；批次兼顾可追溯性与作业效率。
2. **父子血缘为何用独立表**：`batch_lineage` 显式表达 1→N 拆批与 N→1 合并，支持多父合并与递归 CTE 双向溯源，避免自引用字段无法表达多父的问题。
3. **为什么库存不另建表**：库存是批次的状态属性，合并到 `batch` 可避免跨表双写异常，单行 `FOR UPDATE` 即可完成守恒与防超卖控制。
4. **3NF 与受控快照**：业务表满足第三范式，汇总数据用视图计算；仅保留 `origin_weight_kg` 与 `donor_name_snapshot` 等历史快照字段并说明语义。
5. **完整性如何下沉到数据库**：主键/唯一索引、32 处外键、11 个 CHECK 约束、4 个禁止更新/删除的触发器，配合应用层事务与状态机。
