# 内衣工厂全链路 ERP（本地开发交付版）

面向内衣贴牌与跨境工厂，围绕多色多码、版本化 BOM、面料批次与损耗、工序计件、半成品 WIP 交接建立业务骨架。

## 当前交付范围与状态

- `database/schema.sql`：MySQL 8 核心数据模型，含主外键、业务唯一约束及查询索引。
- `database/seed.sql`：基础工序、角色与权限初始化数据。
- `backend/`：Spring Boot 3 REST API，包含登录、角色权限拦截、操作审计、订单/BOM/采购/生产报工/WIP/质检/库存等部分流程。
- `web/`：Vue 3 + Element Plus 管理端，提供订单、基础资料、BOM、工艺路线、采购、车间库存和质量页面。
- `miniprogram/`：微信小程序工人扫码报工入口。
- `docs/`：接口说明、部署步骤、核心流程和逐模块完成度核对。
- `scripts/`：本地启动、数据库备份和恢复脚本。

当前工程尚未完成用户需求中的全部模块，也未达到生产上线验收标准。缺口包括真实微信身份绑定、采购超领审批、完整财务过账与毛利、若干异常/退货闭环、完整导出与批量导入、消息推送、现场并发与库存盘点验收等。每次交付前请以模块核对文档为准。

这是可运行的本地开发版本，不是已覆盖全部 15 个模块的生产就绪 ERP。请勿直接连接真实生产账套或公开部署。

逐模块核对结果和具体缺口见 [模块完成度核对](docs/module-audit.md)。不要将当前工程作为已经覆盖全部业务的生产系统使用。

## 快速开始

1. 创建 MySQL 8 数据库 `lingerie_erp`，按顺序执行 `database/schema.sql`、`database/seed.sql`。
2. 在 `backend/src/main/resources/application.yml` 配置数据库连接和 JWT 密钥，通过 Maven 启动后端。
3. 在 `web/` 安装依赖并运行 Vite 开发服务器。
4. 用微信开发者工具打开 `miniprogram/`，配置后端 API 地址。

详细步骤见 [部署说明](docs/deployment.md)。
