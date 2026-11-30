package com.factory.erp;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController @RequestMapping("/api/v1")
public class QueryController {
    private final JdbcTemplate db; public QueryController(JdbcTemplate db){this.db=db;}
    @GetMapping("/dashboard/summary") public Map<String,Object> dashboardSummary(){
        Map<String,Object> result=new LinkedHashMap<>();
        result.put("todayProduction",db.queryForMap("SELECT COALESCE(SUM(good_qty),0) goodQty,COALESCE(SUM(defect_qty),0) defectQty,COALESCE(ROUND(100*SUM(defect_qty)/NULLIF(SUM(good_qty+defect_qty),0),2),0) defectRate FROM work_report WHERE status='APPROVED' AND reported_at>=CURDATE()"));
        result.put("wipQty",db.queryForObject("SELECT COALESCE(SUM(good_qty),0) FROM wip_balance",Long.class));
        result.put("finishedQty",db.queryForObject("SELECT COALESCE(SUM(quantity),0) FROM inventory_balance WHERE item_type='FINISHED' AND location_code='FG'",java.math.BigDecimal.class));
        result.put("pendingShipQty",db.queryForObject("SELECT COALESCE(SUM(GREATEST(quantity-delivered_qty,0)),0) FROM sales_order_line",Long.class));
        result.put("overdueOrders",db.queryForObject("SELECT COUNT(*) FROM sales_order WHERE due_date<CURDATE() AND status NOT IN ('SHIPPED','CLOSED','CANCELLED')",Integer.class));
        result.put("materialShortageOrders",db.queryForObject("SELECT COUNT(DISTINCT production_order_id) FROM material_demand WHERE required_qty>issued_qty",Integer.class));
        return result;
    }
    @GetMapping("/materials") public List<Map<String,Object>> materials(){return db.queryForList("SELECT id,code,name,category,unit,dormant_days dormantDays,status FROM material ORDER BY code LIMIT 1000");}
    @GetMapping("/inventory/materials") public List<Map<String,Object>> materialInventory(){return db.queryForList("SELECT m.code,m.name,m.unit,l.id lotId,l.lot_no lotNo,l.dye_lot dyeLot,c.name color,l.available_qty availableQty,l.received_at receivedAt FROM material_lot l JOIN material m ON m.id=l.material_id LEFT JOIN color c ON c.id=l.color_id ORDER BY l.received_at DESC LIMIT 1000");}
    @GetMapping("/purchase-orders") public List<Map<String,Object>> purchaseOrders(){return db.queryForList("SELECT po.id,po.po_no poNo,s.name supplier,po.status,po.due_date dueDate,COALESCE(SUM(pol.ordered_qty),0) orderedQty,COALESCE(SUM(pol.received_qty),0) receivedQty FROM purchase_order po JOIN supplier s ON s.id=po.supplier_id LEFT JOIN purchase_order_line pol ON pol.purchase_order_id=po.id GROUP BY po.id,po.po_no,s.name,po.status,po.due_date ORDER BY po.id DESC LIMIT 500");}
    @GetMapping("/samples") public List<Map<String,Object>> samples(){return db.queryForList("SELECT sr.id,sr.request_no requestNo,c.name customer,st.style_no styleNo,sr.status,sr.target_date targetDate,COALESCE(MAX(sv.version_no),0) latestVersion FROM sample_request sr JOIN customer c ON c.id=sr.customer_id LEFT JOIN style st ON st.id=sr.style_id LEFT JOIN sample_version sv ON sv.sample_request_id=sr.id GROUP BY sr.id,sr.request_no,c.name,st.style_no,sr.status,sr.target_date ORDER BY sr.created_at DESC LIMIT 500");}
    @GetMapping("/boms") public List<Map<String,Object>> boms(){return db.queryForList("SELECT b.id,st.style_no styleNo,b.version_no version,b.status,b.effective_at effectiveAt,COUNT(bl.id) lineCount FROM bom b JOIN style st ON st.id=b.style_id LEFT JOIN bom_line bl ON bl.bom_id=b.id GROUP BY b.id,st.style_no,b.version_no,b.status,b.effective_at ORDER BY st.style_no,b.version_no DESC LIMIT 1000");}
    @GetMapping("/quotes") public List<Map<String,Object>> quotes(){return db.queryForList("SELECT q.id,q.quote_no quoteNo,c.name customer,q.status,q.valid_until validUntil,COUNT(ql.id) lineCount FROM sales_quote q JOIN customer c ON c.id=q.customer_id LEFT JOIN sales_quote_line ql ON ql.quote_id=q.id GROUP BY q.id,q.quote_no,c.name,q.status,q.valid_until ORDER BY q.id DESC LIMIT 500");}
    @GetMapping("/inventory/finished") public List<Map<String,Object>> finishedInventory(){return db.queryForList("SELECT sku.sku_code skuCode,st.style_no styleNo,c.name color,z.name size,b.quantity FROM inventory_balance b JOIN style_sku sku ON sku.id=b.sku_id JOIN style st ON st.id=sku.style_id JOIN color c ON c.id=sku.color_id JOIN size z ON z.id=sku.size_id WHERE b.item_type='FINISHED' AND b.location_code='FG' AND b.quantity>0 ORDER BY st.style_no,c.code,z.sort_no LIMIT 2000");}
    @GetMapping("/quality/summary") public List<Map<String,Object>> qualitySummary(@RequestParam(defaultValue="30") int days){int d=Math.max(1,Math.min(365,days));return db.queryForList("SELECT st.style_no styleNo,o.name operation,SUM(wr.good_qty) goodQty,SUM(wr.defect_qty) defectQty,ROUND(100*SUM(wr.defect_qty)/NULLIF(SUM(wr.good_qty+wr.defect_qty),0),2) defectRate FROM work_report wr JOIN production_order_line pl ON pl.id=wr.production_line_id JOIN style_sku sku ON sku.id=pl.sku_id JOIN style st ON st.id=sku.style_id JOIN operation o ON o.id=wr.operation_id WHERE wr.status='APPROVED' AND wr.reported_at>=DATE_SUB(NOW(),INTERVAL ? DAY) GROUP BY st.style_no,o.name ORDER BY defectRate DESC",d);}
    @GetMapping("/subcontract-orders") public List<Map<String,Object>> subcontractOrders(){return db.queryForList("SELECT so.id,so.order_no orderNo,ef.name factory,po.order_no productionOrder,so.status,so.processing_fee processingFee,so.sent_at sentAt,so.returned_at returnedAt FROM subcontract_order so JOIN external_factory ef ON ef.id=so.factory_id JOIN production_order po ON po.id=so.production_order_id ORDER BY so.id DESC LIMIT 500");}
    @GetMapping("/operations") public List<Map<String,Object>> operations(){return db.queryForList("SELECT id,code,name,sequence_no sequenceNo,piece_rate pieceRate,handoff_qty handoffQty,active FROM operation ORDER BY sequence_no");}
    @GetMapping("/production-lines") public List<Map<String,Object>> productionLines(){return db.queryForList("SELECT pl.id,po.order_no orderNo,sku.id skuId,sku.sku_code skuCode,st.style_no styleNo,c.name color,z.name size,pl.planned_qty plannedQty,pl.good_qty goodQty,pl.finished_qty finishedQty FROM production_order_line pl JOIN production_order po ON po.id=pl.production_order_id JOIN style_sku sku ON sku.id=pl.sku_id JOIN style st ON st.id=sku.style_id JOIN color c ON c.id=sku.color_id JOIN size z ON z.id=sku.size_id ORDER BY po.created_at DESC LIMIT 2000");}
    @GetMapping("/material-lots") public List<Map<String,Object>> materialLots(){return db.queryForList("SELECT l.id,l.material_id materialId,m.code materialCode,m.name materialName,l.id lotId,l.lot_no lotNo,l.dye_lot dyeLot,c.name color,l.available_qty availableQty FROM material_lot l JOIN material m ON m.id=l.material_id LEFT JOIN color c ON c.id=l.color_id WHERE l.available_qty>0 ORDER BY m.code,l.received_at");}
    @GetMapping("/quality/inspections") public List<Map<String,Object>> inspections(){return db.queryForList("SELECT qi.id,qi.production_line_id productionLineId,po.order_no orderNo,st.style_no styleNo,qi.inspection_type inspectionType,qi.inspected_qty inspectedQty,qi.passed_qty passedQty,qi.result,qi.defect_code defectCode,qi.inspected_at inspectedAt FROM quality_inspection qi JOIN production_order_line pl ON pl.id=qi.production_line_id JOIN production_order po ON po.id=pl.production_order_id JOIN style_sku sku ON sku.id=pl.sku_id JOIN style st ON st.id=sku.style_id ORDER BY qi.inspected_at DESC LIMIT 1000");}
    @GetMapping("/wip/handoffs") public List<Map<String,Object>> handoffs(){return db.queryForList("SELECT wh.id handoffId,po.order_no orderNo,op1.name fromOperation,op2.name toOperation,wh.quantity,wh.status,wh.created_at createdAt,wh.barcode FROM wip_handoff wh JOIN production_order_line pl ON pl.id=wh.production_line_id JOIN production_order po ON po.id=pl.production_order_id LEFT JOIN operation op1 ON op1.id=wh.from_operation_id JOIN operation op2 ON op2.id=wh.to_operation_id ORDER BY wh.created_at DESC LIMIT 1000");}
    @GetMapping("/inventory/issues") public List<Map<String,Object>> issues(){return db.queryForList("SELECT mi.issue_no issueNo,po.order_no productionOrder,m.name material,l.lot_no lotNo,mi.quantity,mi.txn_type status,mi.created_at createdAt FROM material_issue mi JOIN production_order po ON po.id=mi.production_order_id JOIN material m ON m.id=mi.material_id JOIN material_lot l ON l.id=mi.lot_id ORDER BY mi.created_at DESC LIMIT 1000");}
    @GetMapping("/inventory/finished-receipts") public List<Map<String,Object>> finishedReceipts(){return db.queryForList("SELECT fr.receipt_no receiptNo,st.style_no styleNo,sku.sku_code skuCode,fr.quantity,fr.created_at createdAt FROM finished_receipt fr JOIN style_sku sku ON sku.id=fr.sku_id JOIN style st ON st.id=sku.style_id ORDER BY fr.created_at DESC LIMIT 1000");}
    @GetMapping("/styles") public List<Map<String,Object>> styles(){return db.queryForList("SELECT id,style_no styleNo,name,category,status FROM style ORDER BY style_no LIMIT 1000");}
    @GetMapping("/catalog/skus") public List<Map<String,Object>> skus(){return db.queryForList("SELECT sku.id,sku.sku_code skuCode,st.style_no styleNo,c.code colorCode,c.name color,z.code sizeCode,z.name size,sku.barcode FROM style_sku sku JOIN style st ON st.id=sku.style_id JOIN color c ON c.id=sku.color_id JOIN size z ON z.id=sku.size_id ORDER BY st.style_no,c.code,z.sort_no LIMIT 2000");}
    @GetMapping("/colors") public List<Map<String,Object>> colors(){return db.queryForList("SELECT id,code,name FROM color ORDER BY code");}
    @GetMapping("/sizes") public List<Map<String,Object>> sizes(){return db.queryForList("SELECT id,code,name,sort_no sortNo FROM size ORDER BY sort_no,code");}
    @GetMapping("/suppliers") public List<Map<String,Object>> suppliers(){return db.queryForList("SELECT id,code,name,contact,phone,status FROM supplier ORDER BY code LIMIT 1000");}
    @GetMapping("/reports/sales.csv") public String salesCsv(){var rows=db.queryForList("SELECT so.order_no,c.name,st.style_no,co.code color,sz.code size,sl.quantity,sl.delivered_qty,sl.unit_price,so.due_date FROM sales_order so JOIN customer c ON c.id=so.customer_id JOIN sales_order_line sl ON sl.order_id=so.id JOIN style_sku sku ON sku.id=sl.sku_id JOIN style st ON st.id=sku.style_id JOIN color co ON co.id=sku.color_id JOIN size sz ON sz.id=sku.size_id ORDER BY so.due_date");return csv("订单号,客户,款号,色码,尺码,订单数量,已发货,单价,交期",rows);}
    private String csv(String head,List<Map<String,Object>> rows){StringBuilder b=new StringBuilder("\uFEFF").append(head).append("\r\n");for(var r:rows)b.append(r.values().stream().map(v->"\""+String.valueOf(v).replace("\"","\"\"")+"\"").reduce((a,x)->a+","+x).orElse("")).append("\r\n");return b.toString();}
    @GetMapping(value="/reports/sales.xlsx", produces="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    public org.springframework.http.ResponseEntity<byte[]> salesExcel() throws java.io.IOException {
        var rows = db.queryForList("""
            SELECT so.order_no,c.name,sku.sku_code,sl.quantity,sl.delivered_qty,sl.unit_price,so.due_date
            FROM sales_order so JOIN customer c ON c.id=so.customer_id
            JOIN sales_order_line sl ON sl.order_id=so.id JOIN style_sku sku ON sku.id=sl.sku_id
            ORDER BY so.due_date,so.id,sl.id
            """);
        return excel("sales-orders", "销售订单", List.of("订单号","客户","SKU","订单数量","已发货","单价","交期"), rows);
    }

