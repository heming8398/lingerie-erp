package com.factory.erp;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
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

/** Sales and BOM endpoints. Version snapshots are append-only. */
@RestController @RequestMapping("/api/v1")
public class SalesBomController {
    private final JdbcTemplate db;
    public SalesBomController(JdbcTemplate db){this.db=db;}
    record Customer(@NotBlank String code,@NotBlank String name,String contact,String phone,String currency,BigDecimal creditLimit){}
    record OrderLine(@NotNull Long skuId,@Min(1) int quantity,@NotNull @DecimalMin("0.0") BigDecimal unitPrice){}
    record CreateOrder(@NotBlank String orderNo,@NotNull Long customerId,String currency,String dueDate,List<OrderLine> lines){}
    record ChangeOrder(List<OrderLine> lines,String dueDate,String reason,Long changedBy){}
    record BomLine(@NotNull Long colorId,@NotNull Long sizeId,@NotNull Long materialId,@NotNull @DecimalMin("0.000001") BigDecimal qtyPerPiece,@DecimalMin("0.0") BigDecimal lossRate){}
    record CreateBom(@NotNull Long styleId,List<BomLine> lines){}
    record ShipLine(@NotNull Long skuId,@Min(1) int quantity){}
    record CreateShipment(@NotBlank String shipmentNo,@NotNull Long orderId,List<ShipLine> lines){}

