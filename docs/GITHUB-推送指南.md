# GitHub 推送与日常 Git 操作指南

> 适用环境：Windows + 已安装的 Git + 本项目 `clothes-trace-system`
> 当前状态：已关联并推送至 <https://github.com/hhhan123321/clothes-trace-system>，位于 `main` 分支，`.gitignore` 已配置；本地与远程保持同步。

---

## 一、先理解 Git 的四个区域

```
工作区（你改的文件）
   │  git add .
   ▼
暂存区（准备提交的文件）
   │  git commit -m "说明"
   ▼
本地仓库（.git 目录，已有 10 次提交）
   │  git push
   ▼
GitHub 远程仓库（云端，供老师在线查看）
```

- **Git**：版本管理软件，管的是"每一次改动的历史"；
- **GitHub**：基于 Git 的云端托管网站，把本地仓库备份上网，老师才能在线看到提交记录。

老师要求"用 Git 管理 + 可托管到 GitHub"，本地 10 次提交已经满足前者，推送到 GitHub 后两者都满足。

---

## 二、第一次推送到 GitHub（只需做一次）

### 第 1 步：注册并登录 GitHub

打开 <https://github.com>，注册账号并登录（建议用常用邮箱，方便答辩时向老师展示）。

### 第 2 步：新建空仓库

右上角 **+ → New repository**：

| 配置项 | 填写内容 |
| --- | --- |
| Repository name | `clothes-trace-system`（可自定，建议与项目一致） |
| Description（可选） | `基于批次追踪的旧衣物回收捐赠管理系统` |
| Public / Private | 选 **Public**（老师无需登录即可查看） |
| Add a README file | **不要勾选** |
| Add .gitignore | **不要勾选** |
| Add a license | **不要勾选** |

> 这三项都不勾，仓库才是完全空的，首次推送不会因文件冲突失败。

创建后复制页面上的 HTTPS 地址，形如：
`https://github.com/你的用户名/clothes-trace-system.git`

### 第 3 步：生成 Personal Access Token（GitHub 已不支持账号密码推送）

1. 右上角头像 → **Settings** → **Developer settings** → **Personal access tokens** → **Tokens (classic)**
2. **Generate new token (classic)**
3. Note 填 `workbuddy-course-design`，Expiration 选 90 days 或更久
4. 勾选 **`repo`**（完整仓库读写权限）
5. 点 **Generate token**，**立刻复制并妥善保存**（关闭页面后不再显示）

> 更省事的替代方案：安装 **GitHub Desktop**，用账号密码图形化登录后直接 `Publish repository`，无需手动管理 token。

### 第 4 步：关联并推送

在本项目目录打开 Git Bash（或任意终端），执行：

```bash
cd "C:/Users/27172/WorkBuddy/2026-12-23-17-30-32"
git remote add origin https://github.com/你的用户名/clothes-trace-system.git
git branch -M main
git push -u origin main
```

执行 `git push` 时：
- **Username**：填 GitHub 用户名
- **Password**：**粘贴第 3 步生成的 Token**（不是登录密码）

看到 `main -> main` 和 `* [new branch]` 即推送成功。

### 第 5 步：验证

刷新 GitHub 仓库页面，应能看到：
- 全部项目文件（不含 `target/`、`node_modules/`、`dist/`）
- `README.md` 正常渲染
- 点击 **Commits**，显示 **10 次提交**，提交信息与设计阶段一一对应

---

## 三、常见报错与处理

| 报错 | 原因 | 解决 |
| --- | --- | --- |
| `remote origin already exists` | 之前已经关联过远程仓库 | `git remote set-url origin https://github.com/你的用户名/clothes-trace-system.git` 后再 push |
| `Authentication failed` / `invalid credentials` | 把登录密码当 token 用了，或 token 已过期 | 密码处粘贴新生成的 Token；Windows 可在「凭据管理器 → Windows 凭据 → git:https://github.com」删除旧凭据后重试 |
| `failed to push some refs ... (fetch first)` | 建仓库时勾了 README 等初始化文件 | 先 `git pull --rebase origin main` 再 `git push -u origin main` |
| `Permission denied (publickey)` | 误用了 SSH 地址但没配密钥 | 改用 HTTPS 地址，或配置 SSH Key |
| 网络超时 | 访问 GitHub 不稳定 | 重试一次，或配置代理后重试 |

---

## 四、以后每次改完代码怎么同步（日常三板斧）

```bash
# 1. 看改了哪些文件
git status

# 2. 将改动加入暂存区（. 表示当前目录全部改动）
git add .

# 3. 提交并写明这次做了什么（提交信息要具体，这是过程证据）
git commit -m "feat(order): 增加回收员改派记录导出"

# 4. 推送到 GitHub
git push
```

提交信息建议沿用本项目的约定前缀：

| 前缀 | 用途 | 示例 |
| --- | --- | --- |
| `docs(requirements):` | 需求文档变更 | `docs(requirements): 修订需求基线 v2.0` |
| `feat(db):` | 数据库表与约束变更 | `feat(db): 新增工单与批次关联唯一索引` |
| `feat(app):` | 前后端功能实现 | `feat(app): 完善评价打分页面` |
| `fix:` | 修复缺陷 | `fix(order): 修复重复建批校验` |
| `docs(defense):` | 答辩与验证材料 | `docs(defense): 补充实库验证结果` |

---

## 五、几个容易踩的坑

1. **不要用 GitHub 网页的 "Upload files" 一次性上传**：那样只会产生 1 次提交，会把 10 次分阶段提交历史全部丢掉，而这正是老师最想看的工程化过程证据。
2. **`.workbuddy/` 目录不要提交**：它是项目内部记录，已保持未跟踪状态；提交时用 `git add .` 也不会带上它（如需明确只提交业务文件，可逐目录 `git add backend frontend sql docs README.md .gitignore`）。
3. **不要把数据库密码写进任何项目文件**：本项目通过启动环境变量传入数据库密码，`application.yml` 中不含真实凭据，推送安全。
4. **提交前先 `git status` 看一眼**：确认没有把编译产物（`target/`、`node_modules/`）或临时文件带进去；这些已在 `.gitignore` 中排除。

---

## 六、本项目当前提交历史（推送前应完整出现在 GitHub）

```
d6c9d9e docs(defense): 阶段四 v2.0 扩展验证记录与答辩问答
843dfad feat(app): 阶段三 v2.0 扩展 8 大模块前后端实现与预约工单建批链路
6cf23f6 feat(db): 阶段二 v2.0 扩展 18 张表支撑 C 端 8 大模块并建立工单到批次单向衔接
3285fc6 docs(requirements): 修订需求基线 v2.0，纳入 C 端 8 大核心模块并简化智能功能
f004f7a docs(defense): 记录 MySQL 8.0 实库全链路验证结果
a2892ef docs(defense): 阶段四验证清单与答辩材料
3c44d40 feat(app): 阶段三 Spring Boot + Vue3 批次追踪核心实现
e73fdbc feat(db): 阶段二数据库方案设计与 MySQL 8.0 DDL
6f829a8 docs(requirements): 确认需求基线 v1.1，纳入实名捐赠与机构在线申请
6c3bd96 docs(requirements): 阶段一需求规格说明书初版
```