    @GetMapping("/reports/{report}.xlsx")
    public org.springframework.http.ResponseEntity<byte[]> reportExcel(@PathVariable String report) throws java.io.IOException {
        var spec = switch(report) {
            case "samples" -> new Report("样板开发", "申请单,客户,款号,状态,目标日期,最新版本",
                "SELECT r.request_no,c.name,s.style_no,r.status,r.target_date,(SELECT MAX(v.version_no) FROM sample_version v WHERE v.sample_request_id=r.id) FROM sample_request r JOIN customer c ON c.id=r.customer_id LEFT JOIN style s ON s.id=r.style_id ORDER BY r.id");
            case "materials" -> new Report("物料领用", "工单,物料,批次,类型,数量,日期",
                "SELECT p.order_no,m.code,l.lot_no,i.txn_type,i.quantity,i.created_at FROM material_issue i JOIN production_order p ON p.id=i.production_order_id JOIN material m ON m.id=i.material_id JOIN material_lot l ON l.id=i.lot_id ORDER BY i.id");
            case "production" -> new Report("车间产量", "工单,工序,工人,良品,不良,报工时间",
                "SELECT p.order_no,o.name,u.display_name,w.good_qty,w.defect_qty,w.reported_at FROM work_report w JOIN production_order p ON p.id=w.production_order_id JOIN operation o ON o.id=w.operation_id LEFT JOIN app_user u ON u.id=w.worker_id WHERE w.status='APPROVED' ORDER BY w.id");
            case "quality" -> new Report("质量检验", "工单,SKU,检验类型,检验量,合格量,不良代码,结果",
                "SELECT p.order_no,s.sku_code,q.inspection_type,q.inspected_qty,q.passed_qty,q.defect_code,q.result FROM quality_inspection q JOIN production_order_line l ON l.id=q.production_line_id JOIN production_order p ON p.id=l.production_order_id JOIN style_sku s ON s.id=l.sku_id ORDER BY q.id");
            case "wip" -> new Report("在制库存", "工单,SKU,工序,良品,不良",
                "SELECT p.order_no,s.sku_code,o.name,w.good_qty,w.defect_qty FROM wip_balance w JOIN production_order_line l ON l.id=w.production_line_id JOIN production_order p ON p.id=l.production_order_id JOIN style_sku s ON s.id=l.sku_id JOIN operation o ON o.id=w.operation_id ORDER BY p.id,o.sequence_no");
            case "finished" -> new Report("成品库存", "SKU,批次编号,库位,数量",
                "SELECT s.sku_code,b.lot_id,b.location_code,b.quantity FROM inventory_balance b JOIN style_sku s ON s.id=b.sku_id WHERE b.item_type='FINISHED' ORDER BY s.sku_code,b.lot_id");
            case "payroll" -> new Report("计件工资", "期间,工人,良品,工资,调整额,实发",
                "SELECT p.period_code,u.display_name,l.good_qty,l.gross_amount,l.adjustment_amount,l.net_amount FROM payroll_period_line l JOIN payroll_period p ON p.id=l.period_id JOIN app_user u ON u.id=l.worker_id ORDER BY p.id,u.id");
            case "overdue" -> new Report("逾期订单", "订单,客户,交期,未发件数",
                "SELECT o.order_no,c.name,o.due_date,SUM(l.quantity-l.delivered_qty) FROM sales_order o JOIN customer c ON c.id=o.customer_id JOIN sales_order_line l ON l.order_id=o.id WHERE o.due_date<CURDATE() AND o.status NOT IN ('CLOSED','CANCELLED') GROUP BY o.id,c.name HAVING SUM(l.quantity-l.delivered_qty)>0 ORDER BY o.due_date");
            case "dormant" -> new Report("呆滞物料", "物料,批次,剩余量,最后出入库时间",
                "SELECT m.code,l.lot_no,l.available_qty,COALESCE(MAX(t.created_at),l.received_at) FROM material_lot l JOIN material m ON m.id=l.material_id LEFT JOIN inventory_txn t ON t.item_type='MATERIAL' AND t.lot_id=l.id WHERE l.available_qty>0 GROUP BY l.id,l.lot_no,l.available_qty,l.received_at,m.code,m.dormant_days HAVING TIMESTAMPDIFF(DAY,COALESCE(MAX(t.created_at),l.received_at),NOW())>=m.dormant_days");
            case "margin" -> new Report("订单成本毛利", "订单,币种,已发货金额,净领料成本,已审核计件工资,发货金额减累计成本",
                """
                WITH revenue AS (
                  SELECT order_id,SUM(delivered_qty*unit_price) amount FROM sales_order_line GROUP BY order_id
                ), materials AS (
                  SELECT p.sales_order_id,SUM(CASE WHEN i.txn_type='RETURN' THEN -i.quantity ELSE i.quantity END*l.unit_cost) amount
                  FROM material_issue i JOIN material_lot l ON l.id=i.lot_id JOIN production_order p ON p.id=i.production_order_id
                  WHERE i.approval_status='APPROVED' GROUP BY p.sales_order_id
                ), labor AS (
                  SELECT p.sales_order_id,SUM(r.wage_amount) amount
                  FROM work_report r JOIN production_order p ON p.id=r.production_order_id
                  WHERE r.status='APPROVED' GROUP BY p.sales_order_id
                )
                SELECT o.order_no,o.currency,COALESCE(r.amount,0),COALESCE(m.amount,0),COALESCE(w.amount,0),
                       CASE WHEN o.currency='CNY' THEN COALESCE(r.amount,0)-COALESCE(m.amount,0)-COALESCE(w.amount,0) END
                FROM sales_order o LEFT JOIN revenue r ON r.order_id=o.id
                LEFT JOIN materials m ON m.sales_order_id=o.id LEFT JOIN labor w ON w.sales_order_id=o.id ORDER BY o.id
                """);
            default -> throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND,"报表不存在");
        };
        return excel(report, spec.title(), List.of(spec.headers().split(",")), db.queryForList(spec.sql()));
    }

    private record Report(String title,String headers,String sql) {}

    private org.springframework.http.ResponseEntity<byte[]> excel(String file, String titleText,
             List<String> labels, List<Map<String,Object>> rows) throws java.io.IOException {
        try (var book = new org.apache.poi.xssf.usermodel.XSSFWorkbook();
             var body = new java.io.ByteArrayOutputStream()) {
            var sheet = book.createSheet(titleText);
            var title = sheet.createRow(0);

            for (int i=0;i<labels.size();i++) title.createCell(i).setCellValue(labels.get(i));
            int rowNumber=1;
            for (var data : rows) {
                var row=sheet.createRow(rowNumber++);
                int column=0;
                for (Object value : data.values()) {
                    var cell=row.createCell(column++);
                    if (value instanceof Number n) cell.setCellValue(n.doubleValue());
                    else if (value!=null) cell.setCellValue(value.toString());
                }
            }
            sheet.createFreezePane(0,1);
            book.write(body);
            return org.springframework.http.ResponseEntity.ok()
                .header("Content-Disposition","attachment; filename="+file+".xlsx")
                .body(body.toByteArray());
        }
    }
    @GetMapping("/inventory/finished-batches")
    public Object finishedBatches(){
        return db.queryForList("""
            SELECT b.id,b.sku_id skuId,s.sku_code skuCode,b.batch_code batchCode,b.bin_code binCode,b.quantity,b.received_at receivedAt
            FROM finished_stock_batch b JOIN style_sku s ON s.id=b.sku_id
            ORDER BY s.sku_code,b.received_at,b.id
            """);
    }
}
