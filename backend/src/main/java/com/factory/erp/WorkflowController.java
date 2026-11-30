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

/** Approval and reverse-flow endpoints that preserve inventory and version history. */
@RestController @RequestMapping("/api/v1")
public class WorkflowController {
    private final JdbcTemplate db;
    public WorkflowController(JdbcTemplate db){this.db=db;}
    record QuoteLine(@NotNull Long skuId,@NotNull BigDecimal unitPrice,@Min(1) int minQty){}
    record QuoteRequest(@NotBlank String quoteNo,@NotNull Long customerId,String validUntil,List<QuoteLine> lines){}
    record SampleDecision(@NotBlank String result,@NotBlank String notes){}
    record SampleConvert(@NotBlank String orderNo,@NotNull Long bomId,List<SkuQty> lines){}
    record SkuQty(@NotNull Long skuId,@Min(1) int quantity){}
    record MaterialReturn(@NotNull Long productionOrderId,@NotNull Long materialId,@NotNull Long lotId,@Min(1) int quantity,@NotBlank String reason){}
    record WipAdjust(@NotNull Long productionLineId,@NotNull Long operationId,@Min(1) int quantity,@NotBlank String reason){}
    record Reserve(@NotNull Long orderId,@NotNull Long skuId,@Min(1) int quantity,Long batchId){}
    record ReturnGoods(@NotBlank String returnNo,@NotNull Long orderId,@NotNull Long skuId,@Min(1) int quantity,@NotBlank String disposition){}