    @GetMapping("/customers") public List<Map<String,Object>> customers(){return db.queryForList("SELECT id,code,name,contact,phone,currency,credit_limit creditLimit,status FROM customer ORDER BY id DESC LIMIT 500");}
    @PostMapping("/customers") @ResponseStatus(HttpStatus.CREATED) public Map<String,Object> createCustomer(@Valid @RequestBody Customer r){
        var insert=new org.springframework.jdbc.core.simple.SimpleJdbcInsert(db).withTableName("customer").usingGeneratedKeyColumns("id").usingColumns("code","name","contact","phone","currency","credit_limit");
        Map<String,Object> v=new HashMap<>();v.put("code",r.code());v.put("name",r.name());v.put("contact",r.contact());v.put("phone",r.phone());v.put("currency",r.currency()==null?"CNY":r.currency());v.put("credit_limit",r.creditLimit()==null?BigDecimal.ZERO:r.creditLimit());
        return Map.of("id",insert.executeAndReturnKey(v),"code",r.code());
    }
    @GetMapping("/orders") public List<Map<String,Object>> orders(){return db.queryForList("SELECT so.id,so.order_no orderNo,c.name customer,so.status,so.due_date dueDate,so.version_no version FROM sales_order so JOIN customer c ON c.id=so.customer_id ORDER BY so.created_at DESC LIMIT 500");}
    @PostMapping("/orders") @Transactional @ResponseStatus(HttpStatus.CREATED) public Map<String,Object> createOrder(@Valid @RequestBody CreateOrder r){
        if(r.lines()==null||r.lines().isEmpty())throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"订单至少包含一条SKU明细");
        var ins=new org.springframework.jdbc.core.simple.SimpleJdbcInsert(db).withTableName("sales_order").usingGeneratedKeyColumns("id").usingColumns("order_no","customer_id","currency","due_date");Map<String,Object> h=new HashMap<>();h.put("order_no",r.orderNo());h.put("customer_id",r.customerId());h.put("currency",r.currency()==null?"CNY":r.currency());h.put("due_date",r.dueDate());
        Number id=ins.executeAndReturnKey(h);
        for(var l:r.lines())db.update("INSERT INTO sales_order_line(order_id,sku_id,quantity,unit_price) VALUES(?,?,?,?)",id.longValue(),l.skuId(),l.quantity(),l.unitPrice());
        saveRevision(id.longValue(),1,"初始订单",r.lines(),r.dueDate(),null);
        return Map.of("id",id,"orderNo",r.orderNo(),"version",1);
    }
    @PutMapping("/orders/{id}") @Transactional public Map<String,Object> changeOrder(@PathVariable long id,@Valid @RequestBody ChangeOrder r){
        var old=db.queryForMap("SELECT version_no,due_date FROM sales_order WHERE id=? FOR UPDATE",id);int version=((Number)old.get("version_no")).intValue()+1;
        String oldDue=String.valueOf(old.get("due_date"));
        List<Map<String,Object>> snapshot=db.queryForList("SELECT sku_id skuId,quantity,unit_price unitPrice,delivered_qty deliveredQty FROM sales_order_line WHERE order_id=?",id);
        saveRevision(id,version,r.reason()==null?"订单变更":r.reason(),snapshot,r.dueDate()==null?oldDue:r.dueDate(),r.changedBy());
        if(r.lines()!=null&&!r.lines().isEmpty()){
            for(var l:r.lines()){
                int updated=db.update("UPDATE sales_order_line SET quantity=?,unit_price=? WHERE order_id=? AND sku_id=? AND ? >= delivered_qty",l.quantity(),l.unitPrice(),id,l.skuId(),l.quantity());
                if(updated==0){Integer exists=db.queryForObject("SELECT COUNT(*) FROM sales_order_line WHERE order_id=? AND sku_id=?",Integer.class,id,l.skuId());if(exists==0)db.update("INSERT INTO sales_order_line(order_id,sku_id,quantity,unit_price) VALUES(?,?,?,?)",id,l.skuId(),l.quantity(),l.unitPrice());else throw new ResponseStatusException(HttpStatus.CONFLICT,"订单数量不得低于已交付数量");}
            }
        }
        db.update("UPDATE sales_order SET version_no=?,due_date=COALESCE(?,due_date) WHERE id=?",version,r.dueDate(),id);
        return Map.of("id",id,"version",version,"status","REVISION_SAVED");
    }
    private void saveRevision(long id,int version,String reason,Object snapshot,Object due,Long changedBy){
        String json;try{json=new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(Map.of("lines",snapshot,"dueDate",due==null?"":due));}catch(Exception e){throw new IllegalStateException(e);}
        db.update("INSERT INTO order_revision(order_id,version_no,snapshot_json,change_reason,changed_by) VALUES(?,?,CAST(? AS JSON),?,?)",id,version,json,reason,changedBy);
    }

    @PostMapping("/boms") @Transactional @ResponseStatus(HttpStatus.CREATED) public Map<String,Object> createBom(@Valid @RequestBody CreateBom r){
        Integer max=db.queryForObject("SELECT COALESCE(MAX(version_no),0) FROM bom WHERE style_id=?",Integer.class,r.styleId());int version=max+1;
        var ins=new org.springframework.jdbc.core.simple.SimpleJdbcInsert(db).withTableName("bom").usingGeneratedKeyColumns("id").usingColumns("style_id","version_no","status");Number id=ins.executeAndReturnKey(Map.of("style_id",r.styleId(),"version_no",version,"status","DRAFT"));
        if(r.lines()!=null)for(var l:r.lines())db.update("INSERT INTO bom_line(bom_id,color_id,size_id,material_id,qty_per_piece,loss_rate) VALUES(?,?,?,?,?,?)",id.longValue(),l.colorId(),l.sizeId(),l.materialId(),l.qtyPerPiece(),l.lossRate()==null?BigDecimal.ZERO:l.lossRate());
        return Map.of("id",id,"styleId",r.styleId(),"version",version,"status","DRAFT");
    }
    @PostMapping("/boms/{id}/release") @Transactional public Map<String,Object> releaseBom(@PathVariable long id){
        Integer n=db.queryForObject("SELECT COUNT(*) FROM bom_line WHERE bom_id=?",Integer.class,id);if(n==null||n==0)throw new ResponseStatusException(HttpStatus.CONFLICT,"空BOM不能发布");
        db.queryForMap("SELECT id FROM bom WHERE id=? FOR UPDATE",id);db.update("UPDATE bom SET status='ARCHIVED' WHERE style_id=(SELECT style_id FROM (SELECT style_id FROM bom WHERE id=?) x) AND status='RELEASED'",id);
        int changed=db.update("UPDATE bom SET status='RELEASED',effective_at=NOW() WHERE id=? AND status='DRAFT'",id);if(changed!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"BOM状态不允许发布");return Map.of("id",id,"status","RELEASED");
    }
    @GetMapping("/boms/{id}") public Map<String,Object> bom(@PathVariable long id){return Map.of("bom",db.queryForMap("SELECT b.id,s.style_no styleNo,b.version_no version,b.status,b.effective_at effectiveAt FROM bom b JOIN style s ON s.id=b.style_id WHERE b.id=?",id),"lines",db.queryForList("SELECT bl.color_id colorId,c.name color,bl.size_id sizeId,z.name size,m.code materialCode,m.name material,bl.qty_per_piece qtyPerPiece,bl.loss_rate lossRate FROM bom_line bl JOIN color c ON c.id=bl.color_id JOIN size z ON z.id=bl.size_id JOIN material m ON m.id=bl.material_id WHERE bl.bom_id=?",id));}

    @PostMapping("/shipments") @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED) @ResponseStatus(HttpStatus.CREATED) public Map<String,Object> ship(@Valid @RequestBody CreateShipment r){
        if(r.lines()==null || r.lines().isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"发货单必须包含明细");
        var ins=new org.springframework.jdbc.core.simple.SimpleJdbcInsert(db).withTableName("shipment").usingGeneratedKeyColumns("id").usingColumns("shipment_no","order_id","status","shipped_at");Number sid=ins.executeAndReturnKey(Map.of("shipment_no",r.shipmentNo(),"order_id",r.orderId(),"status","SHIPPED","shipped_at",new java.sql.Timestamp(System.currentTimeMillis())));
        for(var l:r.lines()){
            var bal=db.queryForMap("SELECT quantity FROM inventory_balance WHERE item_type='FINISHED' AND item_id=? AND sku_id=? AND location_code='FG' FOR UPDATE",l.skuId(),l.skuId());BigDecimal available=(BigDecimal)bal.get("quantity");if(available.compareTo(BigDecimal.valueOf(l.quantity()))<0)throw new ResponseStatusException(HttpStatus.CONFLICT,"成品库存不足");
            int stockUpdated=db.update("UPDATE inventory_balance SET quantity=quantity-? WHERE item_type='FINISHED' AND item_id=? AND sku_id=? AND location_code='FG' AND quantity>=?",l.quantity(),l.skuId(),l.skuId(),l.quantity());
            if(stockUpdated!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"成品余额账不足，已阻止发货");
            var otherOrders=db.queryForObject("""
                SELECT COALESCE(SUM(quantity),0) FROM inventory_reservation
                WHERE sku_id=? AND order_id<>? AND status='ACTIVE'
                """,BigDecimal.class,l.skuId(),r.orderId());
            if(available.subtract(BigDecimal.valueOf(l.quantity())).compareTo(otherOrders)<0)
                throw new ResponseStatusException(HttpStatus.CONFLICT,"发货将占用其他订单预留库存");
            int remaining=l.quantity();
            var batches=db.queryForList("""
                SELECT id,quantity FROM finished_stock_batch WHERE sku_id=? AND quantity>0
                ORDER BY received_at,id FOR UPDATE
                """,l.skuId());
            long batchTotal=batches.stream().mapToLong(x->((Number)x.get("quantity")).longValue()).sum();
            // 先兑现本订单指定批次的预留，再使用未锁定的批次库存。
            var owned=db.queryForList("""
                SELECT r.id,r.quantity,b.batch_id FROM inventory_reservation r
                JOIN finished_reservation_batch b ON b.reservation_id=r.id
                WHERE r.order_id=? AND r.sku_id=? AND r.status='ACTIVE' ORDER BY r.id
                """,r.orderId(),l.skuId());
            int specificUsed=0;
            for(var reserve:owned){
                if(remaining==0) break;
                int reservedQty=((Number)reserve.get("quantity")).intValue();
                int take=Math.min(remaining,reservedQty);
                allocateBatch(sid.longValue(),reserve.get("batch_id"),take);
                consumeReservation(reserve,take);
                specificUsed+=take;
                remaining-=take;
            }
            for(var batch:batches){
                if(remaining==0) break;
                var free=db.queryForObject("""
                    SELECT b.quantity-(SELECT COALESCE(SUM(r.quantity),0)
                      FROM finished_reservation_batch link JOIN inventory_reservation r ON r.id=link.reservation_id
                      WHERE link.batch_id=b.id AND r.status='ACTIVE')
                    FROM finished_stock_batch b WHERE b.id=?
                    """,Integer.class,batch.get("id"));
                int take=Math.min(remaining,Math.max(0,free));
                if(take==0) continue;
                allocateBatch(sid.longValue(),batch.get("id"),take);
                remaining-=take;
            }
            if(available.subtract(BigDecimal.valueOf(batchTotal)).compareTo(BigDecimal.valueOf(remaining))<0)
                throw new ResponseStatusException(HttpStatus.CONFLICT,"可用批次库存不足");
            db.update("INSERT INTO shipment_line(shipment_id,sku_id,quantity) VALUES(?,?,?)",sid.longValue(),l.skuId(),l.quantity());
            db.update("INSERT INTO inventory_txn(txn_no,item_type,item_id,sku_id,location_code,txn_type,quantity,ref_type,ref_id) VALUES(UUID(),'FINISHED',?,?,'FG','SHIP',?,'SHIPMENT',?)",l.skuId(),l.skuId(),-l.quantity(),sid.longValue());
            int delivered=db.update("UPDATE sales_order_line SET delivered_qty=delivered_qty+? WHERE order_id=? AND sku_id=? AND delivered_qty+?<=quantity",l.quantity(),r.orderId(),l.skuId(),l.quantity());
            if(delivered!=1)throw new ResponseStatusException(HttpStatus.CONFLICT,"发货数量超过订单未发数量或SKU不属于该订单");
            int release=l.quantity()-specificUsed;var reserves=db.queryForList("SELECT r.id,r.quantity FROM inventory_reservation r LEFT JOIN finished_reservation_batch b ON b.reservation_id=r.id WHERE r.order_id=? AND r.sku_id=? AND r.status='ACTIVE' AND b.reservation_id IS NULL ORDER BY r.id",r.orderId(),l.skuId());
            for(var reserve:reserves){if(release<=0)break;int reserved=((Number)reserve.get("quantity")).intValue();int consumed=Math.min(release,reserved);if(consumed==reserved)db.update("UPDATE inventory_reservation SET status='FULFILLED' WHERE id=?",reserve.get("id"));else db.update("UPDATE inventory_reservation SET quantity=quantity-? WHERE id=?",consumed,reserve.get("id"));release-=consumed;}
        }
        db.update("""
            INSERT INTO finance_entry(entry_no,party_type,party_id,source_type,source_id,debit,due_date)
            SELECT UUID(),'CUSTOMER',so.customer_id,'SHIPMENT',sh.id,
                   ROUND(SUM(sl.quantity * sol.unit_price),2),so.due_date
            FROM shipment sh JOIN sales_order so ON so.id=sh.order_id
            JOIN shipment_line sl ON sl.shipment_id=sh.id
            JOIN sales_order_line sol ON sol.order_id=so.id AND sol.sku_id=sl.sku_id
            WHERE sh.id=? GROUP BY sh.id,so.customer_id,so.due_date
            """, sid.longValue());
        return Map.of("id",sid,"shipmentNo",r.shipmentNo(),"status","SHIPPED");
    }
    @GetMapping("/finance/open-items") public List<Map<String,Object>> openItems(){return db.queryForList("SELECT id,entry_no entryNo,party_type partyType,party_id partyId,source_type sourceType,source_id sourceId,debit,credit,due_date dueDate FROM finance_entry WHERE settled_at IS NULL ORDER BY due_date LIMIT 1000");}
    @PostMapping("/finance/entries/{id}/settle")
    @Transactional
    public Map<String,Object> settle(@PathVariable long id,
            @RequestAttribute("erp.userId") long actor,
            @RequestBody Map<String,String> input) {
        String reference=input.getOrDefault("reference","").trim();
        if(reference.isEmpty() || reference.length()>120)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"请填写对账凭证号");
        if(db.update("UPDATE finance_entry SET settled_at=NOW() WHERE id=? AND settled_at IS NULL",id)!=1)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"账项不存在或已经结清");
        db.update("INSERT INTO audit_log(user_id,action,entity_type,entity_id,after_json) VALUES(?,'SETTLE','FINANCE_ENTRY',?,JSON_OBJECT('reference',?))",actor,id,reference);
        return Map.of("id",id,"status","SETTLED");
    }
    private void allocateBatch(long shipmentId,Object batchId,int quantity){
        if(db.update("UPDATE finished_stock_batch SET quantity=quantity-? WHERE id=? AND quantity>=?",quantity,batchId,quantity)!=1)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"指定批次库存不足");
        db.update("""
            INSERT INTO finished_shipment_allocation(shipment_id,batch_id,quantity) VALUES(?,?,?)
            ON DUPLICATE KEY UPDATE quantity=quantity+VALUES(quantity)
            """,shipmentId,batchId,quantity);
    }

    private void consumeReservation(Map<String,Object> reservation,int quantity){
        int reserved=((Number)reservation.get("quantity")).intValue();
        if(quantity==reserved) db.update("UPDATE inventory_reservation SET status='FULFILLED' WHERE id=?",reservation.get("id"));
        else db.update("UPDATE inventory_reservation SET quantity=quantity-? WHERE id=?",quantity,reservation.get("id"));
    }
}
