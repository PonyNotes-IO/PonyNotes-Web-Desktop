# 生产库变更包 · 2026-12-10

对应代码提交 `97e1b6e7`（第 25 个模块）。覆盖本轮安全巡检与数据清理在生产 MySQL / PG 上需要落地的数据库改动。

## 文件清单

| 文件 | 目标库 | 内容 |
|---|---|---|
| `2026-12-10_01_mysql_ponynote.sql` | MySQL `ponynote`（RuoYi 后台库） | sys_notice 扩展列、qiniu_capacity_history 建表、权限收口、菜单对齐、数据清理 |
| `2026-12-10_02_pg_ponynotes.sql` | PostgreSQL `ponynotes`（AppFlowy 业务库） | 充值订单、资金流水、内容审核、微信 App 支付去重表；订阅补充包表只补列（建表与商品种子归 cloud migration） |
| `README.md` | — | 本文件 |

### 为什么是两个文件而不是一个

后台库存 `sys_*` 表（MySQL），业务库存 `af_*` 表（PostgreSQL），两个引擎语法不通用：`mysql` 客户端执行 `CREATE TABLE ... timestamptz` 会直接语法错误，`psql` 执行 `ENGINE=InnoDB` 也一样。混在一个文件里没有人能一次跑通，所以按库拆开。**两个都必须执行**，但互不依赖，顺序随意。

## 执行前

### 1. 确认目标库

```bash
# MySQL
mysql -u root -p -e "show databases;" | grep -i ponynote

# PostgreSQL
psql -U postgres -l | grep -i ponynote
```

脚本不写死库名（MySQL 用 `DATABASE()` 判断），执行前先 `use` 到正确的库即可。

### 2. 备份

```bash
# MySQL（这四张表是脚本会写的地方）
mysqldump -u root -p 你的库名 sys_notice sys_menu sys_role sys_role_menu \
  > prod_backup_mysql_$(date +%F).sql

# PostgreSQL（表不存在时 pg_dump 会警告，无妨）
pg_dump -U postgres -d ponynotes \
  -t af_recharge_order -t af_wallet_flow -t af_publish_audit \
  -t af_subscription_addons -t wechat_app_fulfillment \
  > prod_backup_pg_$(date +%F).sql
```

### 3. 备份 jar 与前端包

数据库脚本与 `ruoyi-admin.jar`、`ruoyi-ui` 静态包必须**同一批上线**。原因：脚本把菜单 107 的 component 改成 `system/notice/index`，若前端还是旧版，点进去就是 404。

## 执行

```bash
# MySQL —— 保留完整输出，便于事后对照
mysql -u root -p 你的库名 < 2026-12-10_01_mysql_ponynote.sql \
  | tee prod_mysql_$(date +%F).log

# PostgreSQL —— ON_ERROR_STOP 保证任何一步失败立即停下
psql -U postgres -d ponynotes -v ON_ERROR_STOP=1 \
  -f 2026-12-10_02_pg_ponynotes.sql | tee prod_pg_$(date +%F).log
```

两个脚本都幂等，跑错了可以原样重跑。

## 执行后必须做

1. **重新登录后台**。RuoYi 只在登录时把 `perms` 装进 token，不重登权限改动不生效（会看到「明明收回了权限但还能点」）。
2. 对照脚本末尾的校验段逐条看：
   - MySQL 第 10.3 段「普通角色剩余的危险权限」应为 **0 行**
   - MySQL 第 10.4 段普通角色菜单数应明显下降（测试服收口后为 98，收口前 130+）
   - MySQL 第 10.6 段 Druid 菜单（111）应为 0 行
   - PG 第 5.1 段五张表全部「存在 ✓」；第 5.2 段只校验列齐全（补充包 6 条种子由 cloud 自带，本脚本不插）
3. 手工点一遍：系统通知（能新建）、会员列表、充值列表、资金流水、已发布内容、订阅补充包。

## 需要人判断的两处

### 字典去重（MySQL 第 9 段）

**默认只体检不删除**。历史上有多个初始化脚本重复往 `sys_dict_data` 插数据，App 版本页的状态下拉可能显示 6 个选项（两套「未发布/已发布/已停用」）。

脚本第 9 段会列出重复项与孤儿数据，但 `DELETE` 语句是注释掉的。确认清单无误后，手工取消注释、单独执行一次。执行前先备份 `sys_dict_type` / `sys_dict_data`。

### 工具体停用（MySQL 第 5.2 段）

会把「系统工具」目录（menu 3）及表单构建 / 代码生成 / 系统接口（115/116/117）置为 `status=1`。这是安全取舍：普通角色持有 `tool:gen:code`（下载源码）与 `tool:gen:import`（导入任意库表）可以绕过隐藏菜单。

若生产仍需要代码生成功能，执行后把 menu 116 的 `status` 改回 0，并确认只授给超管。

## 菜单依赖：1152 不存在时的行为

MySQL 第 7 段要把「操作日志」（500）挂到「系统组」（1152）下。生产若还是 RuoYi 原生菜单树，1152 不存在，这段会被 `WHERE` 条件挡掉——**不会**把 500 挂到空父级导致菜单消失。此时「操作日志」仍留在原「日志管理」目录下，功能正常。

同理 1180-1182（会员按钮）、1061-1062（缓存清理）都带了 `父菜单存在` 的判断，父级缺失时自动跳过，不会产生孤儿菜单。

## 回滚

脚本没有 `DROP TABLE` / `DROP DATABASE`，最坏情况也只新增列与表：

- **新增的表与列**：保留即可，旧代码不受影响，不需要回滚。
- **菜单 / 权限改动**：从备份恢复。

```bash
mysql -u root -p 你的库名 < prod_backup_mysql_2026-12-10.sql
```

注意：恢复 `sys_menu` 会把本轮安全收口一起回退（普通角色重新拿到 `tool:%`、菜单删改权限）。若非必要不要回滚；确实要回滚，回滚后重新执行本脚本第 3~6 段。

## 与上一轮数据清理的关系

生产**不会**有 `sql/noticeCenter_demo.sql` 灌的 5 条演示通知（该脚本标注「仅测试环境」，已从仓库删除）。第 8.2 段照样保留，按「标题 + create_by」双重条件删除，生产上影响 0 行，属于兜底。

`qiniu_capacity_history` 的建表用的是 `CREATE TABLE IF NOT EXISTS`——仓库里旧的 `sql/qiniuCapacityHistory.sql` 首行是 `drop table if exists`，**不要**拿旧脚本去生产执行，会清空容量历史。

## 没有包含的改动

以下都是纯代码改动，不需要动数据库：

| 改动 | 模块 |
|---|---|
| 角色 / 菜单自提权防护（`checkMenuGrantScope` 等） | 19 |
| 删除 `/temp/sql/execute`、`/system/payment/**`、`NoticeShareController` | 20 / 23 |
| 协作画布 `ScenePayloadLimitFilter`、`sceneCache` 上限 | 21 |
| 验证码频控与失败锁定（状态存 Redis） | 23 |
| 文档解析恢复匿名 + 限流（状态存 Redis） | 23 |
| 充值 / 流水去掉「由订阅推导」的 SQL 逻辑 | 24 |
| 移除「展示位置」界面（DB 列按第 1 段补上并保留） | 25 |

注意最后一条：`position` 列**必须存在**。后端 `doSave` 固定往这一列写 `popup_msg`，生产的 `sys_notice` 若还是 RuoYi 原生结构（没有这一列），新建通知会直接 SQL 报错 500。这也是第 1 段不能省的原因。
