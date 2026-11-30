package com.factory.erp;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.util.*;

/** Practical APIs for sampling, procurement, route, payroll, subcontracting and production exceptions. */
@RestController @RequestMapping("/api/v1")
public class ExtendedModulesController {
    private final JdbcTemplate db;
    public ExtendedModulesController(JdbcTemplate db){this.db=db;}
    record SampleRequest(@NotBlank String requestNo,@NotNull Long customerId,Long styleId,String requirementText,String targetDate){}
    record SampleVersion(@NotNull Integer versionNo,@NotBlank String versionType,Long patternMaker,Long sewingOwner,Integer laborMinutes,BigDecimal sampleCost,String customerResult,String notes){}
    record PurchaseLine(@NotNull Long materialId,@Min(1) long orderedQty,BigDecimal unitCost){}
    record PurchaseRequest(@NotBlank String poNo,@NotNull Long supplierId,String dueDate,List<PurchaseLine> lines){}
    record PurchaseReceipt(@NotNull Long purchaseOrderLineId,@NotBlank String lotNo,String dyeLot,Long colorId,@Min(1) long quantity){}
    record RouteStep(@NotNull Long operationId,@Min(1) int sequenceNo,BigDecimal pieceRate){}
    record RouteRequest(@NotNull Long styleId,@NotNull Integer versionNo,List<RouteStep> steps){}
    record ExceptionRequest(@NotNull Long productionOrderId,@NotBlank String exceptionType,@NotBlank String description,Long reportedBy){}
    record PayrollAdjustment(@NotNull Long workerId,Long reportId,@NotBlank String adjustmentType,@NotNull BigDecimal amount,@NotBlank String reason,Long createdBy){}
    record SubcontractRequest(@NotBlank String orderNo,@NotNull Long factoryId,@NotNull Long productionOrderId,BigDecimal processingFee){}

