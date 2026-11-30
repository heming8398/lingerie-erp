package com.factory.erp;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.util.*;

/** Core transactional endpoints for material planning, issue, WIP handoff and QC release. */
@RestController
@RequestMapping("/api/v1")
public class OperationsController {
    private final JdbcTemplate db;
    public OperationsController(JdbcTemplate db) { this.db = db; }
    record Issue(Long productionOrderId, Long materialId, Long lotId, @DecimalMin("0.001") BigDecimal quantity) {}
    record Handoff(Long productionLineId, Long fromOperationId, Long toOperationId, @Min(1) int quantity, String barcode) {}
    record Inspection(Long productionLineId, String inspectionType, @Min(1) int inspectedQty, @Min(0) int passedQty, String defectCode, Long inspectorId) {}
    record Receipt(Long productionLineId, Long skuId, @Min(1) int quantity, Long qualityInspectionId, String batchCode, String binCode) {
        Receipt(Long line,Long sku,int qty,Long qc){this(line,sku,qty,qc,null,null);}
    }

    @GetMapping("/production-orders/{id}/material-plan")
    public List<Map<String,Object>> materialPlan(@PathVariable long id) {
        return db.queryForList("SELECT m.id materialId,m.code,m.name,m.unit,d.required_qty requiredQty,d.issued_qty issuedQty,COALESCE(SUM(l.available_qty),0) availableQty,GREATEST(d.required_qty-d.issued_qty-COALESCE(SUM(l.available_qty),0),0) shortage FROM material_demand d JOIN material m ON m.id=d.material_id LEFT JOIN material_lot l ON l.material_id=m.id WHERE d.production_order_id=? GROUP BY m.id,m.code,m.name,m.unit,d.required_qty,d.issued_qty", id);
    }

