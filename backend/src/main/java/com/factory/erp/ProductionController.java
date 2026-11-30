package com.factory.erp;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.util.*;

@RestController @RequestMapping("/api/v1/production-orders")
public class ProductionController {
    private final JdbcTemplate db;
    public ProductionController(JdbcTemplate db){this.db=db;}
    record Line(Long skuId,@Min(1) int plannedQty){}
    record Create(String orderNo,Long salesOrderId,Long bomId,List<Line> lines){}

    /** 工单行、BOM拆解物料需求及审计事件必须同事务提交，避免出现孤立工单。 */
    @PostMapping @Transactional
    public Map<String,Object> create(@Valid @RequestBody Create r){
        if(r.lines()==null||r.lines().isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"至少需要一个SKU明细");
        var bom=db.queryForMap("SELECT style_id,status FROM bom WHERE id=? FOR UPDATE",r.bomId());
        if(!"RELEASED".equals(bom.get("status"))) throw new ResponseStatusException(HttpStatus.CONFLICT,"生产只能引用已发布BOM");
        var head=new org.springframework.jdbc.core.simple.SimpleJdbcInsert(db).withTableName("production_order").usingGeneratedKeyColumns("id").usingColumns("order_no","sales_order_id","bom_id","status");
        Map<String,Object> values=new HashMap<>(); values.put("order_no",r.orderNo());values.put("sales_order_id",r.salesOrderId());values.put("bom_id",r.bomId());values.put("status","PLANNED");
        Number id=head.executeAndReturnKey(values);
        for(Line line:r.lines()){
            var style=db.queryForObject("SELECT style_id FROM style_sku WHERE id=?",Long.class,line.skuId());
            if(!Objects.equals(style,((Number)bom.get("style_id")).longValue())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"SKU款号与BOM款号不匹配");
            db.update("INSERT INTO production_order_line(production_order_id,sku_id,planned_qty) VALUES(?,?,?)",id.longValue(),line.skuId(),line.plannedQty());
            int demandRows = db.update("INSERT INTO material_demand(production_order_id,material_id,required_qty) SELECT ?,bl.material_id,SUM(CEIL(?*bl.qty_per_piece*(1+bl.loss_rate)*1000)/1000) FROM bom_line bl JOIN style_sku sku ON sku.id=? AND sku.color_id=bl.color_id AND sku.size_id=bl.size_id WHERE bl.bom_id=? GROUP BY bl.material_id ON DUPLICATE KEY UPDATE required_qty=required_qty+VALUES(required_qty)",id.longValue(),line.plannedQty(),line.skuId(),r.bomId());
            if (demandRows == 0) throw new ResponseStatusException(HttpStatus.CONFLICT,"该款色码尺码缺少BOM配方");
        }
        return Map.of("id",id,"orderNo",r.orderNo(),"status","PLANNED","materialPlan","GENERATED");
    }

    @GetMapping public List<Map<String,Object>> list(){return db.queryForList("SELECT id,order_no orderNo,status,priority,planned_start plannedStart,planned_end plannedEnd FROM production_order ORDER BY priority DESC,created_at DESC LIMIT 500");}
    record Schedule(java.time.LocalDate start, java.time.LocalDate end, int priority) {}

    @PatchMapping("/{id}/schedule")
    @Transactional
    public Map<String,Object> schedule(@PathVariable long id,@RequestBody Schedule input,
                                       @RequestAttribute("erp.userId") long actor) {
        if(input.start()==null || input.end()==null || input.end().isBefore(input.start())
            || input.priority()<0 || input.priority()>127)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"计划日期或优先级无效");
        var current=db.queryForList("SELECT status FROM production_order WHERE id=? FOR UPDATE",id);
        if(current.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"工单不存在");
        if(!"PLANNED".equals(current.get(0).get("status")))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"只有待排产工单可以调整计划");
        if(db.queryForObject("SELECT COUNT(*) FROM production_resource_booking WHERE production_order_id=?",Integer.class,id)>0)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"已分配班组和机台，请通过产能排产调整");
        db.update("UPDATE production_order SET planned_start=?,planned_end=?,priority=? WHERE id=?",
            input.start(),input.end(),input.priority(),id);
        db.update("INSERT INTO audit_log(user_id,action,entity_type,entity_id,after_json) VALUES(?,'SCHEDULE','PRODUCTION_ORDER',?,JSON_OBJECT('start',?,'end',?,'priority',?))",
            actor,id,input.start().toString(),input.end().toString(),input.priority());
        return Map.of("id",id,"plannedStart",input.start(),"plannedEnd",input.end(),"priority",input.priority());
    }
}