    @PostMapping("/quotes") @Transactional @ResponseStatus(HttpStatus.CREATED)
    public Map<String,Object> quote(@Valid @RequestBody QuoteRequest r){if(r.lines()==null||r.lines().isEmpty())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"报价单至少需要一条明细");var i=new org.springframework.jdbc.core.simple.SimpleJdbcInsert(db).withTableName("sales_quote").usingGeneratedKeyColumns("id").usingColumns("quote_no","customer_id","valid_until");Map<String,Object> h=new HashMap<>();h.put("quote_no",r.quoteNo());h.put("customer_id",r.customerId());h.put("valid_until",r.validUntil());Number id=i.executeAndReturnKey(h);for(var l:r.lines())db.update("INSERT INTO sales_quote_line(quote_id,sku_id,unit_price,min_qty) VALUES(?,?,?,?)",id.longValue(),l.skuId(),l.unitPrice(),l.minQty());return Map.of("id",id,"quoteNo",r.quoteNo(),"status","DRAFT");}
    @PostMapping("/quotes/{id}/approve") @Transactional public Map<String,Object> approveQuote(@PathVariable long id){int n=db.update("UPDATE sales_quote SET status='APPROVED' WHERE id=? AND status='DRAFT'",id);if(n!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"报价状态不允许审批");return Map.of("id",id,"status","APPROVED");}
    @PostMapping("/samples/{id}/decision") @Transactional public Map<String,Object> sampleDecision(@PathVariable long id,@Valid @RequestBody SampleDecision r){String result=r.result().toUpperCase(Locale.ROOT);if(!Set.of("OK","NG").contains(result))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"结果必须是OK或NG");int n=db.update("UPDATE sample_version SET customer_result=?,notes=CONCAT(COALESCE(notes,''),'\n客户确认：',?) WHERE sample_request_id=? AND version_no=(SELECT max_version FROM (SELECT MAX(version_no) max_version FROM sample_version WHERE sample_request_id=?) x)",result,r.notes(),id,id);if(n!=1)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"样板版本不存在");db.update("UPDATE sample_request SET status=? WHERE id=?",result.equals("OK")?"CONFIRMED":"REVISION_REQUIRED",id);return Map.of("sampleId",id,"result",result);}
    @PostMapping("/samples/{id}/convert") @Transactional public Map<String,Object> convertSample(@PathVariable long id,@Valid @RequestBody SampleConvert r){var s=db.queryForMap("SELECT status,style_id FROM sample_request WHERE id=? FOR UPDATE",id);if(!"CONFIRMED".equals(s.get("status")))throw new ResponseStatusException(HttpStatus.CONFLICT,"客户确认OK后才能转生产");if(r.lines()==null||r.lines().isEmpty())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"工单必须包含SKU数量");var bom=db.queryForMap("SELECT style_id,status FROM bom WHERE id=? FOR UPDATE",r.bomId());if(!"RELEASED".equals(bom.get("status"))||!Objects.equals(((Number)s.get("style_id")).longValue(),((Number)bom.get("style_id")).longValue()))throw new ResponseStatusException(HttpStatus.CONFLICT,"需使用该款已发布BOM");Number po=new org.springframework.jdbc.core.simple.SimpleJdbcInsert(db).withTableName("production_order").usingGeneratedKeyColumns("id").usingColumns("order_no","bom_id","status").executeAndReturnKey(Map.of("order_no",r.orderNo(),"bom_id",r.bomId(),"status","PLANNED"));for(var l:r.lines()){var sku=db.queryForMap("SELECT style_id,color_id,size_id FROM style_sku WHERE id=?",l.skuId());if(!Objects.equals(((Number)sku.get("style_id")).longValue(),((Number)s.get("style_id")).longValue()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"样板款号与SKU款号不匹配");db.update("INSERT INTO production_order_line(production_order_id,sku_id,planned_qty) VALUES(?,?,?)",po.longValue(),l.skuId(),l.quantity());int demandRows=db.update("INSERT INTO material_demand(production_order_id,material_id,required_qty) SELECT ?,bl.material_id,SUM(CEIL(?*bl.qty_per_piece*(1+bl.loss_rate)*1000)/1000) FROM bom_line bl WHERE bl.bom_id=? AND bl.color_id=? AND bl.size_id=? GROUP BY bl.material_id ON DUPLICATE KEY UPDATE required_qty=required_qty+VALUES(required_qty)",po.longValue(),l.quantity(),r.bomId(),sku.get("color_id"),sku.get("size_id"));if(demandRows==0)throw new ResponseStatusException(HttpStatus.CONFLICT,"该款色码尺码缺少BOM配方");}db.update("UPDATE sample_request SET status='CONVERTED' WHERE id=?",id);return Map.of("sampleId",id,"productionOrderId",po,"orderNo",r.orderNo());}
    @PostMapping("/purchase-orders/{id}/approve") @Transactional public Map<String,Object> approvePurchase(@PathVariable long id){int n=db.update("UPDATE purchase_order SET status='APPROVED' WHERE id=? AND status IN ('DRAFT','OPEN')",id);if(n!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"采购单状态不允许审批");return Map.of("id",id,"status","APPROVED");}
    @PostMapping("/inventory/material-returns") @Transactional public Map<String,Object> returnMaterial(@Valid @RequestBody MaterialReturn r){var lot=db.queryForMap("SELECT available_qty,material_id FROM material_lot WHERE id=? FOR UPDATE",r.lotId());if(!Objects.equals(((Number)lot.get("material_id")).longValue(),r.materialId()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"批次和物料不匹配");BigDecimal q=BigDecimal.valueOf(r.quantity());int demand=db.update("UPDATE material_demand SET issued_qty=issued_qty-? WHERE production_order_id=? AND material_id=? AND issued_qty>=?",q,r.productionOrderId(),r.materialId(),q);if(demand!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"退料数量超过工单已领数量");db.update("UPDATE material_lot SET available_qty=available_qty+? WHERE id=?",q,r.lotId());db.update("INSERT INTO material_issue(issue_no,production_order_id,material_id,lot_id,quantity,txn_type) VALUES(UUID(),?,?,?,?,'RETURN')",r.productionOrderId(),r.materialId(),r.lotId(),q);db.update("INSERT INTO inventory_txn(txn_no,item_type,item_id,lot_id,location_code,txn_type,quantity,ref_type,ref_id) VALUES(UUID(),'MATERIAL',?,?,'RAW','RETURN',?,'PRODUCTION',?)",r.materialId(),r.lotId(),q,r.productionOrderId());db.update("INSERT INTO inventory_balance(item_type,item_id,lot_id,location_code,quantity) VALUES('MATERIAL',?,?,'RAW',?) ON DUPLICATE KEY UPDATE quantity=quantity+VALUES(quantity)",r.materialId(),r.lotId(),q);return Map.of("returned",q);}
    @PostMapping("/wip/scrap") @Transactional public Map<String,Object> scrap(@Valid @RequestBody WipAdjust r){int n=db.update("UPDATE wip_balance SET good_qty=good_qty-? WHERE production_line_id=? AND operation_id=? AND good_qty>=?",r.quantity(),r.productionLineId(),r.operationId(),r.quantity());if(n!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"WIP可用良品数量不足");db.update("INSERT INTO wip_adjustment(production_line_id,operation_id,adjustment_type,quantity,reason) VALUES(?,?,'SCRAP',?,?)",r.productionLineId(),r.operationId(),r.quantity(),r.reason());return Map.of("scrapped",r.quantity());}
    @PostMapping("/inventory/reservations")
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public Map<String,Object> reserve(@Valid @RequestBody Reserve r) {
        var balances=db.queryForList("""
            SELECT quantity FROM inventory_balance
            WHERE item_type='FINISHED' AND item_id=? AND sku_id=? AND location_code='FG' AND lot_id=0 FOR UPDATE
            """,r.skuId(),r.skuId());
        if(balances.isEmpty()) throw new ResponseStatusException(HttpStatus.CONFLICT,"该SKU暂无成品库存");
        BigDecimal available=(BigDecimal)balances.get(0).get("quantity");
        long reserved=db.queryForObject("SELECT COALESCE(SUM(quantity),0) FROM inventory_reservation WHERE sku_id=? AND status='ACTIVE'",Long.class,r.skuId());
        if(available.subtract(BigDecimal.valueOf(reserved)).compareTo(BigDecimal.valueOf(r.quantity()))<0)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"SKU可用库存不足");
        long unshipped=db.query("SELECT quantity-delivered_qty FROM sales_order_line WHERE order_id=? AND sku_id=? FOR UPDATE",
            rs->rs.next()?rs.getLong(1):0L,r.orderId(),r.skuId());
        long existing=db.queryForObject("SELECT COALESCE(SUM(quantity),0) FROM inventory_reservation WHERE order_id=? AND sku_id=? AND status='ACTIVE'",Long.class,r.orderId(),r.skuId());
        if(unshipped-existing<r.quantity()) throw new ResponseStatusException(HttpStatus.CONFLICT,"超出订单该SKU未发数量");
        if(r.batchId()!=null){
            long batchQuantity=db.query("SELECT quantity FROM finished_stock_batch WHERE id=? AND sku_id=? FOR UPDATE",
                rs->rs.next()?rs.getLong(1):0L,r.batchId(),r.skuId());
            long batchReserved=db.queryForObject("""
                SELECT COALESCE(SUM(r.quantity),0) FROM finished_reservation_batch b
                JOIN inventory_reservation r ON r.id=b.reservation_id
                WHERE b.batch_id=? AND r.status='ACTIVE'
                """,Long.class,r.batchId());
            if(batchQuantity-batchReserved<r.quantity())
                throw new ResponseStatusException(HttpStatus.CONFLICT,"该成品批次库位可用量不足");
        }
        Number id=new org.springframework.jdbc.core.simple.SimpleJdbcInsert(db)
            .withTableName("inventory_reservation").usingGeneratedKeyColumns("id")
            .usingColumns("order_id","sku_id","quantity")
            .executeAndReturnKey(Map.of("order_id",r.orderId(),"sku_id",r.skuId(),"quantity",r.quantity()));
        if(r.batchId()!=null) db.update("INSERT INTO finished_reservation_batch(reservation_id,batch_id) VALUES(?,?)",id.longValue(),r.batchId());
        return Map.of("id",id,"reserved",r.quantity());
    }
    @PostMapping("/customer-returns") @Transactional public Map<String,Object> customerReturn(@Valid @RequestBody ReturnGoods r){var i=new org.springframework.jdbc.core.simple.SimpleJdbcInsert(db).withTableName("customer_return").usingGeneratedKeyColumns("id").usingColumns("return_no","order_id","sku_id","quantity","disposition");Number id=i.executeAndReturnKey(Map.of("return_no",r.returnNo(),"order_id",r.orderId(),"sku_id",r.skuId(),"quantity",r.quantity(),"disposition",r.disposition()));if("RESTOCK".equals(r.disposition())){db.update("INSERT INTO inventory_balance(item_type,item_id,sku_id,location_code,quantity) VALUES('FINISHED',?,?,'FG',?) ON DUPLICATE KEY UPDATE quantity=quantity+VALUES(quantity)",r.skuId(),r.skuId(),r.quantity());db.update("INSERT INTO inventory_txn(txn_no,item_type,item_id,sku_id,location_code,txn_type,quantity,ref_type,ref_id) VALUES(UUID(),'FINISHED',?,?,'FG','RETURN',?,'CUSTOMER_RETURN',?)",r.skuId(),r.skuId(),r.quantity(),id.longValue());}return Map.of("id",id,"disposition",r.disposition());}
}