    @GetMapping("/barcodes/{barcode}")
    public Map<String,Object> resolveBarcode(@PathVariable String barcode){
        // Prefixes identify one physical label and avoid collisions between SKU and order codes.
        if(barcode.matches("(PL|ML|WB|FB)-[0-9]{1,18}")){
            long id=Long.parseLong(barcode.substring(3));
            String sql=switch(barcode.substring(0,2)){
                case "PL" -> """
                    SELECT 'PRODUCTION' itemType,po.id productionOrderId,pl.id productionLineId,
                           po.order_no orderNo,s.sku_code skuCode,st.style_no styleNo
                    FROM production_order_line pl JOIN production_order po ON po.id=pl.production_order_id
                    JOIN style_sku s ON s.id=pl.sku_id JOIN style st ON st.id=s.style_id WHERE pl.id=?
                    """;
                case "ML" -> "SELECT 'MATERIAL' itemType,id lotId,lot_no lotNo,material_id materialId,available_qty availableQty FROM material_lot WHERE id=?";
                case "WB" -> """
                    SELECT 'WIP' itemType,h.id handoffId,po.id productionOrderId,h.production_line_id productionLineId,
                           po.order_no orderNo,h.to_operation_id operationId,s.sku_code skuCode,st.style_no styleNo
                    FROM wip_handoff h JOIN production_order_line pl ON pl.id=h.production_line_id
                    JOIN production_order po ON po.id=pl.production_order_id JOIN style_sku s ON s.id=pl.sku_id
                    JOIN style st ON st.id=s.style_id WHERE h.id=?
                    """;
                default -> "SELECT 'FINISHED' itemType,id batchId,sku_id skuId,batch_code batchCode,bin_code binCode,quantity FROM finished_stock_batch WHERE id=?";
            };
            var match=db.queryForList(sql,id);
            if(match.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"条码未找到");
            return match.get(0);
        }
        var rows=db.queryForList("SELECT po.id productionOrderId,pl.id productionLineId,po.order_no orderNo,sku.sku_code skuCode,st.style_no styleNo FROM production_order po JOIN production_order_line pl ON pl.production_order_id=po.id JOIN style_sku sku ON sku.id=pl.sku_id JOIN style st ON st.id=sku.style_id WHERE po.order_no=? OR sku.barcode=? LIMIT 2",barcode,barcode);
        if(rows.size()!=1) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"条码未找到或不唯一");
        return rows.get(0);
    }

    @PostMapping("/inventory/issues") @Transactional
    public Map<String,Object> issue(@Valid @RequestBody Issue r) {
        var demand = db.queryForMap("SELECT required_qty,issued_qty FROM material_demand WHERE production_order_id=? AND material_id=? FOR UPDATE", r.productionOrderId(), r.materialId());
        var lot = db.queryForMap("SELECT available_qty,material_id FROM material_lot WHERE id=? FOR UPDATE", r.lotId());
        if (!Objects.equals(((Number)lot.get("material_id")).longValue(), r.materialId())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"批次物料不匹配");
        BigDecimal avail = (BigDecimal)lot.get("available_qty");
        if (avail.compareTo(r.quantity()) < 0) throw new ResponseStatusException(HttpStatus.CONFLICT,"批次库存不足");
        BigDecimal over = ((BigDecimal)demand.get("issued_qty")).add(r.quantity()).subtract((BigDecimal)demand.get("required_qty"));
        if (over.signum()>0) {
            BigDecimal approved=db.queryForObject("""
                SELECT COALESCE(SUM(quantity),0) FROM extra_material_request
                WHERE production_order_id=? AND material_id=? AND status='APPROVED'
                """,BigDecimal.class,r.productionOrderId(),r.materialId());
            if (over.compareTo(approved)>0)
                throw new ResponseStatusException(HttpStatus.CONFLICT,"超领数量超过批准额度");
        }
        db.update("UPDATE material_lot SET available_qty=available_qty-? WHERE id=?",r.quantity(),r.lotId());
        db.update("UPDATE material_demand SET issued_qty=issued_qty+? WHERE production_order_id=? AND material_id=?",r.quantity(),r.productionOrderId(),r.materialId());
        db.update("INSERT INTO material_issue(issue_no,production_order_id,material_id,lot_id,quantity,txn_type) VALUES(UUID(),?,?,?,?,'ISSUE')",r.productionOrderId(),r.materialId(),r.lotId(),r.quantity());
        db.update("INSERT INTO inventory_txn(txn_no,item_type,item_id,lot_id,location_code,txn_type,quantity,ref_type,ref_id) VALUES(UUID(),'MATERIAL',?,?, 'RAW','ISSUE',?,'PRODUCTION',?)",r.materialId(),r.lotId(),r.quantity().negate(),r.productionOrderId());
        int balanceChanged=db.update("UPDATE inventory_balance SET quantity=quantity-? WHERE item_type='MATERIAL' AND item_id=? AND lot_id=? AND location_code='RAW' AND quantity>=?",r.quantity(),r.materialId(),r.lotId(),r.quantity());
        if(balanceChanged!=1) throw new ResponseStatusException(HttpStatus.CONFLICT,"库存余额账不一致，已阻止出库");
        return Map.of("issued",r.quantity(),"remaining",avail.subtract(r.quantity()));
    }

    @PostMapping("/wip/handoffs") @Transactional
    public Map<String,Object> handoff(@Valid @RequestBody Handoff r) {
        Integer routeVersion=db.queryForObject("SELECT MAX(route.version_no) FROM operation_route route JOIN style_sku sku ON sku.style_id=route.style_id JOIN production_order_line pl ON pl.sku_id=sku.id WHERE pl.id=?",Integer.class,r.productionLineId());
        Integer nextStep;
        if(routeVersion!=null) nextStep=db.queryForObject("SELECT COUNT(*) FROM operation_route src JOIN style_sku sku ON sku.style_id=src.style_id JOIN production_order_line pl ON pl.sku_id=sku.id JOIN operation_route dst ON dst.style_id=src.style_id AND dst.version_no=src.version_no AND dst.sequence_no=(SELECT MIN(n.sequence_no) FROM operation_route n WHERE n.style_id=src.style_id AND n.version_no=src.version_no AND n.sequence_no>src.sequence_no) WHERE pl.id=? AND src.version_no=? AND src.operation_id=? AND dst.operation_id=?",Integer.class,r.productionLineId(),routeVersion,r.fromOperationId(),r.toOperationId());
        else nextStep=db.queryForObject("SELECT COUNT(*) FROM operation src JOIN operation dst ON dst.sequence_no=(SELECT MIN(n.sequence_no) FROM operation n WHERE n.active=1 AND n.sequence_no>src.sequence_no) AND dst.active=1 WHERE src.id=? AND dst.id=? AND src.active=1",Integer.class,r.fromOperationId(),r.toOperationId());
        if(nextStep==null||nextStep!=1) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"WIP只能交接到该款工艺路线的下一道工序");
        var source=db.queryForMap("SELECT good_qty FROM wip_balance WHERE production_line_id=? AND operation_id=? FOR UPDATE",r.productionLineId(),r.fromOperationId());
        if (((Number)source.get("good_qty")).intValue()<r.quantity()) throw new ResponseStatusException(HttpStatus.CONFLICT,"源工序在制数量不足");
        db.update("UPDATE wip_balance SET good_qty=good_qty-? WHERE production_line_id=? AND operation_id=?",r.quantity(),r.productionLineId(),r.fromOperationId());
        db.update("INSERT INTO wip_balance(production_line_id,operation_id,good_qty) VALUES(?,?,?) ON DUPLICATE KEY UPDATE good_qty=good_qty+VALUES(good_qty)",r.productionLineId(),r.toOperationId(),r.quantity());
        db.update("INSERT INTO wip_handoff(production_line_id,from_operation_id,to_operation_id,quantity,status,barcode) VALUES(?,?,?,?,'RECEIVED',?)",r.productionLineId(),r.fromOperationId(),r.toOperationId(),r.quantity(),r.barcode());
        return Map.of("status","RECEIVED","quantity",r.quantity());
    }

    @PostMapping("/quality/inspections") @Transactional
    public Map<String,Object> inspect(@Valid @RequestBody Inspection r) {
        if(!List.of("FIRST","PATROL","FINAL").contains(Objects.toString(r.inspectionType(),""))) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"检验类型无效");
        if(r.passedQty()>r.inspectedQty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"合格数不能超过检验数");
        var result=r.passedQty()==r.inspectedQty()?"PASS":"NG";
        var key=new org.springframework.jdbc.core.simple.SimpleJdbcInsert(db).withTableName("quality_inspection").usingGeneratedKeyColumns("id").usingColumns("production_line_id","inspection_type","inspected_qty","passed_qty","defect_code","result","inspector_id");
        Map<String,Object> values=new HashMap<>(); values.put("production_line_id",r.productionLineId()); values.put("inspection_type",r.inspectionType()); values.put("inspected_qty",r.inspectedQty()); values.put("passed_qty",r.passedQty()); values.put("defect_code",r.defectCode()); values.put("result",result); values.put("inspector_id",r.inspectorId());
        Number id=key.executeAndReturnKey(values);
        return Map.of("inspectionId",id,"result",result,"passedQty",r.passedQty());
    }

    @PostMapping("/inventory/finished-receipts") @Transactional
    public Map<String,Object> receiveFinished(@Valid @RequestBody Receipt r) {
        var qc=db.queryForMap("SELECT passed_qty,result,production_line_id,inspection_type FROM quality_inspection WHERE id=? FOR UPDATE",r.qualityInspectionId());
        long received=db.queryForObject("SELECT COALESCE(SUM(quantity),0) FROM finished_receipt WHERE quality_inspection_id=?",Long.class,r.qualityInspectionId());
        if(!"FINAL".equals(qc.get("inspection_type")) || !"PASS".equals(qc.get("result")) || ((Number)qc.get("passed_qty")).intValue()-received<r.quantity() || ((Number)qc.get("production_line_id")).longValue()!=r.productionLineId()) throw new ResponseStatusException(HttpStatus.CONFLICT,"质检未放行或剩余合格数量不足，禁止入库");
        Integer routeVersion=db.queryForObject("SELECT MAX(route.version_no) FROM operation_route route JOIN style_sku sku ON sku.style_id=route.style_id JOIN production_order_line pl ON pl.sku_id=sku.id WHERE pl.id=?",Integer.class,r.productionLineId());
        Long finalOperationId=routeVersion==null
                ? db.queryForObject("SELECT id FROM operation WHERE active=1 ORDER BY sequence_no DESC LIMIT 1",Long.class)
                : db.queryForObject("SELECT route.operation_id FROM operation_route route JOIN style_sku sku ON sku.style_id=route.style_id JOIN production_order_line pl ON pl.sku_id=sku.id WHERE pl.id=? AND route.version_no=? ORDER BY route.sequence_no DESC LIMIT 1",Long.class,r.productionLineId(),routeVersion);
        if(finalOperationId==null) throw new ResponseStatusException(HttpStatus.CONFLICT,"未配置有效工序，无法核销末工序在制品");
        int wipChanged=db.update("UPDATE wip_balance SET good_qty=good_qty-? WHERE production_line_id=? AND operation_id=? AND good_qty>=?",r.quantity(),r.productionLineId(),finalOperationId,r.quantity());
        if(wipChanged!=1) throw new ResponseStatusException(HttpStatus.CONFLICT,"末工序WIP不足，已阻止成品入库");
        String receiptNo=UUID.randomUUID().toString();
        String batch=r.batchCode()==null || r.batchCode().isBlank()?receiptNo:r.batchCode().strip();
        String bin=r.binCode()==null || r.binCode().isBlank()?"FG-DEFAULT":r.binCode().strip();
        if(batch.length()>64 || bin.length()>32)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"批次或库位编码过长");
        db.update("INSERT INTO finished_receipt(receipt_no,production_line_id,sku_id,quantity,quality_inspection_id) VALUES(?,?,?,?,?)",
            receiptNo,r.productionLineId(),r.skuId(),r.quantity(),r.qualityInspectionId());
        int lineUpdated=db.update("UPDATE production_order_line SET finished_qty=finished_qty+? WHERE id=? AND sku_id=? AND finished_qty+?<=good_qty",r.quantity(),r.productionLineId(),r.skuId(),r.quantity());
        if(lineUpdated!=1) throw new ResponseStatusException(HttpStatus.CONFLICT,"入库超过已报良品数量或SKU不匹配");
        db.update("INSERT INTO inventory_txn(txn_no,item_type,item_id,sku_id,location_code,txn_type,quantity,ref_type,ref_id) VALUES(UUID(),'FINISHED',?,?,'FG','RECEIPT',?,'PRODUCTION_LINE',?)",r.skuId(),r.skuId(),r.quantity(),r.productionLineId());
        db.update("INSERT INTO inventory_balance(item_type,item_id,sku_id,location_code,quantity) VALUES('FINISHED',?,?,'FG',?) ON DUPLICATE KEY UPDATE quantity=quantity+VALUES(quantity)",r.skuId(),r.skuId(),r.quantity());
        db.update("""
            INSERT INTO finished_stock_batch(sku_id,batch_code,bin_code,quantity) VALUES(?,?,?,?)
            ON DUPLICATE KEY UPDATE quantity=quantity+VALUES(quantity)
            """,r.skuId(),batch,bin,r.quantity());
        db.update("""
            INSERT INTO finished_receipt_batch(receipt_id,batch_id)
            SELECT fr.id,b.id FROM finished_receipt fr JOIN finished_stock_batch b
            ON b.sku_id=fr.sku_id AND b.batch_code=? AND b.bin_code=? WHERE fr.receipt_no=?
            """,batch,bin,receiptNo);
        return Map.of("received",r.quantity(),"qualityStatus","PASS","batchCode",batch,"binCode",bin);
    }

    @GetMapping("/dashboard/wip")
    public List<Map<String,Object>> dashboard() {
        return db.queryForList("SELECT po.order_no orderNo,s.style_no styleNo,o.name operation,wb.good_qty wipQty,COALESCE(md.shortage,0) shortage FROM wip_balance wb JOIN production_order_line pl ON pl.id=wb.production_line_id JOIN production_order po ON po.id=pl.production_order_id JOIN style_sku sku ON sku.id=pl.sku_id JOIN style s ON s.id=sku.style_id JOIN operation o ON o.id=wb.operation_id LEFT JOIN (SELECT production_order_id,SUM(GREATEST(required_qty-issued_qty,0)) shortage FROM material_demand GROUP BY production_order_id) md ON md.production_order_id=po.id WHERE wb.good_qty>0 ORDER BY po.priority DESC,o.sequence_no");
    }

    @GetMapping("/orders/{id}/progress")
    public Map<String,Object> orderProgress(@PathVariable long id) {
        var head=db.queryForMap("SELECT order_no,status,due_date FROM sales_order WHERE id=?",id);
        var lines=db.queryForList("SELECT sku.sku_code,sku.barcode,sol.quantity planned,sol.delivered_qty delivered,COALESCE(SUM(pol.good_qty),0) reportedGood,COALESCE(SUM(pol.defect_qty),0) reportedDefect FROM sales_order_line sol JOIN style_sku sku ON sku.id=sol.sku_id LEFT JOIN production_order po ON po.sales_order_id=sol.order_id LEFT JOIN production_order_line pol ON pol.production_order_id=po.id AND pol.sku_id=sol.sku_id WHERE sol.order_id=? GROUP BY sku.id,sku.sku_code,sku.barcode,sol.quantity,sol.delivered_qty",id);
        var stages=db.queryForList("SELECT o.name operation,SUM(w.good_qty) wipQty FROM production_order po JOIN production_order_line pl ON pl.production_order_id=po.id JOIN wip_balance w ON w.production_line_id=pl.id JOIN operation o ON o.id=w.operation_id WHERE po.sales_order_id=? GROUP BY o.id,o.name,o.sequence_no ORDER BY o.sequence_no",id);
        var shortages=db.queryForList("SELECT m.code,m.name,GREATEST(d.required_qty-d.issued_qty,0) unissuedQty FROM production_order po JOIN material_demand d ON d.production_order_id=po.id JOIN material m ON m.id=d.material_id WHERE po.sales_order_id=? AND d.required_qty>d.issued_qty",id);
        return Map.of("order",head,"lines",lines,"stages",stages,"materialShortages",shortages);
    }

    @PostMapping("/inventory/receipts/material") @Transactional
    public Map<String,Object> receiveMaterial(@RequestBody Map<String,Object> r){
        long materialId=((Number)r.get("materialId")).longValue(), supplierId=((Number)r.get("supplierId")).longValue();
        String lotNo=(String)r.get("lotNo"); BigDecimal qty=new BigDecimal(r.get("quantity").toString()), cost=new BigDecimal(r.getOrDefault("unitCost","0").toString());
        if(qty.signum()<=0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"入库数量必须大于零");
        Long lotId=db.query("SELECT id FROM material_lot WHERE material_id=? AND lot_no=? FOR UPDATE",rs->rs.next()?rs.getLong(1):null,materialId,lotNo);
        if(lotId==null){var insert=new org.springframework.jdbc.core.simple.SimpleJdbcInsert(db).withTableName("material_lot").usingGeneratedKeyColumns("id").usingColumns("material_id","supplier_id","lot_no","dye_lot","color_id","received_qty","available_qty","unit_cost");Map<String,Object> lotValues=new HashMap<>();lotValues.put("material_id",materialId);lotValues.put("supplier_id",supplierId);lotValues.put("lot_no",lotNo);lotValues.put("dye_lot",r.getOrDefault("dyeLot",""));lotValues.put("color_id",r.get("colorId"));lotValues.put("received_qty",qty);lotValues.put("available_qty",qty);lotValues.put("unit_cost",cost);lotId=insert.executeAndReturnKey(lotValues).longValue();}
        else db.update("UPDATE material_lot SET received_qty=received_qty+?,available_qty=available_qty+? WHERE id=?",qty,qty,lotId);
        db.update("INSERT INTO inventory_txn(txn_no,item_type,item_id,lot_id,location_code,txn_type,quantity,ref_type) VALUES(UUID(),'MATERIAL',?,?,'RAW','RECEIPT',?,'PURCHASE')",materialId,lotId,qty);
        db.update("INSERT INTO inventory_balance(item_type,item_id,lot_id,location_code,quantity) VALUES('MATERIAL',?,?,'RAW',?) ON DUPLICATE KEY UPDATE quantity=quantity+VALUES(quantity)",materialId,lotId,qty);
        return Map.of("lotId",lotId,"received",qty,"available",qty);
    }
}