    @PostMapping("/samples") @Transactional @ResponseStatus(HttpStatus.CREATED)
    public Map<String,Object> sample(@Valid @RequestBody SampleRequest r){var i=new org.springframework.jdbc.core.simple.SimpleJdbcInsert(db).withTableName("sample_request").usingGeneratedKeyColumns("id").usingColumns("request_no","customer_id","style_id","requirement_text","target_date");Map<String,Object> v=new HashMap<>();v.put("request_no",r.requestNo());v.put("customer_id",r.customerId());v.put("style_id",r.styleId());v.put("requirement_text",r.requirementText());v.put("target_date",r.targetDate());return Map.of("id",i.executeAndReturnKey(v),"requestNo",r.requestNo(),"status","OPEN");}
    @PostMapping("/samples/{id}/versions") @Transactional
    public Map<String,Object> sampleVersion(@PathVariable long id,@Valid @RequestBody SampleVersion r){var i=new org.springframework.jdbc.core.simple.SimpleJdbcInsert(db).withTableName("sample_version").usingGeneratedKeyColumns("id").usingColumns("sample_request_id","version_no","version_type","pattern_maker","sewing_owner","labor_minutes","sample_cost","customer_result","notes");Map<String,Object> v=new HashMap<>();v.put("sample_request_id",id);v.put("version_no",r.versionNo());v.put("version_type",r.versionType());v.put("pattern_maker",r.patternMaker());v.put("sewing_owner",r.sewingOwner());v.put("labor_minutes",r.laborMinutes());v.put("sample_cost",r.sampleCost());v.put("customer_result",r.customerResult());v.put("notes",r.notes());return Map.of("id",i.executeAndReturnKey(v),"version",r.versionNo());}
    @PostMapping("/purchase-orders") @Transactional @ResponseStatus(HttpStatus.CREATED)
    public Map<String,Object> purchase(@Valid @RequestBody PurchaseRequest r){if(r.lines()==null||r.lines().isEmpty())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"采购单须有明细");var i=new org.springframework.jdbc.core.simple.SimpleJdbcInsert(db).withTableName("purchase_order").usingGeneratedKeyColumns("id").usingColumns("po_no","supplier_id","status","due_date");Map<String,Object> h=new HashMap<>();h.put("po_no",r.poNo());h.put("supplier_id",r.supplierId());h.put("status","OPEN");h.put("due_date",r.dueDate());Number id=i.executeAndReturnKey(h);for(var l:r.lines())db.update("INSERT INTO purchase_order_line(purchase_order_id,material_id,ordered_qty,unit_cost) VALUES(?,?,?,?)",id.longValue(),l.materialId(),l.orderedQty(),l.unitCost()==null?BigDecimal.ZERO:l.unitCost());return Map.of("id",id,"poNo",r.poNo(),"status","OPEN");}
    @PostMapping("/purchase-receipts") @Transactional
    public Map<String,Object> purchaseReceipt(@Valid @RequestBody PurchaseReceipt r){var line=db.queryForMap("SELECT pol.material_id,pol.purchase_order_id,pol.ordered_qty,pol.received_qty,pol.unit_cost,po.status,po.supplier_id,po.due_date FROM purchase_order_line pol JOIN purchase_order po ON po.id=pol.purchase_order_id WHERE pol.id=? FOR UPDATE",r.purchaseOrderLineId());if(!"APPROVED".equals(line.get("status")))throw new ResponseStatusException(HttpStatus.CONFLICT,"采购单审批后才可收货");long materialId=((Number)line.get("material_id")).longValue();BigDecimal qty=BigDecimal.valueOf(r.quantity());if(((BigDecimal)line.get("ordered_qty")).subtract((BigDecimal)line.get("received_qty")).compareTo(qty)<0)throw new ResponseStatusException(HttpStatus.CONFLICT,"收货超过采购未交数量");Long lot=db.query("SELECT id FROM material_lot WHERE material_id=? AND lot_no=? FOR UPDATE",rs->rs.next()?rs.getLong(1):null,materialId,r.lotNo());if(lot==null){var li=new org.springframework.jdbc.core.simple.SimpleJdbcInsert(db).withTableName("material_lot").usingGeneratedKeyColumns("id").usingColumns("material_id","supplier_id","lot_no","dye_lot","color_id","received_qty","available_qty","unit_cost");Map<String,Object> v=new HashMap<>();v.put("material_id",materialId);v.put("supplier_id",line.get("supplier_id"));v.put("lot_no",r.lotNo());v.put("dye_lot",r.dyeLot());v.put("color_id",r.colorId());v.put("received_qty",qty);v.put("available_qty",qty);v.put("unit_cost",line.get("unit_cost"));lot=li.executeAndReturnKey(v).longValue();}else db.update("UPDATE material_lot SET received_qty=received_qty+?,available_qty=available_qty+? WHERE id=?",qty,qty,lot);db.update("UPDATE purchase_order_line SET received_qty=received_qty+? WHERE id=?",qty,r.purchaseOrderLineId());String receiptNo=UUID.randomUUID().toString();
        db.update("INSERT INTO material_receipt(receipt_no,purchase_order_line_id,lot_id,quantity) VALUES(?,?,?,?)",receiptNo,r.purchaseOrderLineId(),lot,qty);
        db.update("""
            INSERT INTO finance_entry(entry_no,party_type,party_id,source_type,source_id,credit,due_date)
            SELECT UUID(),'SUPPLIER',?,'MATERIAL_RECEIPT',id,ROUND(? * ?,2),?
            FROM material_receipt WHERE receipt_no=?
            """,line.get("supplier_id"),qty,line.get("unit_cost"),line.get("due_date"),receiptNo);db.update("INSERT INTO inventory_txn(txn_no,item_type,item_id,lot_id,location_code,txn_type,quantity,ref_type,ref_id) VALUES(UUID(),'MATERIAL',?,?,'RAW','RECEIPT',?,'PURCHASE_LINE',?)",materialId,lot,qty,r.purchaseOrderLineId());db.update("INSERT INTO inventory_balance(item_type,item_id,lot_id,location_code,quantity) VALUES('MATERIAL',?,?,'RAW',?) ON DUPLICATE KEY UPDATE quantity=quantity+VALUES(quantity)",materialId,lot,qty);return Map.of("lotId",lot,"received",qty);}
    @PostMapping("/styles/{id}/routes") @Transactional
    public Map<String,Object> route(@PathVariable long id,@Valid @RequestBody RouteRequest r){
        if(!Objects.equals(id,r.styleId())||r.steps()==null||r.steps().isEmpty())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"工艺路线款号或工序不能为空");
        Integer latest=db.queryForObject("SELECT MAX(version_no) FROM operation_route WHERE style_id=?",Integer.class,id);
        if(latest!=null&&r.versionNo()<=latest)throw new ResponseStatusException(HttpStatus.CONFLICT,"工艺路线必须递增版本，旧版本保留");
        Set<Long> operations=new HashSet<>();Set<Integer> sequences=new HashSet<>();
        for(var s:r.steps()){
            if(!operations.add(s.operationId())||!sequences.add(s.sequenceNo())||(s.pieceRate()!=null&&s.pieceRate().signum()<0))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"路线工序不能重复，序号不能重复，工价不能为负数");
            Integer active=db.queryForObject("SELECT COUNT(*) FROM operation WHERE id=? AND active=1",Integer.class,s.operationId());if(active==null||active!=1)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"工艺路线包含无效工序");
        }
        for(var s:r.steps())db.update("INSERT INTO operation_route(style_id,version_no,operation_id,sequence_no,piece_rate) VALUES(?,?,?,?,?)",id,r.versionNo(),s.operationId(),s.sequenceNo(),s.pieceRate()==null?BigDecimal.ZERO:s.pieceRate());
        return Map.of("styleId",id,"version",r.versionNo(),"steps",r.steps().size());
    }
    @GetMapping("/styles/{id}/routes") public List<Map<String,Object>> routes(@PathVariable long id){return db.queryForList("SELECT route.version_no version,route.sequence_no sequenceNo,op.id operationId,op.code operationCode,op.name operationName,route.piece_rate pieceRate FROM operation_route route JOIN operation op ON op.id=route.operation_id WHERE route.style_id=? AND route.version_no=(SELECT MAX(version_no) FROM operation_route WHERE style_id=?) ORDER BY route.sequence_no",id,id);}
    @GetMapping("/operation-routes") public List<Map<String,Object>> latestRoutes(){return db.queryForList("SELECT st.id styleId,st.style_no styleNo,route.version_no version,route.sequence_no sequenceNo,op.code operationCode,op.name operationName,route.piece_rate pieceRate FROM operation_route route JOIN style st ON st.id=route.style_id JOIN operation op ON op.id=route.operation_id WHERE route.version_no=(SELECT MAX(latest.version_no) FROM operation_route latest WHERE latest.style_id=route.style_id) ORDER BY st.style_no,route.sequence_no");}
    @PostMapping("/production-exceptions") @Transactional
    public Map<String,Object> exception(@Valid @RequestBody ExceptionRequest r){var i=new org.springframework.jdbc.core.simple.SimpleJdbcInsert(db).withTableName("production_exception").usingGeneratedKeyColumns("id").usingColumns("production_order_id","exception_type","description","reported_by");Map<String,Object> v=new HashMap<>();v.put("production_order_id",r.productionOrderId());v.put("exception_type",r.exceptionType());v.put("description",r.description());v.put("reported_by",r.reportedBy());return Map.of("id",i.executeAndReturnKey(v),"status","OPEN");}
    @PostMapping("/payroll-adjustments") @Transactional
    public Map<String,Object> payrollAdjustment(@Valid @RequestBody PayrollAdjustment r){var i=new org.springframework.jdbc.core.simple.SimpleJdbcInsert(db).withTableName("payroll_adjustment").usingGeneratedKeyColumns("id").usingColumns("worker_id","report_id","adjustment_type","amount","reason","created_by");Map<String,Object> v=new HashMap<>();v.put("worker_id",r.workerId());v.put("report_id",r.reportId());v.put("adjustment_type",r.adjustmentType());v.put("amount",r.amount());v.put("reason",r.reason());v.put("created_by",r.createdBy());return Map.of("id",i.executeAndReturnKey(v),"amount",r.amount());}
    @GetMapping("/payroll/summary") public List<Map<String,Object>> payroll(@RequestParam String from,@RequestParam String to){return db.queryForList("SELECT worker_id workerId,COUNT(*) reportCount,SUM(good_qty) goodQty,SUM(wage_amount) grossWage FROM work_report WHERE status='APPROVED' AND reported_at>=? AND reported_at<DATE_ADD(?,INTERVAL 1 DAY) GROUP BY worker_id ORDER BY grossWage DESC",from,to);}
    @PostMapping("/subcontract-orders") @Transactional
    public Map<String,Object> subcontract(@Valid @RequestBody SubcontractRequest r){var i=new org.springframework.jdbc.core.simple.SimpleJdbcInsert(db).withTableName("subcontract_order").usingGeneratedKeyColumns("id").usingColumns("order_no","factory_id","production_order_id","processing_fee");return Map.of("id",i.executeAndReturnKey(Map.of("order_no",r.orderNo(),"factory_id",r.factoryId(),"production_order_id",r.productionOrderId(),"processing_fee",r.processingFee()==null?BigDecimal.ZERO:r.processingFee())),"status","OPEN");}
    @GetMapping("/reports/production.csv") public String productionCsv(@RequestParam String from,@RequestParam String to){var rows=db.queryForList("SELECT po.order_no,s.style_no,o.name,wr.worker_id,wr.good_qty,wr.defect_qty,wr.wage_amount,wr.reported_at FROM work_report wr JOIN production_order po ON po.id=wr.production_order_id JOIN production_order_line pl ON pl.id=wr.production_line_id JOIN style_sku sku ON sku.id=pl.sku_id JOIN style s ON s.id=sku.style_id JOIN operation o ON o.id=wr.operation_id WHERE wr.reported_at>=? AND wr.reported_at<DATE_ADD(?,INTERVAL 1 DAY) ORDER BY wr.reported_at",from,to);StringBuilder csv=new StringBuilder("生产单,款号,工序,工人ID,良品,不良,工资,报工时间\r\n");for(var x:rows)csv.append(x.values().stream().map(v->"\""+String.valueOf(v).replace("\"","\"\"")+"\"").reduce((a,b)->a+","+b).orElse("")).append("\r\n");return "\uFEFF"+csv;}
}
