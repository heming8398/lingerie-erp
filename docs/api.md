# REST API 草案

统一前缀 `/api/v1`，JSON UTF-8。成功响应为资源对象或列表；错误采用 HTTP 状态码及 `{code,message,traceId}`。所有写请求需登录并记录操作者与审计日志。

基础资料读取：`GET /styles`、`GET /colors`、`GET /sizes`、`GET /materials`、`GET /suppliers`、`GET /catalog/skus`。写入接口：`POST /styles`（styleNo/name/customerId/category）、`POST /colors`（code/name）、`POST /sizes`（code/name/sortNo）、`POST /materials`（code/name/category/unit/dormantDays）、`POST /suppliers`（code/name/contact/phone）、`POST /skus`（styleId/colorId/sizeId/skuCode/barcode）。SKU业务唯一维度仍是款+色+码，条码缺省时服务端生成。

| 方法 | 路径 | 入参 | 输出/规则 |
|---|---|---|---|
| POST | `/reports` | productionOrderId, productionLineId, operationId, workerId, goodQty, defectQty, reworkQty | 创建待审核报工；校验工序属于该款最新版路线并按路线工价暂估工资 |
| POST | `/reports/{id}/approve` | reviewerId | 审核报工；应幂等，只允许 PENDING 转 APPROVED |
| POST | `/reports/{id}/reject` | reviewerId, reason | 拒绝待审报工并留痕；拒绝记录不进入WIP和工资有效统计 |
| GET | `/orders/{id}/progress` | 可选刷新参数 | 汇总各SKU计划/良品/不良、各工序WIP、缺料与交期状态 |
| GET | `/production-orders/{id}/material-plan` | productionOrderId | 按锁定BOM、SKU数量及损耗率输出理论需求、可用批次库存、缺口 |
| POST | `/inventory/issues` | productionOrderId, materialId, lotId, quantity | 领料；事务锁批次余额，禁止负库存，超BOM用量需审批 |
| POST | `/wip/handoffs` | lineId, fromOperationId, toOperationId, quantity, barcode | 创建交接；源工序余额充足、接收确认后成对扣增 |
| GET | `/dashboard/wip` | 无 | 全厂工序在制、瓶颈与缺料摘要 |
| GET | `/dashboard/summary` | Boss/财务 Bearer 权限 | 今日产量/不良、全厂WIP、成品库存、待发货量、逾期订单和缺料工单汇总 |
| GET | `/barcodes/{barcode}` | 条码路径参数 | 返回生产单和生产明细ID，供小程序扫码后报工 |
| GET | `/reports/pending` | 无 | 组长待审核报工列表 |
| GET | `/reports/me/summary` | Bearer 当前登录账号 | 仅返回本人今日及本月已审核良品、不良与计件工资汇总，不接受客户端指定工人ID |
| POST | `/production-orders` | orderNo, salesOrderId, bomId, lines[{skuId,plannedQty}] | 只允许已发布BOM，事务创建工单明细并按SKU色码尺码拆解损耗需求 |
| GET | `/production-orders` | 无 | 最近500条生产单 |
| POST | `/quality/inspections` | productionLineId, inspectionType, inspectedQty, passedQty, defectCode, inspectorId | 写检验记录，passedQty不得大于检验数 |
| POST | `/inventory/finished-receipts` | productionLineId, skuId, quantity, qualityInspectionId | 仅匹配该生产明细的PASS检验记录可入成品库 |
| GET/POST | `/customers` | 建档字段 code/name/contact/phone/currency/creditLimit | 客户列表/新增 |
| GET/POST | `/orders` | orderNo/customerId/currency/dueDate/lines[{skuId,quantity,unitPrice}] | 订单列表/新增，同时写第一版不可覆盖的订单快照 |
| PUT | `/orders/{id}` | lines, dueDate, reason, changedBy | 锁定订单、保存变更前快照、版本号递增；数量不得低于已发数量 |
| POST | `/boms` | styleId, lines[{colorId,sizeId,materialId,qtyPerPiece,lossRate}] | 按款创建下一版本BOM草稿 |
| POST | `/boms/{id}/release` | 无 | 发布非空BOM并封存该款旧发布版本 |
| GET | `/boms/{id}` | 无 | BOM版本及色码尺码独立配方明细 |
| POST | `/shipments` | shipmentNo, orderId, lines[{skuId,quantity}] | 锁定SKU成品库存，扣减余额、写流水并校验订单未发数量，原子事务提交 |
| GET | `/finance/open-items` | 无 | 未结应收应付条目 |
| POST | `/samples` | requestNo, customerId, styleId, requirementText, targetDate | 创建打样申请 |
| POST | `/samples/{id}/versions` | versionNo, versionType, patternMaker, sewingOwner, laborMinutes, sampleCost, customerResult, notes | 登记初样/修改样/确认样版本 |
| POST | `/purchase-orders` | poNo, supplierId, dueDate, lines[{materialId,orderedQty,unitCost}] | 创建采购单与明细 |
| POST | `/purchase-receipts` | purchaseOrderLineId, lotNo, dyeLot, colorId, quantity | 校验采购未交量，登记缸批次、收货单、库存流水与余额 |
| POST | `/styles/{id}/routes` | styleId, versionNo, steps[{operationId,sequenceNo,pieceRate}] | 保存款式工序路线 |
| GET | `/styles/{id}/routes` | 款号ID | 读取该款最新版工序路线；版本只能递增，旧版本保留 |
| GET | `/operation-routes` | 无 | 返回所有款号的最新版路线，供工艺路线页面查看 |
| POST | `/production-exceptions` | productionOrderId, exceptionType, description, reportedBy | 登记缺料/设备/人手异常 |
| POST | `/payroll-adjustments` | workerId, reportId, adjustmentType, amount, reason, createdBy | 留痕登记工资补录/扣罚 |
| GET | `/payroll/summary?from=&to=` | 日期区间 | 按工人汇总已审核报工量及计件工资 |
| POST | `/subcontract-orders` | orderNo, factoryId, productionOrderId, processingFee | 创建外发加工工单 |
| GET | `/reports/production.csv?from=&to=` | 日期区间 | 导出生产报工CSV，可用表格软件打开 |
| POST | `/quotes` | quoteNo, customerId, validUntil, lines[{skuId,unitPrice,minQty}] | 新建询报价 |
| POST | `/quotes/{id}/approve` | 无 | 报价由DRAFT转APPROVED |
| POST | `/samples/{id}/decision` | result(OK/NG), notes | 登记客户对最新样板版本的确认 |
| POST | `/samples/{id}/convert` | orderNo, bomId, lines[{skuId,quantity}] | 仅确认OK后按该款发布BOM生成生产工单及物料需求 |
| POST | `/purchase-orders/{id}/approve` | 无 | 采购审批；审批后才允许收货 |
| POST | `/inventory/material-returns` | productionOrderId, materialId, lotId, quantity, reason | 退料更新工单已领、批次、余额和库存流水 |
| POST | `/wip/scrap` | productionLineId, operationId, quantity, reason | 按工序WIP可用量登记报废 |
| POST | `/inventory/reservations` | orderId, skuId, quantity | 锁定可用成品库存，扣除已有预留后校验 |
| POST | `/customer-returns` | returnNo, orderId, skuId, quantity, disposition(RESTOCK/REWORK/SCRAP) | 校验已发货数量；RESTOCK入成品库存流水 |
| POST | `/inventory/counts` | countNo, materialId, lotId, countedQty, reason | 创建盘点单并快照账面库存 |
| POST | `/inventory/counts/{id}/approve` | 无 | 仅审批后调整批次、库存余额及差异流水 |
| POST | `/wip/rework` | productionLineId, fromOperationId, reworkOperationId, quantity, reason | 原子转入返工工序WIP |
| POST | `/subcontract-orders/{id}/materials/issue` | materialId, lotId, quantity | 外发领料扣减批次与原料库存 |
| POST | `/subcontract-orders/{id}/materials/receive` | materialId, lotId, quantity | 校验未回料数并登记回收入库 |
| POST | `/payroll/periods/close` | periodCode, startDate, endDate | 生成工资期间结算明细 |
| POST | `/auth/bootstrap` | secret, username, displayName, password | 首位管理员初始化，仅当用户表为空且初始化密钥有效 |
| POST | `/auth/login` | username, password | BCrypt校验并返回8小时Bearer会话 |
| POST | `/auth/logout` | Authorization Bearer | 撤销当前会话 |

生产环境还需补齐其余模块接口、分页/排序规范、OpenAPI 契约、鉴权和幂等键。
